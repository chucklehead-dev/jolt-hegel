(ns pilot.writ.explorer
  "Pack-local execution experiment over Writ's versioned graph descriptor.

  Writ now owns the declared topology. This namespace remains local because
  type-state execution still needs a Writ-owned runtime classification seam;
  it must not become a second public graph DSL in jolt-hegel."
  (:refer-clojure :exclude [run!])
  (:require [clojure.string :as str]
            [hegel.core :as h]
            [hegel.stateful :as hs]
            [hegel.stateful.journal :as journal]))

(def ^:private max-int64 9223372036854775807)

(defn- invalid! [reason data]
  (throw (ex-info "invalid Writ explorer plan"
                  (assoc data :type ::invalid-plan
                         :hegel/usage-error? true
                         :reason reason))))

(defn validate-plan!
  [{:writ/keys [explorer-plan] :keys [kind graph initial max-steps states rules] :as plan}]
  (when-not (= #{:writ/explorer-plan :kind :graph :initial :max-steps :states :rules}
               (set (keys plan)))
    (invalid! :invalid-plan-fields {}))
  (when-not (= 1 explorer-plan) (invalid! :unsupported-version {}))
  (when-not (= :state-graph kind) (invalid! :unsupported-kind {:kind kind}))
  (when-not (symbol? graph) (invalid! :invalid-graph {:graph graph}))
  (when-not (and (integer? max-steps) (<= 1 max-steps max-int64))
    (invalid! :invalid-max-steps {:max-steps max-steps}))
  ;; State IDs enter the bounded journal, whose portable domain deliberately
  ;; excludes symbols. A future adapter may normalize richer Writ IDs first.
  (let [state-id? #(or (keyword? %)
                       (and (string? %) (not (str/blank? %))
                            (not (str/includes? % "\u0000"))))]
    (when-not (and (set? states) (seq states) (every? state-id? states))
      (invalid! :invalid-states {:states states})))
  (when-not (and (map? initial) (= #{:state :value} (set (keys initial)))
                 (contains? states (:state initial)))
    (invalid! :invalid-initial {:initial initial}))
  (when-not (and (vector? rules) (seq rules))
    (invalid! :invalid-rules {}))
  (doseq [{:keys [id from apply!] :as rule} rules]
    (when-not (= #{:id :from :apply!} (set (keys rule)))
      (invalid! :invalid-rule-fields {:id id}))
    (when-not (and (string? id) (not (str/blank? id))
                   (not (str/includes? id "\u0000")))
      (invalid! :invalid-rule-id {:id id}))
    (when-not (and (set? from) (seq from) (every? states from))
      (invalid! :invalid-rule-states {:id id :from from}))
    (when-not (fn? apply!) (invalid! :invalid-rule-callback {:id id})))
  (when-not (= (count rules) (count (set (map :id rules))))
    (invalid! :duplicate-rule-ids {}))
  (when-not (some #(contains? (:from %) (:state initial)) rules)
    (invalid! :initial-state-has-no-rule {:state (:state initial)}))
  plan)

(defn- control-flow? [error]
  (let [data (ex-data error)]
    (or (:hegel/usage-error? data)
        (:hegel/inconclusive? data)
        (= :hegel.core/assumption-rejected (:type data)))))

(defn- apply-rule [states {:keys [id apply!]} current]
  (let [attempt (try {:next (apply! current)}
                     (catch Throwable error
                       (if (control-flow? error) (throw error) {:error error})))]
    (if-let [error (:error attempt)]
      (do
        ;; Capture only explicitly structured evidence supplied by the adapter,
        ;; never the exception message or arbitrary exception data.
        (journal/entry! (cond-> {:input current :outcome :failed
                                 :model-before current}
                          (contains? (ex-data error) :actual)
                          (assoc :model-after (:actual (ex-data error)))))
        (throw error))
      (let [next (:next attempt)]
        (when-not (and (map? next) (= #{:state :value} (set (keys next)))
                       (contains? states (:state next)))
          (invalid! :invalid-landing {:id id :landing next}))
        ;; A journal error is authoritative and cannot trigger a second write.
        (journal/entry! {:input current :outcome :applied
                         :model-before current :model-after next})
        next))))

(defn run!
  "Execute one validated ephemeral plan through Hegel. The caller remains
  responsible for producing the plan from the pinned Writ representation."
  [opts plan]
  (let [{:keys [initial max-steps states rules]} (validate-plan! plan)
        requirements (into {} (map (fn [{:keys [id]}]
                                     [id {:min-applied 1 :min-applied-cases 1}])) rules)
        machine
        {:initial-state initial
         :rules (mapv (fn [{:keys [id from] :as rule}]
                        (hs/rule id {:precondition #(contains? from (:state %))}
                                 #(apply-rule states rule %)))
                      rules)}]
    (h/run-test! (cond-> (assoc opts :stateful-step-count max-steps)
                   (not (contains? opts :stateful-coverage))
                   (assoc :stateful-coverage {:rules requirements}))
                 (fn [_] (journal/run! {} machine)))))
