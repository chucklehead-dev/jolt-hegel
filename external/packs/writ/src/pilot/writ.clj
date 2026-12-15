(ns pilot.writ
  (:require [clojure.edn :as edn]
            [clojure.string :as str]
            [hegel.core :as h]
            [hegel.stateful.journal :as journal]
            [hegel.writ :as hegel-writ]
            [pilot.writ.counter :as counter]
            [pilot.writ.counter-drift :as drift]
            [pilot.writ.counter-wrong-edge :as wrong-edge]
            [pilot.writ.counter-spec]
            [pilot.writ.explorer :as explorer]
            [pilot.writ.turnstile :as turnstile]
            [pilot.writ.turnstile-drift :as turnstile-drift]
            [pilot.writ.turnstile-spec]
            [pilot.runner :as runner]
            [writ.spec :as spec]
            [writ.trace :as writ-trace]))

(def run-options
  {:test-cases 1
   :seed 42
   :database ""
   :verbosity :quiet
   :phases [:generate]
   :stateful-coverage
   {:rules {"step" {:min-applied 23 :min-applied-cases 1}}}})

(def value-run-options
  {:test-cases 80
   :seed 424242
   :database ""
   :verbosity :quiet
   :phases [:generate]
   :stateful-step-count 6})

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
  ;; Writ owns topology and feature classification. Type-state execution is
  ;; still a pack-local semantic adapter until Writ exposes a runtime operation
  ;; for target-aware landing classification.
  (let [descriptor (spec/graph-descriptors 'pilot.writ.counter-spec)
        graph-data (first (:graphs descriptor))
        rules (:rules graph-data)
        grouped (group-by #(get-in % [:operation :name]) rules)]
    (require! :writ-plan-shape
              (and (= 1 (:writ/graph-descriptors descriptor))
                   (= 'counter (:id graph-data))
                   (= 'pilot.writ.counter (:target descriptor))
                   (= :type-state (:kind graph-data))
                   (= #{:declarative} (:capabilities graph-data))
                   (= :adapter-required (:execution graph-data))
                   (empty? (:features graph-data))
                   (empty? (:invariants graph-data))
                   (empty? (:final graph-data))
                   (= [:low [:Low 0]] (:start graph-data))
                   (= 30 (get-in graph-data [:testing :depth]))
                   (= #{'step} (set (keys grouped)))
                   (every? #(and (= :target (get-in % [:operation :kind]))
                                 (= 'pilot.writ.counter (get-in % [:operation :target]))
                                 (empty? (get-in % [:operation :arguments])))
                           rules))
              {:descriptor descriptor})
    {:writ/explorer-plan 1
     :kind :state-graph
     :graph (:id graph-data)
     :initial {:state (first (:start graph-data))
               :value (second (:start graph-data))}
     :max-steps (get-in graph-data [:testing :depth])
     :states (set (map :id (:states graph-data)))
     ;; Edges for one operation are one Hegel rule. Splitting Low and High
     ;; would let swarm selection remove a mandatory half of this path.
     :rules
     (mapv
      (fn [[operation operation-edges]]
        (let [allowed-targets
              (reduce (fn [allowed {:keys [from targets]}]
                        (update allowed from (fnil into #{}) targets))
                      {} operation-edges)
              apply-step
              (fn [{:keys [state value]}]
                (let [actual (step value)
                      landing (state-id actual)]
                  (if (contains? (get allowed-targets state #{}) landing)
                    {:state landing :value actual}
                    (throw (ex-info "counter violated its declared Writ edge"
                                    {:hegel/origin "writ/counter-invalid-landing"
                                     :from state
                                     :allowed (get allowed-targets state #{})
                                     :actual actual})))))]
          {:id (str operation)
           :from (set (map :from operation-edges))
           :apply! apply-step}))
      (sort-by (comp str key) grouped))}))

(defn- hegel-result [step]
  (explorer/run! run-options (counter-plan step)))

(defn- graph-result [result]
  (first (:graphs result)))

(defn- turnstile-result [operation]
  (let [descriptor (spec/graph-descriptors 'pilot.writ.turnstile-spec)
        {:keys [machine provenance]}
        (hegel-writ/value-state-machine
         descriptor
         {:resolve-operation
          (fn [declared]
            (require! :turnstile-operation
                      (= {:name 'step :target 'pilot.writ.turnstile} declared)
                      declared)
            operation)})]
    {:descriptor descriptor
     :provenance provenance
     :result (h/run-test! value-run-options
                          (fn [_] (journal/run! {} machine)))}))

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
        turnstile-writ-good (spec/check 'pilot.writ.turnstile-spec writ-opts)
        turnstile-writ-bad
        (spec/check 'pilot.writ.turnstile-spec
                    (assoc writ-opts :target 'pilot.writ.turnstile-drift))
        hegel-good (hegel-result counter/step)
        hegel-bad (hegel-result drift/step)
        hegel-wrong-edge (hegel-result wrong-edge/step)
        failure (first (:failures hegel-bad))
        wrong-edge-failure (first (:failures hegel-wrong-edge))
        turnstile-good (turnstile-result turnstile/step)
        turnstile-bad (turnstile-result turnstile-drift/step)
        turnstile-failure (first (get-in turnstile-bad [:result :failures]))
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
    (require! :writ-turnstile-good
              (:ok turnstile-writ-good)
              turnstile-writ-good)
    (require! :writ-turnstile-drift
              (and (not (:ok turnstile-writ-bad))
                   (str/includes? (:message turnstile-writ-bad) "[:Unlocked]"))
              (select-keys turnstile-writ-bad [:ok :message :machines]))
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
    (require! :hegel-valid-state-wrong-edge
              (and (= :failed (:status hegel-wrong-edge))
                   (= "writ/counter-invalid-landing" (:origin wrong-edge-failure))
                   (= [:Low 0] (:actual (ex-data (:exception wrong-edge-failure))))
                   (= :high (:from (ex-data (:exception wrong-edge-failure))))
                   (= #{:high} (:allowed (ex-data (:exception wrong-edge-failure)))))
              (select-keys hegel-wrong-edge [:status :failures :stateful-coverage]))
    (require! :hegel-turnstile-good
              (get-in turnstile-good [:result :passed?])
              (:result turnstile-good))
    (require! :hegel-turnstile-default-keep-drift
              (let [data (ex-data (:exception turnstile-failure))]
                (and (= :failed (get-in turnstile-bad [:result :status]))
                     (= "hegel.writ/value-state-mismatch" (:origin turnstile-failure))
                     (= [:Broken] (:state data))
                     (= [:Coin] (:event data))
                     (= [:Broken] (:expected data))
                     (= [:Unlocked] (:actual data))
                     (false? (:listed? data))))
              (:result turnstile-bad))
    (require! :minimal-command-path (= 23 (count events)) events)
    (require! :writ-trace (= trace (writ-trace/valid! trace)) trace)
    {:writ {:good (select-keys writ-good [:ok])
            :bad (select-keys writ-bad [:ok])}
     :exploration {:evidence :generated
                   :good (select-keys hegel-good [:status :stateful-coverage])
                   :bad {:status (:status hegel-bad)
                         :origin (:origin failure)
                         :invalid-state (:actual (ex-data (:exception failure)))
                         :commands (count events)}
                   :valid-state-wrong-edge
                   {:status (:status hegel-wrong-edge)
                    :origin (:origin wrong-edge-failure)
                    :landing (:actual (ex-data (:exception wrong-edge-failure)))}}
     :value-state
     {:good (select-keys (:result turnstile-good) [:status])
      :bad {:status (get-in turnstile-bad [:result :status])
            :origin (:origin turnstile-failure)
            :state (:state (ex-data (:exception turnstile-failure)))
            :event (:event (ex-data (:exception turnstile-failure)))
            :expected (:expected (ex-data (:exception turnstile-failure)))
            :actual (:actual (ex-data (:exception turnstile-failure)))}
      :provenance (:provenance turnstile-good)}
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
        (require! :saved-wrong-edge
                  (= [:Low 0] (get-in report [:exploration :valid-state-wrong-edge :landing]))
                  report)
        (require! :saved-value-state-control
                  (= {:state [:Broken] :event [:Coin]
                      :expected [:Broken] :actual [:Unlocked]}
                     (select-keys (get-in report [:value-state :bad])
                                  [:state :event :expected :actual]))
                  report)
        (println "PASS saved Hegel path remains a valid Writ trace:" path)))))
