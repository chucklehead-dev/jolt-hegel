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
        steps (step-map events (:rule->step opts))
        result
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
    result))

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

(defn- writ-simple-symbol? [value]
  (and (symbol? value) (nil? (namespace value))))

(defn- finite-number? [value]
  (and (number? value)
       (let [value (double value)]
         (and (= value value) (< ##-Inf value ##Inf)))))

(defn- validate-data-type! [type {:keys [kind parameters constructors]
                                  :as descriptor}]
  (when-not (and (= #{:kind :parameters :constructors}
                    (set (keys descriptor)))
                 (= :data kind)
                 (vector? parameters)
                 (every? writ-simple-symbol? parameters)
                 (= (count parameters) (count (distinct parameters)))
                 (vector? constructors))
    (invalid-law-plan! :invalid-type-descriptor {:declared-type type}))
  (doseq [{:keys [tag fields] :as constructor} constructors]
    (when-not (and (map? constructor)
                   (= #{:tag :fields} (set (keys constructor)))
                   (keyword? tag) (nil? (namespace tag))
                   (vector? fields))
      (invalid-law-plan! :invalid-constructor-descriptor
                         {:declared-type type})))
  (when-not (= (count constructors)
               (count (distinct (map :tag constructors))))
    (invalid-law-plan! :duplicate-constructor-tags
                       {:declared-type type})))

(defn- validate-refinement-type! [type {:keys [kind base generate]
                                        :as descriptor}]
  (when-not
   (and (= #{:kind :base :generate} (set (keys descriptor)))
        (= :refinement kind)
        (map? generate)
        (case (:kind generate)
          :range (and (= 'Double base)
                      (= #{:kind :min :max} (set (keys generate)))
                      (finite-number? (:min generate))
                      (finite-number? (:max generate))
                      (<= (double (:min generate)) (double (:max generate))))
          :base (= #{:kind} (set (keys generate)))
          false))
    (invalid-law-plan! :invalid-refinement-descriptor
                       {:declared-type type})))

(defn- validate-law-types! [version types]
  (when-not (map? types)
    (invalid-law-plan! :invalid-types {}))
  (doseq [[type descriptor] types]
    (when-not (and (writ-simple-symbol? type) (map? descriptor))
      (invalid-law-plan! :invalid-type-descriptor {:declared-type type}))
    (case (:kind descriptor)
      :data (validate-data-type! type descriptor)
      :refinement (if (= 3 version)
                    (validate-refinement-type! type descriptor)
                    (invalid-law-plan! :invalid-type-descriptor
                                       {:declared-type type}))
      (invalid-law-plan! :invalid-type-descriptor {:declared-type type})))
  types)

(defn- law-plan-context! [plan]
  (when-not (map? plan)
    (invalid-law-plan! :invalid-plan {}))
  (let [version (:writ/law-execution-plan plan)
        fields (case version
                 1 #{:writ/law-execution-plan :spec :target :laws}
                 2 #{:writ/law-execution-plan :spec :target :types :laws}
                 3 #{:writ/law-execution-plan :spec :target :types :laws}
                 (invalid-law-plan! :unsupported-version {:version version}))]
    (when-not (= fields (set (keys plan)))
      (invalid-law-plan! :invalid-plan-fields {:version version})))
  (when-not (symbol? (:spec plan))
    (invalid-law-plan! :invalid-spec {:spec (:spec plan)}))
  (when-not (symbol? (:target plan))
    (invalid-law-plan! :invalid-target {:target (:target plan)}))
  (when-not (and (vector? (:laws plan)) (seq (:laws plan)))
    (invalid-law-plan! :invalid-laws {}))
  (let [version (:writ/law-execution-plan plan)
        laws
        (mapv
         (fn [{:keys [id bindings logic evaluate!] :as law}]
           (when-not (= (cond-> #{:id :bindings :evaluate!}
                          (contains? #{2 3} version) (conj :logic))
                        (set (keys law)))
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
           (when (and (contains? #{2 3} version)
                      (not (and (map? logic)
                                (= #{:kind} (set (keys logic)))
                                (contains? #{:implication :unconditional}
                                           (:kind logic)))))
             (invalid-law-plan! :invalid-law-logic {:law id}))
           law)
         (:laws plan))
        ids (mapv :id laws)]
    (when-not (= (count ids) (count (distinct ids)))
      (invalid-law-plan! :duplicate-law-ids {:laws ids}))
    (when (contains? #{2 3} version)
      (validate-law-types! version (:types plan)))
    {:version version :laws laws :types (:types plan)}))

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
    Keyword {:generator
             (g/fmap keyword
                     (g/string
                      {:min-size 1 :max-size 20
                       :alphabet
                       "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"}))
             :domain {:kind :keyword :min-size 1 :max-size 20
                      :alphabet :portable-identifier}}
    Unit {:generator (g/just nil) :domain {:kind :unit}}
    nil))

(declare derived-type-generator writ-shape-generator)

(defn- applied-type [type]
  (if (and (seq? type) (seq type))
    [(first type) (vec (rest type))]
    [type []]))

(defn- substitute-type [type substitution]
  (cond
    (symbol? type) (get substitution type type)
    (seq? type) (apply list (map #(substitute-type % substitution) type))
    :else type))

(defn- instantiated-type [type arguments]
  (if (seq arguments) (apply list type arguments) type))

(defn- constructor-part
  [types declared-type arguments stack substitution self-generator
   {:keys [tag fields]}]
  (let [self-type (instantiated-type declared-type arguments)
        fields (mapv #(substitute-type % substitution) fields)
        parts
        (mapv (fn [field]
                (if (= self-type field)
                  (when self-generator
                    {:generator self-generator
                     :domain {:kind :recursive-reference :type self-type}})
                  (derived-type-generator types field (conj stack declared-type))))
              fields)]
    (when (every? some? parts)
      {:generator
       (if (seq parts)
         (g/fmap (fn [values] (into [tag] values))
                 (g/tuple* (mapv :generator parts)))
         (g/just [tag]))
       :domain {:tag tag :fields (mapv :domain parts)}})))

(defn- choice-generator [parts]
  (if (= 1 (count parts))
    (:generator (first parts))
    (g/one-of (mapv :generator parts))))

(defn- data-type-generator [types type arguments stack]
  (when-let [{:keys [kind parameters constructors]} (get types type)]
    (when (and (= :data kind)
               (= (count parameters) (count arguments)))
      ;; Guard by declaration name, not instantiation: `(Grow a) ->
      ;; (Grow (List a))` must not evade the cycle check forever. Direct,
      ;; same-instantiation self references are compiled by this invocation;
      ;; nested, parameter-changing and mutual recursion still stop here.
      (when-not (contains? stack type)
        (let [substitution (zipmap parameters arguments)
              self-type (instantiated-type type arguments)
              recursive-constructor?
              (fn [{:keys [fields]}]
                (some #(= self-type (substitute-type % substitution)) fields))
              leaves (vec (remove recursive-constructor? constructors))
              branches (vec (filter recursive-constructor? constructors))
              leaf-parts (mapv #(constructor-part types type arguments stack
                                                  substitution nil %)
                               leaves)
              probe (g/just ::recursive-reference)
              branch-parts (mapv #(constructor-part types type arguments stack
                                                    substitution probe %)
                                 branches)
              supported? (and (seq leaf-parts)
                              (every? some? leaf-parts)
                              (every? some? branch-parts))]
          (when supported?
            {:generator
             (if (seq branches)
               (g/recursive
                (choice-generator leaf-parts)
                (fn [child]
                  (choice-generator
                   (mapv #(constructor-part types type arguments stack
                                            substitution child %)
                         branches))))
               (choice-generator leaf-parts))
             :domain {:kind :writ-data
                      :type self-type
                      :recursive? (boolean (seq branches))
                      :constructors (mapv :domain
                                          (concat leaf-parts branch-parts))}}))))))

(defn- refinement-type-generator [types type arguments stack]
  (when (and (empty? arguments) (not (contains? stack type)))
    (let [{:keys [kind base generate]} (get types type)]
      (when (= :refinement kind)
        (case (:kind generate)
          :range
          {:generator (g/double {:min (:min generate)
                                 :max (:max generate)
                                 :nan? false
                                 :infinity? false})
           :domain {:kind :writ-refinement
                    :type type
                    :base base
                    :generate generate}}

          :base
          (when-let [part (writ-shape-generator types base (conj stack type))]
            {:generator (:generator part)
             :domain {:kind :writ-refinement
                      :type type
                      :base base
                      :generate generate
                      :base-domain (:domain part)}})

          nil)))))

(defn- derived-type-generator [types type stack]
  (writ-shape-generator types type stack))

(declare declared-writ-type? unsupported-data-limitation)

(defn- derived-law-input [types law binding-generators]
  (let [mixed? (seq binding-generators)
        parts (mapv (fn [{:keys [name type]}]
                      (if-let [generator (get binding-generators name)]
                        {:generator generator :overridden? true}
                        (or (derived-type-generator types type #{})
                            (when mixed?
                              (invalid-law-plan!
                               :missing-binding-generator
                               {:law (:id law) :binding name
                                :declared-type type
                                :limitation
                                (when (declared-writ-type? types type)
                                  (unsupported-data-limitation types [type]))
                                :remedy :supply-binding-generator})))))
                    (:bindings law))]
    (when (every? some? parts)
      {:generator (g/tuple* (mapv :generator parts))
       :domains (mapv (fn [{:keys [domain overridden?]}]
                        (if mixed?
                          (if overridden?
                            {:source :caller}
                            (assoc domain :source :derived))
                          domain))
                      parts)
       :source (cond
                 (empty? binding-generators) :derived
                 (= (count binding-generators) (count (:bindings law)))
                 :caller-bindings
                 :else :mixed)})))

(defn- declared-writ-type? [types type]
  (contains? types (first (applied-type type))))

(defn- unsupported-data-limitation [types binding-types]
  (if (some (fn [type]
              (let [[name _] (applied-type type)]
                (and (contains? types name)
                     (= :data (get-in types [name :kind]))
                     (empty? (get-in types [name :constructors])))))
            binding-types)
    :uninhabited-data
    :recursive-record-or-unsupported-type-form))

(defn- checked-law-generator-map! [laws supplied reason unknown-reason]
  (when-not (map? supplied)
    (invalid-law-plan! reason {}))
  (let [required (set (map :id laws))
        unknown (vec (sort-by str (set/difference (set (keys supplied))
                                                    required)))]
    (when (seq unknown)
      (invalid-law-plan! unknown-reason {:laws unknown})))
  supplied)

(defn- checked-binding-generators! [laws supplied]
  (checked-law-generator-map! laws supplied
                              :invalid-binding-generators
                              :unknown-binding-generator-laws)
  (let [laws-by-id (into {} (map (juxt :id identity)) laws)]
    (doseq [[law generators] supplied]
      (when-not (map? generators)
        (invalid-law-plan! :invalid-law-binding-generators {:law law}))
      (when (empty? generators)
        (invalid-law-plan! :empty-law-binding-generators {:law law}))
      (let [known (set (map :name (:bindings (get laws-by-id law))))
            unknown (vec (sort-by str (set/difference (set (keys generators))
                                                        known)))]
        (when (seq unknown)
          (invalid-law-plan! :unknown-binding-generators
                             {:law law :bindings unknown})))
      (doseq [[binding generator] generators]
        (when-not (g/generator? generator)
          (invalid-law-plan! :invalid-binding-generator
                             {:law law :binding binding})))))
  supplied)

(defn- compiled-law-input [types law whole-generator binding-generators]
  (let [id (:id law)]
    (if whole-generator
      {:generator whole-generator :source :caller}
      (if-let [derived (derived-law-input types law binding-generators)]
        derived
        (let [binding-types (mapv :type (:bindings law))]
          (if (some #(declared-writ-type? types %) binding-types)
            (invalid-law-plan!
             :unsupported-automatic-generator
             {:law id :types binding-types
              :limitation (unsupported-data-limitation types binding-types)
              :remedy :supply-input-generator})
            (invalid-law-plan!
             :missing-input-generator
             {:law id :types binding-types})))))))

(defn- law-input-generators! [types laws opts]
  (when-not (map? opts)
    (invalid-law-plan! :invalid-options {:options opts}))
  (validation/reject-unknown-keys!
   ::invalid-law-plan "Writ law adapter"
   #{:input-generators :binding-generators} opts)
  (let [whole (checked-law-generator-map!
               laws (get opts :input-generators {})
               :invalid-input-generators :unknown-input-generators)
        bindings (checked-binding-generators!
                  laws (get opts :binding-generators {}))
        conflicts (vec (sort-by str (set/intersection (set (keys whole))
                                                       (set (keys bindings)))))]
    (when (seq conflicts)
      (invalid-law-plan! :conflicting-input-generators {:laws conflicts}))
    (doseq [[law generator] whole]
      (when-not (g/generator? generator)
        (invalid-law-plan! :invalid-input-generator {:law law})))
    (into {}
          (map (fn [law]
                 [(:id law)
                  (compiled-law-input types law
                                      (get whole (:id law))
                                      (get bindings (:id law) {}))]))
          laws)))

(defn- law-path-labels [spec target law]
  ;; Each law run is independent. A compact deterministic namespace keeps raw
  ;; observation reports stable while preventing ordinary application labels
  ;; from colliding accidentally. This is evidence integrity for cooperative
  ;; targets, not a security boundary against a target that forges internals.
  (let [token (str (hash (pr-str [spec target law])))
        prefix (str "writ.law.internal/" token "/")]
    {:hypothesis-true (str prefix "hypothesis-true")
     :hypothesis-false (str prefix "hypothesis-false")
     :unconditional (str prefix "unconditional")}))

(defn- validate-law-verdict! [id logic verdict]
  (let [result (:result verdict)
        path (:path verdict)]
    (when-not (contains? #{:pass :discard :fail} result)
      (invalid-law-plan! :invalid-evaluator-result {:law id}))
    (when logic
      (let [expected (case [(:kind logic) result]
                       [:implication :discard] :hypothesis-false
                       [:implication :pass] :hypothesis-true
                       [:implication :fail] :hypothesis-true
                       [:unconditional :pass] :unconditional
                       [:unconditional :fail] :unconditional
                       nil)]
        (when-not (= expected path)
          (invalid-law-plan! :invalid-evaluator-path
                             {:law id :logic (:kind logic)
                              :result result :path path})))))
  verdict)

(defn- law-property [spec {:keys [id bindings logic evaluate!]} generator path-labels]
  (fn [_]
    (let [values (h/draw! generator "bindings")]
      (when-not (and (vector? values) (= (count bindings) (count values)))
        (invalid-law-plan! :invalid-generated-bindings
                           {:law id :expected (count bindings)}))
      (let [verdict (validate-law-verdict! id logic (evaluate! values))]
        (when-let [label (get path-labels (:path verdict))]
          (h/event! label))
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

(def ^:private law-coverage-keys
  #{:min-hypothesis-true :min-hypothesis-false :min-conclusion-checks
    :max-discard-ratio})

(defn- checked-law-coverage! [requirements]
  (when-not (and (map? requirements) (seq requirements))
    (invalid-law-plan! :invalid-law-coverage {}))
  (when-let [unknown (seq (remove law-coverage-keys (keys requirements)))]
    (invalid-law-plan! :unknown-law-coverage
                       {:options (vec (sort-by str unknown))}))
  (doseq [key [:min-hypothesis-true :min-hypothesis-false
               :min-conclusion-checks]
          :when (contains? requirements key)]
    (validation/require-integer-range! ::invalid-law-plan key
                                       (get requirements key)
                                       1 18446744073709551615N))
  (when (contains? requirements :max-discard-ratio)
    (let [ratio (:max-discard-ratio requirements)]
      (when-not (and (number? ratio)
                     (<= 0.0 (double ratio) 1.0)
                     (< ##-Inf (double ratio) ##Inf))
        (invalid-law-plan! :invalid-discard-ratio {}))))
  requirements)

(def ^:private completed-law-statuses [:valid :invalid :interesting])

(defn- all-outcomes [counts]
  (reduce + 0 (map #(get counts % 0) completed-law-statuses)))

(defn- validated-law-path-counts! [law logic result path-labels]
  (let [summary (get-in result [:observations :exploration])
        counts (into {}
                     (map (fn [[path label]]
                            [path (get-in summary [:events label] {})]))
                     path-labels)
        known-outcomes?
        (every? #(set/subset? (set (keys %)) (set completed-law-statuses))
                (vals counts))
        complete?
        (and known-outcomes?
             (case (:kind logic)
          :implication
          (and (zero? (all-outcomes (:unconditional counts)))
               (every? (fn [status]
                         (= (get-in summary [:cases status] 0)
                            (+ (get-in counts [:hypothesis-true status] 0)
                               (get-in counts [:hypothesis-false status] 0))))
                       completed-law-statuses))

          :unconditional
          (and (zero? (all-outcomes (:hypothesis-true counts)))
               (zero? (all-outcomes (:hypothesis-false counts)))
               (every? (fn [status]
                         (= (get-in summary [:cases status] 0)
                            (get-in counts [:unconditional status] 0)))
                       completed-law-statuses))

          false))]
    (when-not complete?
      (invalid-law-plan! :invalid-law-observations {:law law}))
    counts))

(defn law-coverage
  "Summarize confirmed generation-only semantic paths for one compiled law.

  `compiled-law` is one entry returned under `law-properties :properties`.
  The Hegel run must enable `:observations? true` and explicitly use only the
  `:generate` phase. This restriction keeps shrinking, targeting and replay
  attempts out of non-vacuity counts. The non-empty requirements map may set positive
  `:min-hypothesis-true`, `:min-hypothesis-false`, or
  `:min-conclusion-checks` counts and a `:max-discard-ratio` from zero to one.
  Unconditional laws accept only `:min-conclusion-checks`.

  The verdict is run-level evidence. It never creates a shrinkable property
  failure or describes generated evidence as proof."
  [{:keys [law logic] path-labels ::path-labels} result requirements]
  (checked-law-coverage! requirements)
  (when-not (and (symbol? law)
                 (map? logic)
                 (contains? #{:implication :unconditional} (:kind logic)))
    (invalid-law-plan! :law-coverage-requires-v2 {:law law}))
  (when (and (= :unconditional (:kind logic))
             (some #(contains? requirements %)
                   [:min-hypothesis-true :min-hypothesis-false
                    :max-discard-ratio]))
    (invalid-law-plan! :inapplicable-law-coverage
                       {:law law :logic :unconditional
                        :options (vec (sort-by str
                                              (filter #(contains? requirements %)
                                                      [:min-hypothesis-true
                                                       :min-hypothesis-false
                                                       :max-discard-ratio])))}))
  (when-not (= :generation-only (get-in result [:observations :scope]))
    (invalid-law-plan! :law-coverage-requires-generation-only {:law law}))
  (when-not (and (map? path-labels)
                 (= #{:hypothesis-true :hypothesis-false :unconditional}
                    (set (keys path-labels)))
                 (every? string? (vals path-labels)))
    (invalid-law-plan! :invalid-compiled-law {:law law}))
  (let [path-counts (validated-law-path-counts!
                     law logic result path-labels)
        true-counts (:hypothesis-true path-counts)
        false-counts (:hypothesis-false path-counts)
        unconditional-counts (:unconditional path-counts)
        hypothesis-true (all-outcomes true-counts)
        hypothesis-false (all-outcomes false-counts)
        unconditional (all-outcomes unconditional-counts)
        conclusion-checks (if (= :implication (:kind logic))
                            hypothesis-true unconditional)
        total (+ hypothesis-true hypothesis-false)
        discard-ratio (when (pos? total) (/ (double hypothesis-false) total))
        actual {:hypothesis-true hypothesis-true
                :hypothesis-false hypothesis-false
                :conclusion-checks conclusion-checks
                :conclusion-passed (if (= :implication (:kind logic))
                                     (get true-counts :valid 0)
                                     (get unconditional-counts :valid 0))
                :conclusion-failed (if (= :implication (:kind logic))
                                     (get true-counts :interesting 0)
                                     (get unconditional-counts :interesting 0))
                :discard-ratio discard-ratio}
        checks
        (mapv
         (fn [[key expected]]
           (let [[actual-key comparison]
                 (case key
                   :min-hypothesis-true [:hypothesis-true >=]
                   :min-hypothesis-false [:hypothesis-false >=]
                   :min-conclusion-checks [:conclusion-checks >=]
                   :max-discard-ratio [:discard-ratio <=])
                 observed (get actual actual-key)
                 passed? (and (some? observed) (comparison observed expected))]
             {:requirement key :expected expected :actual observed
              :passed? (boolean passed?)}))
         (sort-by key requirements))]
    {:law law
     :logic (:kind logic)
     :scope :generation-only
     :confirmed? true
     :counts actual
     :requirements requirements
     :checks checks
     :passed? (every? :passed? checks)}))

(defn law-properties
  "Compile a Writ v1, v2 or v3 law execution plan into independent Hegel properties.

  Built-in Writ scalar, literal, tuple, option, union, list, vector, set, map,
  and fixed-map binders are mapped to native Hegel generators. V2 Writ data
  descriptors are also derived, including constructor fields, instantiated
  type parameters, and direct same-instantiation recursion. V3 additionally
  derives finite inclusive `Double` refinement ranges, including when nested
  inside supported data and collection shapes. Optional
  `:input-generators` entries override individual laws with one generator
  producing the complete vector of binder values. A whole-input override
  permits correlated values and shrinks the binding environment as one unit.
  `:binding-generators` entries sparsely replace named binders while remaining
  binders are derived and assembled in declaration order. The two override
  forms cannot name the same law. Writ's callback remains authoritative for
  type conformance, implication/discard semantics and the verdict.

  Returns ephemeral `:properties`, one per law, plus callback-free provenance.
  A generated pass is evidence, never a Writ proof."
  [plan opts]
  (let [{:keys [version laws types]} (law-plan-context! plan)
        inputs (law-input-generators! types laws opts)]
    {:properties
     (mapv (fn [law]
             (let [path-labels (when (:logic law)
                                 (law-path-labels (:spec plan)
                                                  (:target plan)
                                                  (:id law)))]
               (cond->
                {:law (:id law)
                 :logic (:logic law)
                 :property (law-property (:spec plan) law
                                         (get-in inputs [(:id law) :generator])
                                         path-labels)}
                 path-labels (assoc ::path-labels path-labels))))
           laws)
     :provenance
     {:source :writ/law
      :plan-version version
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

;; --- Writ behaviour execution plans ---------------------------------------

(defn- invalid-behaviour-plan! [reason data]
  (validation/usage-error!
   ::invalid-behaviour-plan
   "cannot compile Writ behaviour execution plan"
   (assoc data :reason reason)))

(defn- behaviour-plan-context! [plan]
  (when-not (and (map? plan)
                 (= 1 (:writ/behaviour-execution-plan plan)))
    (invalid-behaviour-plan! :unsupported-plan
                             {:version (:writ/behaviour-execution-plan plan)}))
  (when-not (= #{:writ/behaviour-execution-plan :spec :target :graph
                 :input :check!}
               (set (keys plan)))
    (invalid-behaviour-plan! :invalid-plan-fields {}))
  (when-not (and (symbol? (:spec plan)) (symbol? (:target plan)))
    (invalid-behaviour-plan! :invalid-identity
                             {:spec (:spec plan) :target (:target plan)}))
  (when-not (and (map? (:graph plan))
                 (= :behaviour (get-in plan [:graph :kind]))
                 (symbol? (get-in plan [:graph :id])))
    (invalid-behaviour-plan! :invalid-graph {}))
  (when-not (fn? (:check! plan))
    (invalid-behaviour-plan! :invalid-checker {}))
  plan)

(defn- collection-shape-generator [types shape stack]
  (let [[kind & arguments] shape
        parts #(mapv (fn [shape]
                       (writ-shape-generator types shape stack)) %)]
    (case kind
      Opt (some-> (writ-shape-generator types (first arguments) stack)
                  (update :generator g/optional)
                  (assoc-in [:domain :optional?] true))
      Tuple (let [generated (parts arguments)]
              (when (every? some? generated)
                {:generator (g/tuple* (mapv :generator generated))
                 :domain {:kind :tuple :items (mapv :domain generated)}}))
      Or (let [generated (parts arguments)]
           (when (and (seq generated) (every? some? generated))
             {:generator (g/one-of (mapv :generator generated))
              :domain {:kind :union :alternatives (mapv :domain generated)}}))
      Vec (when-let [item (writ-shape-generator types (first arguments) stack)]
            {:generator (g/vector {:max-size 20} (:generator item))
             :domain {:kind :vector :max-size 20 :item (:domain item)}})
      List (when-let [item (writ-shape-generator types (first arguments) stack)]
             {:generator (g/list {:max-size 20} (:generator item))
              :domain {:kind :list :max-size 20 :item (:domain item)}})
      Set (when-let [item (writ-shape-generator types (first arguments) stack)]
            {:generator (g/set {:max-size 20} (:generator item))
             :domain {:kind :set :max-size 20 :item (:domain item)}})
      Map (let [[key-shape value-shape] arguments
                key-part (writ-shape-generator types key-shape stack)
                value-part (writ-shape-generator types value-shape stack)]
            (when (and key-part value-part)
              {:generator (g/map {:max-size 20}
                                 (:generator key-part) (:generator value-part))
               :domain {:kind :map :max-size 20
                        :key (:domain key-part) :value (:domain value-part)}}))
      nil)))

(defn- fixed-map-shape-generator [types shape stack]
  (let [generated (into {}
                        (map (fn [[key value-shape]]
                               [key (writ-shape-generator
                                     types value-shape stack)]))
                        shape)]
    (when (every? some? (vals generated))
      {:generator (g/hmap (update-vals generated :generator))
       :domain {:kind :fixed-map
                :fields (update-vals generated :domain)}})))

(defn- writ-shape-generator [types shape stack]
  (or (default-law-generator shape)
      (when (or (keyword? shape) (number? shape) (string? shape)
                (boolean? shape) (char? shape) (nil? shape))
        {:generator (g/just shape) :domain {:kind :literal :value shape}})
      (when (map? shape)
        (fixed-map-shape-generator types shape stack))
      (when (seq? shape)
        (collection-shape-generator types shape stack))
      (let [[name arguments] (applied-type shape)]
        (when (writ-simple-symbol? name)
          (or (refinement-type-generator types name arguments stack)
              (data-type-generator types name arguments stack))))))

(defn- behaviour-options! [plan opts]
  (when-not (map? opts)
    (invalid-behaviour-plan! :invalid-options {:options opts}))
  (validation/reject-unknown-keys!
   ::invalid-behaviour-plan "Writ behaviour adapter"
   #{:input-generator :setup :execute :teardown} opts)
  (doseq [key [:setup :execute :teardown]
          :when (contains? opts key)]
    (when-not (fn? (get opts key))
      (invalid-behaviour-plan! :invalid-callback {:callback key})))
  (when-not (fn? (:execute opts))
    (invalid-behaviour-plan! :missing-execute {}))
  (let [supplied (:input-generator opts)
        derived (when-not supplied
                  (writ-shape-generator {} (:input plan) #{}))]
    (when (and supplied (not (g/generator? supplied)))
      (invalid-behaviour-plan! :invalid-input-generator {}))
    (when-not (or supplied derived)
      (invalid-behaviour-plan!
       :missing-input-generator
       {:input (:input plan) :remedy :supply-input-generator}))
    {:generator (or supplied (:generator derived))
     :source (if supplied :caller :derived)
     :domain (:domain derived)
     :setup (get opts :setup (constantly nil))
     :execute (:execute opts)
     :teardown (get opts :teardown (fn [_] nil))}))

(defn- behaviour-property-fn [plan {:keys [generator setup execute teardown]}]
  (fn [_]
    (let [input (h/draw! generator "input")
          fixture (setup)
          primary (atom nil)]
      (try
        (try
          (let [candidate (execute fixture input)
                verdict ((:check! plan) input candidate)]
            (when-not (= :pass (:result verdict))
              (throw (ex-info "Writ behaviour run did not conform"
                              {:type ::behaviour-mismatch
                               :hegel/origin "hegel.writ/behaviour-mismatch"
                               :writ/spec (:spec plan)
                               :writ/graph (get-in plan [:graph :id])
                               :writ/verdict verdict}))))
          (catch Throwable error
            (reset! primary error)
            (throw error)))
        (finally
          (try
            (teardown fixture)
            (catch Throwable cleanup-error
              (if-let [primary-error @primary]
                ;; Suppressed exceptions are diagnostic only. Some Jolt Java
                ;; interop revisions cannot resolve Throwable.addSuppressed on
                ;; ExceptionInfo; never let that hide the semantic failure.
                (try
                  (.addSuppressed ^Throwable primary-error
                                  ^Throwable cleanup-error)
                  (catch Throwable _ nil))
                (throw cleanup-error)))))))))

(defn behavior-property
  "Compile a Writ behaviour execution plan into one Hegel property.

  `:execute` receives `[fixture input]` and must return a complete Writ trace.
  Optional zero-argument `:setup` and one-argument `:teardown` run around every
  generated and shrink-replayed candidate. Hegel derives common Writ input
  shapes; `:input-generator` overrides that derivation for application-specific
  or correlated values. Writ's plan callback remains authoritative for graph,
  temporal, type, and step-law conformance."
  [plan opts]
  (let [plan (behaviour-plan-context! plan)
        compiled (behaviour-options! plan opts)]
    {:property (behaviour-property-fn plan compiled)
     :provenance
     {:source :writ/behaviour
      :plan-version (:writ/behaviour-execution-plan plan)
      :spec (:spec plan)
      :target (:target plan)
      :graph (get-in plan [:graph :id])
      :input-generator (cond-> {:source (:source compiled)}
                         (:domain compiled) (assoc :domain (:domain compiled)))
      :lifecycle {:setup? (contains? opts :setup)
                  :teardown? (contains? opts :teardown)}
      :not-checked #{:proof :generator-equivalence :implementation-purity}}}))
