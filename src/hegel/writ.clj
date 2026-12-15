(ns hegel.writ
  "Dependency-free projections of Hegel stateful evidence as Writ traces.

  The returned maps use Writ's version-1 trace shape, but this namespace does
  not require Writ. A projected journal is a path for inspection and corpus
  exchange; it is not a Writ `recorded` run because journal entries do not
  necessarily contain a behavior graph's passed values."
  (:require [clojure.edn :as edn]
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
