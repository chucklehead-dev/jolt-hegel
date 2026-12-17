(ns vibe.check.conformance.property
  "Property construction, the trial evaluation context, and control signals.

  A property receives one argument: a map from keyword binding names to
  generated values. Trial-context operations (draw!, target!, event!, observe!,
  assume!) go through the engine that runs the trial; each one names the
  capability it needs. A property that uses an operation other than assume!
  declares it in :requires so that an incapable engine can refuse the property
  before any trial runs."
  (:require [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.result :as result]))

(def property-version 1)

(defn- usage! [message data]
  (throw (ex-info message (assoc data :type ::invalid-property))))

(defn property
  "Build a property map.

  opts:
    :id        stable origin string; required for native replay identity
    :bindings  vector of [keyword description] pairs, drawn in order
    :requires  set of trial capabilities the body needs
    :revision  optional string; bump it when a function in a generator or the
               property body changes meaning without a structural change"
  [{:keys [id bindings requires revision] :or {requires #{}}} f]
  (when-not (and (string? id) (seq id)) (usage! "property :id must be a non-empty string" {:id id}))
  (when-not (fn? f) (usage! "property body must be a function" {}))
  (when-not (and (vector? bindings) (every? #(and (vector? %) (= 2 (count %))) bindings))
    (usage! "property :bindings must be a vector of [keyword generator] pairs" {:bindings bindings}))
  (doseq [[k d] bindings]
    (when-not (keyword? k) (usage! "binding names must be keywords" {:binding k}))
    (when-not (gen/generator? d) (usage! "binding value must be a generator description" {:binding k})))
  (when-not (apply distinct? (cons ::sentinel (map first bindings)))
    (usage! "binding names must be distinct" {:bindings (mapv first bindings)}))
  (when-not (and (set? requires) (every? result/capabilities requires))
    (usage! "property :requires must be a set of known capabilities"
            {:requires requires :known result/capabilities}))
  (when-not (or (nil? revision) (string? revision))
    (usage! "property :revision must be a string" {:revision revision}))
  (cond-> {:vibe.check/property property-version
           :id id
           :bindings bindings
           :requires requires
           :fn f}
    revision (assoc :revision revision)))

(defmacro for-all
  "Familiar binding syntax over `property`.

    (for-all {:id \"codec/roundtrip\"} [user user-gen] (= user (decode (encode user))))

  Binding symbols become keyword keys of the binding map the body receives."
  [opts bindings & body]
  (when-not (and (vector? bindings) (even? (count bindings)))
    (throw (ex-info "for-all requires an even binding vector" {:type ::invalid-property})))
  (let [pairs (partition 2 bindings)
        syms (mapv first pairs)]
    (doseq [s syms]
      (when-not (simple-symbol? s)
        (throw (ex-info "for-all binds simple symbols" {:type ::invalid-property :binding s}))))
    `(property (assoc ~opts :bindings ~(mapv (fn [[s g]] [(keyword s) g]) pairs))
               (fn [{:keys ~syms}] ~@body))))

;; ---------------------------------------------------------------------------
;; Control signals. They are ex-info values with a reserved :type so every
;; runner can recognise them; none of them is ever a property failure.

(defn unsupported-signal [capability operation]
  (ex-info (str "operation " operation " needs capability " capability)
           {:type ::unsupported :capability capability :operation operation}))

(defn unsupported-signal? [e] (= ::unsupported (:type (ex-data e))))

(defn discard-signal [] (ex-info "trial discarded by assume!" {:type ::discard}))
(defn discard-signal? [e] (= ::discard (:type (ex-data e))))

;; ---------------------------------------------------------------------------
;; Trial context

(def ^:dynamic *trial*
  "Bound while a property body runs: {:engine id :ops {op-capability fn} :used atom}."
  nil)

(defn- current-trial [operation]
  (or *trial*
      (throw (ex-info (str operation " called outside a property trial")
                      {:type ::no-trial :operation operation}))))

(defn- op! [capability operation & args]
  (let [{:keys [ops used]} (current-trial operation)]
    (swap! used conj capability)
    (if-let [f (get ops capability)]
      (apply f args)
      (throw (unsupported-signal capability operation)))))

(defn draw!
  "Draw from a generator description in the middle of a trial."
  ([g] (draw! g nil))
  ([g label]
   (when-not (gen/generator? g)
     (throw (ex-info "draw! needs a generator description" {:type ::invalid-property})))
   (op! :draw-during-trial 'draw! g label)))

(defn assume!
  "Discard this trial unless condition is truthy."
  [condition]
  (op! :assume 'assume! (boolean condition)))

(defn target!
  ([score] (target! score ""))
  ([score label] (op! :target 'target! score label)))

(defn event! [label] (op! :events 'event! label))

(defn observe! [value label] (op! :observations 'observe! value label))

(defn require-capability!
  "Assert inside a body that the running engine offers capability."
  [capability]
  (let [{:keys [ops capabilities]} (current-trial 'require-capability!)]
    (when-not (or (contains? ops capability) (contains? capabilities capability))
      (throw (unsupported-signal capability 'require-capability!)))))

;; ---------------------------------------------------------------------------
;; Evaluation

(defn thrown-cause [e]
  {:kind :thrown
   :type (str (type e))
   :message (ex-message e)
   :data (ex-data e)})

(defn evaluate-trial
  "Run the property body once against `bindings` with the engine's trial
  operations. Returns a trial outcome map. Unsupported-capability signals and
  any error for which `propagate?` is true are rethrown, so engines keep their
  own control flow (overrun, native assumptions)."
  [prop bindings {:keys [engine ops capabilities used propagate?]
                  :or {propagate? (constantly false)}}]
  (binding [*trial* {:engine engine :ops ops :capabilities capabilities :used used}]
    (try
      (if ((:fn prop) bindings)
        {:outcome :pass :bindings bindings}
        {:outcome :fail :bindings bindings :cause {:kind :falsified}})
      (catch Throwable e
        (cond
          (unsupported-signal? e) (throw e)
          ;; A broken description is a definition problem, not a verdict.
          (or (gen/invalid-generator? e) (gen/unsupported-generator? e)) (throw e)
          (discard-signal? e) {:outcome :discard :bindings bindings :discard :assumption}
          (propagate? e) (throw e)
          :else {:outcome :fail :bindings bindings :cause (thrown-cause e)})))))

(defn replay-example
  "Portable replay: re-run a concrete example against the property, with no
  engine. assume! is honoured; target!, event! and observe! are accepted and
  ignored because they cannot change a verdict; draw! is unsupported because a
  concrete example records no mid-trial choices."
  [prop {:keys [bindings]}]
  (let [used (atom #{})]
    (try
      (evaluate-trial prop bindings
                      {:engine :portable
                       :used used
                       :ops {:assume (fn [c] (when-not c (throw (discard-signal))))
                             :target (fn [& _] nil)
                             :events (fn [& _] nil)
                             :observations (fn [& _] nil)}})
      (catch Throwable e
        (if (unsupported-signal? e)
          {:outcome :unsupported :capability (:capability (ex-data e))}
          (throw e))))))
