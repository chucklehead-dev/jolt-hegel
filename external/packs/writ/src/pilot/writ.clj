(ns pilot.writ
  (:require [clojure.edn :as edn]
            [clojure.string :as str]
            [hegel.stateful.journal :as journal]
            [hegel.writ :as hegel-writ]
            [pilot.writ.counter :as counter]
            [pilot.writ.counter-drift :as drift]
            [pilot.writ.counter-spec]
            [pilot.writ.explorer :as explorer]
            [pilot.runner :as runner]
            [writ.spec :as spec]
            [writ.spec.graph :as writ-graph]
            [writ.trace :as writ-trace]))

(def run-options
  {:test-cases 1
   :seed 42
   :database ""
   :verbosity :quiet
   :phases [:generate]
   :stateful-coverage
   {:rules {"step" {:min-applied 23 :min-applied-cases 1}}}})

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Writ pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- error-of [f]
  (try (f) nil (catch Throwable error error)))

(defn- state-id [[band n]]
  (case band
    :Low (when (and (integer? n) (<= 0 n 4)) :low)
    :High (when (and (integer? n) (<= 10 n) (zero? (rem n 5))) :high)
    nil))

(defn- counter-plan [step]
  ;; This exact-SHA experiment is the only place that reads Writ's registry.
  ;; A supported adapter requires the versioned public descriptor proposed in
  ;; docs/WRIT_INTEGRATION.md.
  (let [[graph graph-data :as raw]
        (first (:graphs (get @spec/registry 'pilot.writ.counter-spec)))
        edges (vec (writ-graph/graph-edges raw))
        grouped (group-by :f edges)]
    (require! :writ-plan-shape
              (and (= 'counter graph)
                   (= [:low [:Low 0]] (:start graph-data))
                   (= 30 (:depth graph-data))
                   (= #{'step} (set (keys grouped)))
                   (every? (comp empty? :args) edges))
              {:graph raw :edges edges})
    {:writ/explorer-plan 1
     :kind :state-graph
     :graph graph
     :initial {:state (first (:start graph-data))
               :value (second (:start graph-data))}
     :max-steps (:depth graph-data)
     :states (set (keys (:states graph-data)))
     ;; Edges for one operation are one Hegel rule. Splitting Low and High
     ;; would let swarm selection remove a mandatory half of this path.
     :rules
     (mapv
      (fn [[operation operation-edges]]
        (let [apply-step
              (fn [{:keys [value]}]
                (let [actual (step value)]
                  (if-let [landing (state-id actual)]
                    {:state landing :value actual}
                    (throw (ex-info "counter left its declared Writ state"
                                    {:hegel/origin "writ/counter-invalid-landing"
                                     :actual actual})))))]
          {:id (str operation)
           :from (set (map :from operation-edges))
           :apply! apply-step}))
      (sort-by (comp str key) grouped))}))

(defn- hegel-result [step]
  (explorer/run! run-options (counter-plan step)))

(defn- graph-result [result]
  (first (:graphs result)))

(defn- run-pilot []
  (let [good-plan (counter-plan counter/step)
        callback-called? (atom false)
        invalid-plan (update-in good-plan [:rules 0]
                                assoc :argument-generators [(fn [] (reset! callback-called? true))])
        integration-error (error-of #(explorer/run! run-options invalid-plan))
        _ (require! :unknown-plan-field-is-setup-error
                    (and (:hegel/usage-error? (ex-data integration-error))
                         (= :invalid-rule-fields (:reason (ex-data integration-error)))
                         (not @callback-called?))
                    {:error integration-error :called? @callback-called?})
        malformed-plans
        [[:invalid-states (assoc good-plan :states [:low :high])]
         [:invalid-max-steps (assoc good-plan :max-steps 9223372036854775808N)]
         [:invalid-rule-id (assoc-in good-plan [:rules 0 :id] " ")]
         [:invalid-rule-callback (assoc-in good-plan [:rules 0 :apply!] :callable-keyword)]
         [:initial-state-has-no-rule (assoc-in good-plan [:rules 0 :from] #{:high})]]
        _ (doseq [[reason plan] malformed-plans]
            (let [error (error-of #(explorer/validate-plan! plan))]
              (require! :malformed-plan-classification
                        (and (:hegel/usage-error? (ex-data error))
                             (= reason (:reason (ex-data error))))
                        {:expected reason :error error})))
        writ-opts {:seed 42 :more-trials false :adequacy false :prove false}
        writ-good (spec/check 'pilot.writ.counter-spec writ-opts)
        writ-bad (spec/check 'pilot.writ.counter-spec
                             (assoc writ-opts :target 'pilot.writ.counter-drift))
        hegel-good (hegel-result counter/step)
        hegel-bad (hegel-result drift/step)
        failure (first (:failures hegel-bad))
        events (journal/fixture failure)
        trace (hegel-writ/failure->trace failure)]
    (require! :writ-good (:ok writ-good) (graph-result writ-good))
    (require! :writ-good-runs
              (= 50 (:runs (graph-result writ-good)))
              (graph-result writ-good))
    (require! :writ-planted-drift
              (and (not (:ok writ-bad))
                   (= :failed (:status (graph-result writ-bad)))
                   (str/includes? (:message writ-bad) "[:High 96]"))
              (select-keys writ-bad [:ok :message :graphs]))
    (require! :hegel-good (:passed? hegel-good)
              (select-keys hegel-good [:status :failures :stateful-coverage]))
    (require! :grouped-operation-coverage
              (= #{"step"}
                 (set (keys (get-in hegel-good [:stateful-coverage :rules]))))
              (:stateful-coverage hegel-good))
    (require! :hegel-planted-drift
              (and (= :failed (:status hegel-bad))
                   (= "writ/counter-invalid-landing" (:origin failure))
                   (= [:High 96] (:actual (ex-data (:exception failure))))
                   (:reproduced? failure)
                   (not (:caveat failure)))
              (select-keys hegel-bad [:status :failures :stateful-coverage]))
    (require! :minimal-command-path (= 23 (count events)) events)
    (require! :writ-trace (= trace (writ-trace/valid! trace)) trace)
    {:writ {:good (select-keys writ-good [:ok])
            :bad (select-keys writ-bad [:ok])}
     :exploration {:evidence :generated
                   :good (select-keys hegel-good [:status :stateful-coverage])
                   :bad {:status (:status hegel-bad)
                         :origin (:origin failure)
                         :invalid-state (:actual (ex-data (:exception failure)))
                         :commands (count events)}}
     :trace trace}))

(defn -main [mode output]
  (runner/check-pins! :writ)
  (when-not (contains? #{"run" "replay"} mode)
    (throw (ex-info "expected run or replay" {:mode mode})))
  (let [path (str output "/counter-report.edn")]
    (if (= "run" mode)
      (let [report (run-pilot)]
        (spit path (str (pr-str report) "\n"))
        (println "PASS Writ and Hegel agree on the counter drift; evidence:" path))
      (let [report (edn/read-string (slurp path))
            trace (:trace report)]
        (require! :saved-trace (= trace (writ-trace/valid! trace)) trace)
        (require! :saved-invalid-state
                  (= [:High 96] (get-in report [:exploration :bad :invalid-state]))
                  report)
        (println "PASS saved Hegel path remains a valid Writ trace:" path)))))
