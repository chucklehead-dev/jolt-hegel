(ns vibe.check.conformance.engine
  "The coarse engine contract and the shared run driver.

  An engine is a plain map, not a protocol, so it can be built on any host:

    {:id            keyword
     :version       string or nil
     :capabilities  set of capabilities (vibe.check.conformance.result)
     :compile       (fn [description] engine-generator)  ; may refuse
     :run           (fn [prop compiled opts] run-result)  ; after preflight
     :replay-native (fn [prop reference opts] replay-result) ; optional}

  `check` owns preflight: it validates :requires against :capabilities and
  compiles every binding before the engine's :run is called."
  (:require [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.identity :as identity]
            [vibe.check.conformance.property :as property]
            [vibe.check.conformance.result :as result]))

(defn capabilities [engine] (:capabilities engine))

(defn supports? [engine capability] (contains? (:capabilities engine) capability))

(defn base-result
  "Fields every run result carries."
  [engine prop]
  {:vibe.check/result result/result-version
   :engine {:id (:id engine) :version (:version engine)}
   :property (identity/of prop)
   :requires (:requires prop)
   :capabilities-used #{}
   :counts {:requested 0 :trials 0 :passed 0 :discarded 0}
   :discards :none})

(defn unsupported-result [engine prop phase capabilities & {:as extra}]
  (assoc (base-result engine prop)
         :status :unsupported
         :unsupported (merge {:phase phase :capabilities (set capabilities)} extra)))

(defn error-result [engine prop phase message data]
  (assoc (base-result engine prop)
         :status :error
         :error {:phase phase :message message :data data}))

(defn compile-bindings
  "Compile every binding, or return the refusal as a run result."
  [engine prop]
  (try
    {:compiled (mapv (fn [[k d]] [k ((:compile engine) d)]) (:bindings prop))}
    (catch Throwable e
      (let [data (ex-data e)]
        (case (:type data)
          ::gen/unsupported-generator
          {:result (assoc (base-result engine prop)
                          :status :unsupported
                          :unsupported {:phase :compile
                                        :capabilities #{}
                                        :generator (gen/structure (:generator data))
                                        :reason (:reason data)})}
          ::gen/invalid-generator
          {:result (error-result engine prop :compile (ex-message e)
                                 {:generator (gen/structure (:generator data))
                                  :reason (:reason data)})}
          ;; Validation should stop malformed input first; anything an
          ;; engine's compiler still throws is reported, not propagated.
          {:result (error-result engine prop :compile (or (ex-message e) (str (type e)))
                                 {:reason :compiler-exception})})))))

(defn generation-result
  "Run result for a generator problem found while generating: a bind result
  or a description passed to draw!. Returns nil for any other error."
  [engine prop e]
  (let [data (ex-data e)]
    (cond
      (gen/invalid-generator? e)
      (error-result engine prop :compile (ex-message e)
                    {:generator (gen/structure (:generator data))
                     :reason (:reason data)
                     :during :generation})

      (gen/unsupported-generator? e)
      (assoc (base-result engine prop)
             :status :unsupported
             :unsupported {:phase :compile :capabilities #{}
                           :generator (gen/structure (:generator data))
                           :reason (:reason data)}))))

(def default-trials 100)

(defn requested-trials [opts] (or (:trials opts) default-trials))

(defn check
  "Run prop on engine. Returns a version 1 run result; never throws for a
  property verdict, an unsupported capability, or a broken generator."
  ([engine prop] (check engine prop {}))
  ([engine prop opts]
   (let [missing (remove (capabilities engine) (:requires prop))
         result (if (seq missing)
                  (unsupported-result engine prop :preflight missing)
                  (let [{:keys [compiled result]} (compile-bindings engine prop)]
                    (or result ((:run engine) prop compiled opts))))]
     (assoc-in result [:counts :requested] (requested-trials opts)))))

(defn undeclared
  "Trial capabilities the body used without declaring. :assume never needs a
  declaration."
  [prop used]
  (disj (reduce disj (set used) (:requires prop)) :assume))

(defn finish
  "Attach shared bookkeeping to an engine's partial run result."
  [prop partial used]
  (let [undeclared (undeclared prop used)]
    (cond-> (assoc partial :capabilities-used (set used))
      (seq undeclared)
      (assoc :warnings [{:kind :undeclared-capabilities :capabilities undeclared}]))))

;; ---------------------------------------------------------------------------
;; Replay

(defn portable-example
  "The concrete example a failing run offers for portable replay."
  [run]
  (when (result/fail? run)
    {:vibe.check/example 1
     :property (:property run)
     :bindings (get-in run [:failure :minimal :bindings])
     :cause (select-keys (get-in run [:failure :minimal :cause]) [:kind :type])}))

(defn replay-portable
  "Re-run a concrete example. Engine-independent by construction.
  Returns {:status :reproduced|:not-reproduced|:unsupported|:incompatible ...}."
  [prop example]
  (let [version-mismatch
        (when-not (= 1 (:vibe.check/example example))
          {:path [:vibe.check/example]
           :expected 1
           :actual (:vibe.check/example example)})
        mismatches (if version-mismatch
                     [version-mismatch]
                     (identity/mismatches (:property example) prop))]
    (if (seq mismatches)
      {:status :incompatible :mismatches mismatches}
      (let [trial (property/replay-example prop example)
            expected (:cause example)
            same-cause? (and (= :fail (:outcome trial))
                             (= (:kind expected) (get-in trial [:cause :kind]))
                             (or (not= :thrown (:kind expected))
                                 (= (:type expected) (get-in trial [:cause :type]))))]
        (cond
          (= :unsupported (:outcome trial))
          {:status :unsupported :capabilities #{(:capability trial)}}
          same-cause? {:status :reproduced :trial trial}
          :else {:status :not-reproduced :trial trial})))))

(defn replay-native
  "Ask the originating engine to reproduce its own failure. The reference must
  name this engine, its version and this property's identity."
  ([engine prop reference] (replay-native engine prop reference {}))
  ([engine prop reference opts]
   (let [version-mismatch
         (when-not (= 1 (:vibe.check/native-reference reference))
           {:path [:vibe.check/native-reference]
            :expected 1
            :actual (:vibe.check/native-reference reference)})
         mismatches (if version-mismatch
                      [version-mismatch]
                      (cond-> (identity/mismatches (:property reference) prop)
                      (not= (:id engine) (get-in reference [:engine :id]))
                      (conj {:path [:engine :id] :expected (get-in reference [:engine :id])
                             :actual (:id engine)})
                      (not= (:version engine) (get-in reference [:engine :version]))
                      (conj {:path [:engine :version] :expected (get-in reference [:engine :version])
                             :actual (:version engine)})))]
     (cond
       (seq mismatches) {:status :incompatible :mismatches mismatches}
       (not (supports? engine :native-replay))
       {:status :unsupported :capabilities #{:native-replay}}
       :else ((:replay-native engine) prop reference opts)))))
