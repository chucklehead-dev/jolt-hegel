(ns hegel.writ
  "Dependency-free projections of Hegel stateful evidence as Writ traces.

  The returned maps use Writ's version-1 trace shape, but this namespace does
  not require Writ. A projected journal is a path for inspection and corpus
  exchange; it is not a Writ `recorded` run because journal entries do not
  necessarily contain a behavior graph's passed values."
  (:require [clojure.edn :as edn]
            [clojure.set :as set]
            [clojure.string :as str]
            [hegel.core :as h]
            [hegel.generator :as g]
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

;; --- Writ type-state explorer plans -----------------------------------------

(defn- invalid-explorer-plan! [reason data]
  (validation/usage-error!
   ::invalid-explorer-plan
   "cannot compile Writ state-graph explorer plan"
   (assoc data :reason reason)))

(defn- type-state-descriptor! [descriptor graph-id]
  (when-not (and (map? descriptor)
                 (= 1 (:writ/graph-descriptors descriptor))
                 (symbol? (:spec descriptor))
                 (symbol? (:target descriptor))
                 (vector? (:graphs descriptor)))
    (invalid-explorer-plan! :invalid-descriptor {}))
  (let [matches (filterv #(and (= :type-state (:kind %))
                               (= graph-id (:id %)))
                         (:graphs descriptor))]
    (when-not (= 1 (count matches))
      (invalid-explorer-plan! :descriptor-graph-mismatch
                              {:graph graph-id :matches (mapv :id matches)}))
    (first matches)))

(defn- explorer-rule-contexts! [rules graph states selected-operations]
  (when-not (and (vector? rules) (seq rules))
    (invalid-explorer-plan! :invalid-rules {}))
  (let [declared-all (group-by #(get-in % [:operation :name]) (:rules graph))
        declared (select-keys declared-all selected-operations)
        contexts
        (mapv
         (fn [{:keys [id operation from apply!] :as rule}]
           (when-not (= #{:id :operation :from :apply!} (set (keys rule)))
             (invalid-explorer-plan! :invalid-rule-fields {:rule id}))
           (let [rule-id (hs/rule-id id)
                 declarations (get declared (:name operation))]
             (when-not (and (map? operation) (seq declarations)
                            (every? #(= operation (:operation %)) declarations))
               (invalid-explorer-plan! :rule-operation-mismatch {:rule rule-id}))
             (let [declared-from (set (map :from declarations))]
               (when-not (and (set? from) (seq from)
                              (= declared-from from)
                              (every? states from))
                 (invalid-explorer-plan! :rule-state-mismatch {:rule rule-id})))
             (when-not (fn? apply!)
               (invalid-explorer-plan! :invalid-rule-callback {:rule rule-id}))
             {:rule rule-id :operation operation :from from :apply! apply!}))
         rules)
        ids (mapv :rule contexts)
        operations (mapv (comp :name :operation) contexts)]
    (when-not (= (count ids) (count (distinct ids)))
      (invalid-explorer-plan! :duplicate-rule-ids {:rules ids}))
    (when-not (= (set operations) (set (keys declared)))
      (invalid-explorer-plan! :missing-rule-operations
                              {:operations operations}))
    (when-not (= (count operations) (count (distinct operations)))
      (invalid-explorer-plan! :duplicate-rule-operations
                              {:operations operations}))
    contexts))

(defn- checked-selection! [selection declared]
  (when-not (and (map? selection)
                 (= #{:scope :operations :omitted} (set (keys selection)))
                 (contains? #{:partial :complete} (:scope selection))
                 (vector? (:operations selection))
                 (seq (:operations selection))
                 (every? symbol? (:operations selection))
                 (= (count (:operations selection))
                    (count (distinct (:operations selection))))
                 (vector? (:omitted selection))
                 (every? symbol? (:omitted selection))
                 (= (count (:omitted selection))
                    (count (distinct (:omitted selection))))
                 (empty? (set/intersection (set (:operations selection))
                                           (set (:omitted selection))))
                 (= (set declared)
                    (set (concat (:operations selection)
                                 (:omitted selection))))
                 (= (:scope selection)
                    (if (seq (:omitted selection)) :partial :complete)))
    (invalid-explorer-plan! :invalid-selection {:selection selection}))
  selection)

(defn- selection-context! [plan graph]
  (let [version (:writ/state-graph-explorer-plan plan)
        declared (vec (distinct (map #(get-in % [:operation :name])
                                     (:rules graph))))]
    (case version
      1 {:operations declared :omitted [] :scope :complete}
      2 (checked-selection! (:selection plan) declared)
      3 (checked-selection! (:selection plan) declared)
      (invalid-explorer-plan! :unsupported-version {:version version}))))

(defn- explorer-context! [plan]
  (when-not (map? plan)
    (invalid-explorer-plan! :invalid-plan {}))
  (when-not (contains? #{1 2 3} (:writ/state-graph-explorer-plan plan))
    (invalid-explorer-plan! :unsupported-version
                            {:version (:writ/state-graph-explorer-plan plan)}))
  (let [expected (cond-> #{:writ/state-graph-explorer-plan :descriptor :graph
                           :initial :max-steps :states :rules}
                   (contains? #{2 3} (:writ/state-graph-explorer-plan plan))
                   (conj :selection))]
    (when-not (= expected (set (keys plan)))
      (invalid-explorer-plan! :invalid-plan-fields {})))
  (when-not (symbol? (:graph plan))
    (invalid-explorer-plan! :invalid-graph {:graph (:graph plan)}))
  (when-not (and (set? (:states plan)) (seq (:states plan)))
    (invalid-explorer-plan! :invalid-states {}))
  (when-not (and (integer? (:max-steps plan))
                 (<= 1 (:max-steps plan) Long/MAX_VALUE))
    (invalid-explorer-plan! :invalid-max-steps {:max-steps (:max-steps plan)}))
  (let [graph (type-state-descriptor! (:descriptor plan) (:graph plan))
        states (:states plan)
        descriptor-states (set (map :id (:states graph)))
        initial (:initial plan)
        selection (selection-context! plan graph)]
    (when-not (= states descriptor-states)
      (invalid-explorer-plan! :descriptor-states-mismatch {}))
    (when-not (and (map? initial) (= #{:state :value} (set (keys initial)))
                   (contains? states (:state initial))
                   (= (:state initial) (first (:start graph))))
      (invalid-explorer-plan! :invalid-initial {:initial initial}))
    (when-not (= (:max-steps plan) (get-in graph [:testing :depth]))
      (invalid-explorer-plan! :max-steps-mismatch
                              {:max-steps (:max-steps plan)}))
    {:plan plan
     :graph graph
     :selection selection
     :rules (explorer-rule-contexts! (:rules plan) graph states
                                     (:operations selection))}))

(defn- type-state-callback-error [error]
  (let [propagating (some #(when (signal/propagate? %) %)
                          (take-while some? (iterate ex-cause error)))
        _ (when propagating (throw propagating))
        data (ex-data error)]
    (cond
      (:writ/usage-error? data)
      (throw (ex-info "Writ explorer callback rejected its invocation"
                      (assoc (select-keys data [:reason :rule :state])
                             :type ::explorer-callback-usage
                             :hegel/usage-error? true)
                      error))
      (= :invalid-landing (:writ/error data))
      (do
        (journal/entry! (fn [] {:outcome :mismatch}))
        (throw (ex-info "Writ type-state transition mismatch"
                        (merge
                         {:type ::type-state-mismatch
                          :hegel/origin "hegel.writ/type-state-mismatch"}
                         (select-keys data [:reason :rule :from :allowed
                                            :matching-states :actual]))
                        error)))
      (= :target-threw (:writ/error data))
      (do
        (journal/entry! (fn [] {:outcome :threw}))
        (throw (ex-info "Writ type-state operation threw"
                        (merge {:type ::type-state-operation
                                :hegel/origin "hegel.writ/type-state-operation"}
                               (select-keys data [:rule :from]))
                        error)))
      :else
      (throw (ex-info "Writ explorer callback failed"
                      {:type ::explorer-callback-failed
                       :hegel/usage-error? true}
                      error)))))

(defn- type-state-options! [opts]
  (when-not (map? opts)
    (invalid-explorer-plan! :invalid-options {:options opts}))
  (validation/reject-unknown-keys!
   ::invalid-explorer-plan "Writ type-state adapter"
   #{:argument-generators} opts)
  (let [argument-generators (get opts :argument-generators {})]
    (when-not (map? argument-generators)
      (invalid-explorer-plan! :invalid-argument-generators
                              {:argument-generators argument-generators}))
    argument-generators))

(defn- argument-generators! [version rules supplied]
  (if (not= 3 version)
    (do
      (when (seq supplied)
        (invalid-explorer-plan! :unsupported-argument-generators
                                {:plan-version version
                                 :operations (vec (sort-by str (keys supplied)))}))
      {})
    (let [required
          (into {}
                (keep (fn [{:keys [operation]}]
                        (let [arguments (:arguments operation)]
                          (when-not (and (vector? arguments)
                                         (every? #(and (map? %)
                                                       (= :generated (:kind %)))
                                                 arguments))
                            (invalid-explorer-plan!
                             :invalid-generated-arguments
                             {:operation (:name operation)
                              :arguments arguments}))
                          (when (seq arguments)
                            [(:name operation) (count arguments)]))))
                rules)
          required-keys (set (keys required))
          supplied-keys (set (keys supplied))
          missing (vec (sort-by str (set/difference required-keys supplied-keys)))
          unknown (vec (sort-by str (set/difference supplied-keys required-keys)))]
      (when (seq missing)
        (invalid-explorer-plan! :missing-argument-generators
                                {:operations missing}))
      (when (seq unknown)
        (invalid-explorer-plan! :unknown-argument-generators
                                {:operations unknown}))
      (doseq [[operation expected] required
              :let [generators (get supplied operation)]]
        (when-not (and (vector? generators)
                       (= expected (count generators)))
          (invalid-explorer-plan! :argument-generator-count
                                  {:operation operation
                                   :expected expected
                                   :actual (when (vector? generators)
                                             (count generators))}))
        (when-not (every? g/generator? generators)
          (invalid-explorer-plan! :invalid-argument-generator
                                  {:operation operation})))
      supplied)))

(defn- apply-type-state-rule
  [states version generators {:keys [apply! operation]} current]
  (let [generated? (and (= 3 version) (seq (:arguments operation)))
        arguments (when generated? (mapv h/draw! generators))
        next-state (try (if generated?
                          (apply! current arguments)
                          (apply! current))
                        (catch Throwable error
                          (type-state-callback-error error)))]
    (when-not (and (map? next-state)
                   (= #{:state :value} (set (keys next-state)))
                   (contains? states (:state next-state)))
      (invalid-explorer-plan! :invalid-callback-result {}))
    (journal/entry! (fn [] {:outcome :applied}))
    next-state))

(defn type-state-machine
  "Compile a Writ state-graph explorer plan into a Hegel state machine.

  The plan is ephemeral and must come from Writ's
  `state-graph-explorer-plan`; its callbacks retain Writ's refinement and
  edge semantics. Returns a machine, the Writ depth as recommended run options,
  and provenance.

  Version 3 plans draw caller-supplied `:argument-generators`, keyed by Writ
  operation symbol and aligned with the operation's generated arguments.
  Writ's callbacks retain invocation and landing semantics. Journals record
  outcomes only, never generated arguments or raw state values."
  ([plan] (type-state-machine plan {}))
  ([plan opts]
   (let [{:keys [graph rules selection]} (explorer-context! plan)
         version (:writ/state-graph-explorer-plan plan)
         supplied (type-state-options! opts)
         argument-generators (argument-generators! version rules supplied)
         states (:states plan)
         machine-rules
         (mapv (fn [{:keys [rule from operation] :as context}]
                 (let [generators (get argument-generators (:name operation) [])]
                   (hs/rule rule {:precondition #(contains? from (:state %))}
                            #(apply-type-state-rule states version generators
                                                    context %))))
               rules)
         generator-provenance
         (when (= 3 version)
           {:source :caller
            :operations
            (into (sorted-map)
                  (map (fn [[operation generators]]
                         [operation (count generators)]))
                  argument-generators)})]
     {:machine {:initial-state (:initial plan) :rules machine-rules}
      :run-options {:stateful-step-count (:max-steps plan)}
      :provenance
      (cond->
       {:source :writ/type-state
        :plan-version version
        :descriptor-version 1
        :spec (get-in plan [:descriptor :spec])
        :target (get-in plan [:descriptor :target])
        :graph (:id graph)
        :selection selection
        :rules (mapv #(select-keys % [:rule :operation :from]) rules)
        :not-checked (cond-> #{:all-paths :final-reachability
                              :writ-proof-obligations}
                       (= :partial (:scope selection))
                       (conj :omitted-operations))}
        generator-provenance
        (assoc :argument-generators generator-provenance))})))

;; --- Writ law execution plans ----------------------------------------------

(defn- invalid-law-plan! [reason data]
  (validation/usage-error!
   ::invalid-law-plan
   "cannot compile Writ law execution plan"
   (assoc data :reason reason)))

(defn- law-plan-context! [plan]
  (when-not (and (map? plan)
                 (= #{:writ/law-execution-plan :spec :target :laws}
                    (set (keys plan))))
    (invalid-law-plan! :invalid-plan {}))
  (when-not (= 1 (:writ/law-execution-plan plan))
    (invalid-law-plan! :unsupported-version
                       {:version (:writ/law-execution-plan plan)}))
  (when-not (symbol? (:spec plan))
    (invalid-law-plan! :invalid-spec {:spec (:spec plan)}))
  (when-not (symbol? (:target plan))
    (invalid-law-plan! :invalid-target {:target (:target plan)}))
  (when-not (and (vector? (:laws plan)) (seq (:laws plan)))
    (invalid-law-plan! :invalid-laws {}))
  (let [laws
        (mapv
         (fn [{:keys [id bindings evaluate!] :as law}]
           (when-not (= #{:id :bindings :evaluate!} (set (keys law)))
             (invalid-law-plan! :invalid-law-fields {:law id}))
           (when-not (symbol? id)
             (invalid-law-plan! :invalid-law-id {:law id}))
           (when-not (and (vector? bindings) (seq bindings)
                          (every? #(and (map? %)
                                        (= #{:name :type} (set (keys %)))
                                        (symbol? (:name %)))
                                  bindings))
             (invalid-law-plan! :invalid-bindings {:law id}))
           (when-not (= (count bindings)
                        (count (distinct (map :name bindings))))
             (invalid-law-plan! :duplicate-bindings {:law id}))
           (when-not (fn? evaluate!)
             (invalid-law-plan! :invalid-evaluator {:law id}))
           law)
         (:laws plan))
        ids (mapv :id laws)]
    (when-not (= (count ids) (count (distinct ids)))
      (invalid-law-plan! :duplicate-law-ids {:laws ids}))
    laws))

(defn- default-law-generator [type]
  (case type
    Int {:generator (g/integer)
         :domain {:kind :signed-integer :min -9223372036854775808N
                  :max 9223372036854775807}}
    Nat {:generator (g/integer 0 9223372036854775807)
         :domain {:kind :natural-integer :min 0 :max 9223372036854775807}}
    Bool {:generator (g/boolean) :domain {:kind :boolean}}
    String {:generator (g/string {:max-size 100})
            :domain {:kind :string :max-size 100}}
    Char {:generator (g/fmap first (g/character {:max-codepoint 65535}))
          :domain {:kind :utf16-character}}
    Unit {:generator (g/just nil) :domain {:kind :unit}}
    nil))

(defn- derived-law-input [law]
  (let [parts (mapv #(default-law-generator (:type %)) (:bindings law))]
    (when (every? some? parts)
      {:generator (g/tuple* (mapv :generator parts))
       :domains (mapv :domain parts)})))

(defn- law-input-generators! [laws opts]
  (when-not (map? opts)
    (invalid-law-plan! :invalid-options {:options opts}))
  (validation/reject-unknown-keys!
   ::invalid-law-plan "Writ law adapter" #{:input-generators} opts)
  (let [supplied (get opts :input-generators {})]
    (when-not (map? supplied)
      (invalid-law-plan! :invalid-input-generators {}))
    (let [required (set (map :id laws))
          actual (set (keys supplied))
          unknown (vec (sort-by str (set/difference actual required)))]
      (when (seq unknown)
        (invalid-law-plan! :unknown-input-generators {:laws unknown}))
      (doseq [[law generator] supplied]
        (when-not (g/generator? generator)
          (invalid-law-plan! :invalid-input-generator {:law law})))
      (into {}
            (map (fn [law]
                   (let [id (:id law)]
                     (if-let [generator (get supplied id)]
                       [id {:generator generator :source :caller}]
                       (if-let [derived (derived-law-input law)]
                         [id (assoc derived :source :derived)]
                         (invalid-law-plan!
                          :missing-input-generator
                          {:law id
                           :types (mapv :type (:bindings law))})))))
            laws)))))

(defn- law-property [spec {:keys [id bindings evaluate!]} generator]
  (fn [_]
    (let [values (h/draw! generator "bindings")]
      (when-not (and (vector? values) (= (count bindings) (count values)))
        (invalid-law-plan! :invalid-generated-bindings
                           {:law id :expected (count bindings)}))
      (let [verdict (evaluate! values)]
        (case (:result verdict)
        :pass nil
        :discard (h/assume! false)
        :fail (throw (ex-info "Writ law failed"
                              {:type ::law-failed
                               :hegel/origin (str "hegel.writ/law-failed/"
                                                  spec "/" id)
                               :writ/law id
                               :input (zipmap (map :name bindings) values)
                               :detail (:detail verdict)}))
        (invalid-law-plan! :invalid-evaluator-result {:law id}))))))

(defn law-properties
  "Compile a Writ v1 law execution plan into independent Hegel properties.

  Built-in Writ `Int`, `Nat`, `Bool`, `String`, `Char`, and `Unit` binders are
  mapped to native Hegel generators. Optional `:input-generators` entries
  override individual laws with one generator producing the complete vector of
  binder values. A whole-input override permits correlated values and shrinks
  the binding environment as one unit. Writ's callback remains authoritative
  for type conformance, implication/discard semantics and the verdict.

  Returns ephemeral `:properties`, one per law, plus callback-free provenance.
  A generated pass is evidence, never a Writ proof."
  [plan opts]
  (let [laws (law-plan-context! plan)
        inputs (law-input-generators! laws opts)]
    {:properties
     (mapv (fn [law]
             {:law (:id law)
              :property (law-property (:spec plan) law
                                      (get-in inputs [(:id law) :generator]))})
           laws)
     :provenance
     {:source :writ/law
      :plan-version 1
      :spec (:spec plan)
      :target (:target plan)
      :laws (mapv (fn [{:keys [id bindings]}]
                    {:id id
                     :bindings (mapv #(select-keys % [:name :type]) bindings)})
                  laws)
      :input-generators
      {:shape :binding-vector
       :laws (into (sorted-map)
                   (map (fn [[law {:keys [source domains]}]]
                          [law (cond-> {:source source}
                                 domains (assoc :domains domains))]))
                   inputs)}
      :not-checked #{:proof :writ-generator-equivalence
                     :adequacy :termination-obligations}}}))
