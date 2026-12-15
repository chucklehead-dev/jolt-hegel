(ns hegel.writ
  "Dependency-free projections of Hegel stateful evidence as Writ traces.

  The returned maps use Writ's version-1 trace shape, but this namespace does
  not require Writ. A projected journal is a path for inspection and corpus
  exchange; it is not a Writ `recorded` run because journal entries do not
  necessarily contain a behavior graph's passed values."
  (:require [clojure.edn :as edn]
            [clojure.string :as str]
            [hegel.internal.runner-signal :as signal]
            [hegel.stateful :as hs]
            [hegel.stateful.history :as history]
            [hegel.stateful.journal :as journal]
            [hegel.validation :as validation]))

(def ^:private reserved-meta-keys
  #{:source :kind :hegel/history :hegel/origin})

(defn- invalid! [reason data]
  (validation/usage-error!
   ::invalid-trace-projection
   "cannot project Hegel stateful evidence as a Writ trace"
   (assoc data :reason reason)))

(defn- edn-roundtrip? [value]
  (try
    (= value (edn/read-string (pr-str value)))
    (catch Throwable _ false)))

(defn- readable-symbol? [value]
  (and (symbol? value) (edn-roundtrip? value)))

(defn- readable-symbol [rule]
  (let [candidate (symbol rule)]
    (when (readable-symbol? candidate) candidate)))

(defn- options [opts]
  (validation/reject-unknown-keys!
   ::invalid-trace-projection "Writ trace projection"
   #{:meta :rule->step} opts)
  (let [opts (merge {:meta {} :rule->step readable-symbol} opts)
        meta (:meta opts)]
    (validation/require-map! ::invalid-trace-projection "Writ trace metadata" meta)
    (validation/require-callable! ::invalid-trace-projection :rule->step (:rule->step opts))
    (when-not (edn-roundtrip? meta)
      (invalid! :invalid-meta {}))
    (when-let [reserved (seq (filter reserved-meta-keys (keys meta)))]
      (invalid! :reserved-meta-keys {:keys (vec reserved)}))
    opts))

(defn- step-map [events rule->step]
  (let [rules (vec (distinct (map :rule events)))
        pairs (mapv (fn [rule]
                      (let [step (rule->step rule)]
                        (when-not (readable-symbol? step)
                          (invalid! :invalid-step {:rule rule :step step}))
                        [rule step]))
                    rules)
        steps (mapv second pairs)]
    (when-not (= (count steps) (count (distinct steps)))
      (invalid! :duplicate-steps {:rules rules :steps steps}))
    (into {} pairs)))

(defn- trace [events kind metadata opts]
  (let [opts (options opts)
        steps (step-map events (:rule->step opts))]
    (let [result
          {:writ/trace 1
           :meta (merge (:meta opts)
                        {:source :hegel.stateful :kind kind}
                        metadata)
           :vars []
           ;; Keep the complete, already bounded and caller-projected journal
           ;; event as the step value. Treating :outcome or :model-after as
           ;; Writ's passed value would assert graph semantics that a generic
           ;; journal does not have. Entries are redacted only when configured.
           :states (mapv (fn [event]
                           {:kind :step
                            :step (get steps (:rule event))
                            :value event})
                         events)
           :loop nil}]
      (when-not (edn-roundtrip? result)
        (invalid! :nonportable-trace {}))
      result)))

(defn history->trace
  "Project one validated successful stateful history as a Writ v1 path.

  Options are `:meta`, additional portable Writ metadata, and `:rule->step`, a
  function from canonical Hegel rule strings to readable, unique symbols. The
  default preserves ordinary Clojure-like rule IDs and rejects IDs that cannot
  round-trip through EDN."
  ([stateful-history] (history->trace stateful-history {}))
  ([stateful-history opts]
   (history/validate-history! stateful-history)
   (trace (:events stateful-history) :path
          {:hegel/history (dissoc stateful-history :events)} opts)))

(defn failure->trace
  "Project one confirmed, complete stateful failure journal as a Writ v1
  counterexample path. This uses `journal/fixture`, so caveated, unconfirmed or
  truncated failures are rejected. Exception text is deliberately omitted."
  ([failure] (failure->trace failure {}))
  ([failure opts]
   (trace (journal/fixture failure) :counterexample
          {:hegel/origin (:origin failure)} opts)))

;; --- Writ value-state graphs -------------------------------------------------

(defn- invalid-value-state!
  ([reason data]
   (validation/usage-error!
    ::invalid-value-state
    "cannot compile Writ value-state descriptor"
    (assoc data :reason reason)))
  ([reason data cause]
   (throw (ex-info "cannot compile Writ value-state descriptor"
                   (assoc data :reason reason :type ::invalid-value-state
                          :hegel/usage-error? true)
                   cause))))

(defn- distinct-vector! [label values]
  (when-not (and (vector? values) (seq values))
    (invalid-value-state! :invalid-domain {:domain label :value values}))
  (when-not (= (count values) (count (distinct values)))
    (invalid-value-state! :duplicate-domain-value {:domain label}))
  values)

(defn- select-value-graph [descriptor graph-id]
  (when-not (map? descriptor)
    (invalid-value-state! :invalid-descriptor {}))
  (when-not (= 1 (:writ/graph-descriptors descriptor))
    (invalid-value-state! :unsupported-version
                          {:version (:writ/graph-descriptors descriptor)}))
  (when-not (symbol? (:spec descriptor))
    (invalid-value-state! :invalid-spec {:spec (:spec descriptor)}))
  (when-not (symbol? (:target descriptor))
    (invalid-value-state! :invalid-target {:target (:target descriptor)}))
  (when-not (vector? (:graphs descriptor))
    (invalid-value-state! :invalid-graphs {}))
  (let [value-graphs (filterv #(= :value-state (:kind %)) (:graphs descriptor))
        matches (if (some? graph-id)
                  (filterv #(= graph-id (:id %)) value-graphs)
                  value-graphs)]
    (when-not (= 1 (count matches))
      (invalid-value-state! (if (empty? matches) :value-graph-not-found :ambiguous-value-graph)
                            {:graph graph-id :matches (mapv :id matches)}))
    (first matches)))

(defn- transition-table! [graph states events]
  (when-not (vector? (:rules graph))
    (invalid-value-state! :invalid-rules {:graph (:id graph)}))
  (reduce
   (fn [table {:keys [from event to] :as rule}]
     (when-not (map? rule)
       (invalid-value-state! :invalid-rule {:graph (:id graph)}))
     (when-not (contains? states from)
       (invalid-value-state! :unknown-rule-state {:graph (:id graph) :state from}))
     (when-not (contains? events event)
       (invalid-value-state! :unknown-rule-event {:graph (:id graph) :event event}))
     (when-not (contains? states to)
       (invalid-value-state! :unknown-rule-target {:graph (:id graph) :target to}))
     (let [key [from event]]
       (when (contains? table key)
         (invalid-value-state! :duplicate-transition
                               {:graph (:id graph) :state from :event event}))
       (assoc table key to)))
   {} (:rules graph)))

(defn- operation-callable? [value]
  (and (ifn? value)
       (not (or (symbol? value) (keyword? value) (map? value)
                (set? value) (vector? value)))))

(defn- event-rule-id [spec graph-id index]
  (str "writ/" spec "/" graph-id "/event-" index))

(defn- value-state-context [descriptor opts]
  (validation/reject-unknown-keys!
   ::invalid-value-state "Writ value-state adapter"
   #{:graph :resolve-operation} opts)
  (when-not (fn? (:resolve-operation opts))
    (invalid-value-state! :invalid-resolver {}))
  (let [graph (select-value-graph descriptor (:graph opts))
        states-vector (distinct-vector! :states (:states graph))
        events-vector (distinct-vector! :events (:events graph))
        states (set states-vector)
        events (set events-vector)
        operation (:operation graph)]
    (when-not (and (symbol? (:id graph))
                   (not (str/blank? (str (:id graph))))
                   (not (str/includes? (str (:id graph)) "\u0000")))
      (invalid-value-state! :invalid-graph-id {:graph (:id graph)}))
    (when-not (= :keep (:default-transition graph))
      (invalid-value-state! :unsupported-default-transition
                            {:graph (:id graph) :default (:default-transition graph)}))
    (when-not (and (set? (:capabilities graph))
                   (every? (:capabilities graph) [:stepwise :exhaustive-domain]))
      (invalid-value-state! :missing-capabilities
                            {:graph (:id graph) :capabilities (:capabilities graph)}))
    (when-not (contains? states (:start graph))
      (invalid-value-state! :invalid-start {:graph (:id graph) :start (:start graph)}))
    (when-not (and (vector? (:final graph))
                   (every? #(contains? states %) (:final graph)))
      (invalid-value-state! :invalid-final {:graph (:id graph)}))
    (when-not (and (map? operation) (symbol? (:name operation))
                   (symbol? (:target operation))
                   (= (:target descriptor) (:target operation)))
      (invalid-value-state! :invalid-operation
                            {:graph (:id graph) :operation operation}))
    (let [transitions (transition-table! graph states events)
          mappings (mapv (fn [index event]
                           {:rule (event-rule-id (:spec descriptor) (:id graph) index)
                            :event event})
                         (range) events-vector)
          _ (doseq [{:keys [rule]} mappings] (hs/rule-id rule))
          resolver (:resolve-operation opts)
          operation-fn (try (resolver operation)
                            (catch Throwable error
                              (invalid-value-state! :operation-resolution-failed
                                                    {:graph (:id graph)} error)))]
      (when-not (operation-callable? operation-fn)
        (invalid-value-state! :invalid-resolved-operation {:graph (:id graph)}))
      {:descriptor descriptor
       :graph graph
       :states states-vector
       :events events-vector
       :rule-events mappings
       :transitions transitions
       :operation operation
       :operation-fn operation-fn})))

(defn- apply-value-event
  [{:keys [graph transitions operation operation-fn]} rule-id event state]
  (let [listed? (contains? transitions [state event])
        expected (get transitions [state event] state)
        actual (try (operation-fn state event)
                    (catch Throwable error
                      (if (signal/propagate? error)
                        (throw error)
                        (do
                          (journal/entry! (fn [] {:outcome :threw}))
                          (throw (ex-info "Writ value-state operation threw"
                                          {:type ::value-state-operation
                                           :hegel/origin "hegel.writ/value-state-operation"
                                           :graph (:id graph)
                                           :rule rule-id
                                           :operation (:name operation)
                                           :state state
                                           :event event}
                                          error))))))]
    (if (= expected actual)
      (do (journal/entry! (fn [] {:outcome :matched})) actual)
      (do
        (journal/entry! (fn [] {:outcome :mismatch}))
        (throw (ex-info "Writ value-state transition mismatch"
                        {:type ::value-state-mismatch
                         :hegel/origin "hegel.writ/value-state-mismatch"
                         :graph (:id graph)
                         :rule rule-id
                         :operation (:name operation)
                         :state state
                         :event event
                         :listed? listed?
                         :expected expected
                         :actual actual}))))))

(defn value-state-machine
  "Compile one Writ v1 value-state graph into an ordinary Hegel state machine.

  descriptor is the complete `writ.spec/graph-descriptors` envelope. Options
  require `:resolve-operation`, called exactly once with the graph's operation
  map; `:graph` selects an id when the envelope has several value graphs.

  Returns `{:machine ... :provenance ...}`. The machine has one stable rule per
  event and checks explicit transitions or Writ's default `:keep`. It is
  generated-history evidence: provenance names structural and exhaustive claims
  this adapter deliberately does not make. Unknown descriptor keys are ignored
  for forward-compatible version-1 projections."
  [descriptor opts]
  (let [{:keys [graph rule-events operation] :as context}
        (value-state-context descriptor opts)
        rules (mapv (fn [{:keys [rule event]}]
                      (hs/rule rule #(apply-value-event context rule event %)))
                    rule-events)]
    {:machine {:initial-state (:start graph) :rules rules}
     :provenance
     {:source :writ/value-state
      :descriptor-version 1
      :spec (:spec descriptor)
      :target (:target descriptor)
      :graph (:id graph)
      :operation operation
      :rule-events rule-events
      :not-checked #{:all-state-event-pairs :final-reachability :path-constraints}}}))
