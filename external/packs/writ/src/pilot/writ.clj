(ns pilot.writ
  (:require [clojure.edn :as edn]
            [clojure.string :as str]
            [hegel.core :as h]
            [hegel.stateful.journal :as journal]
            [hegel.writ :as hegel-writ]
            [pilot.writ.counter-spec]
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

(defn- counter-plan [target]
  (let [plan (spec/state-graph-explorer-plan
              'pilot.writ.counter-spec {:target target})
        descriptor (:descriptor plan)
        graph-data (first (:graphs descriptor))]
    (require! :writ-plan-shape
              (and (= 1 (:writ/state-graph-explorer-plan plan))
                   (= 1 (:writ/graph-descriptors descriptor))
                   (= 'counter (:id graph-data))
                   (= target (:target descriptor))
                   (= :type-state (:kind graph-data))
                   (= {:state :low :value [:Low 0]} (:initial plan))
                   (= 30 (:max-steps plan))
                   (= #{:low :high} (:states plan))
                   (= ["step"] (mapv :id (:rules plan)))
                   (= #{:low :high} (:from (first (:rules plan)))))
              {:descriptor descriptor})
    plan))

(defn- hegel-result [target]
  (let [{:keys [machine] recommended :run-options}
        (hegel-writ/type-state-machine (counter-plan target))]
    (h/run-test! (merge run-options recommended)
                 (fn [_] (journal/run! {} machine)))))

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
  (let [good-plan (counter-plan 'pilot.writ.counter)
        callback-called? (atom false)
        invalid-plan (-> good-plan
                         (assoc :future true)
                         (update-in [:rules 0 :apply!]
                                    (fn [apply!]
                                      (fn [state]
                                        (reset! callback-called? true)
                                        (apply! state)))))
        integration-error (error-of #(hegel-writ/type-state-machine invalid-plan))
        _ (require! :unknown-plan-field-is-setup-error
                    (and (:hegel/usage-error? (ex-data integration-error))
                         (= :invalid-plan-fields (:reason (ex-data integration-error)))
                         (not @callback-called?))
                    {:error integration-error :called? @callback-called?})
        malformed-plans
        [[:invalid-states (assoc good-plan :states [:low :high])]
         [:invalid-max-steps (assoc good-plan :max-steps 9223372036854775808N)]
         [:invalid-rule-callback (assoc-in good-plan [:rules 0 :apply!] :callable-keyword)]
         [:rule-state-mismatch (assoc-in good-plan [:rules 0 :from] #{:high})]]
        _ (doseq [[reason plan] malformed-plans]
            (let [error (error-of #(hegel-writ/type-state-machine plan))]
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
        hegel-good (hegel-result 'pilot.writ.counter)
        hegel-bad (hegel-result 'pilot.writ.counter-drift)
        hegel-wrong-edge (hegel-result 'pilot.writ.counter-wrong-edge)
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
                   (= "hegel.writ/type-state-mismatch" (:origin failure))
                   (= :unclassified-value (:reason (ex-data (:exception failure))))
                   (= [:High 96] (:actual (ex-data (:exception failure))))
                   (:reproduced? failure)
                   (not (:caveat failure)))
              (select-keys hegel-bad [:status :failures :stateful-coverage]))
    (require! :hegel-valid-state-wrong-edge
              (and (= :failed (:status hegel-wrong-edge))
                   (= "hegel.writ/type-state-mismatch" (:origin wrong-edge-failure))
                   (= :disallowed-state (:reason (ex-data (:exception wrong-edge-failure))))
                   (= [:Low 0] (:actual (ex-data (:exception wrong-edge-failure))))
                   (= :high (:from (ex-data (:exception wrong-edge-failure))))
                   (= [:high] (:allowed (ex-data (:exception wrong-edge-failure))))
                   (= [:low] (:matching-states (ex-data (:exception wrong-edge-failure)))))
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
            trace (:trace report)
            rerun (hegel-result 'pilot.writ.counter-drift)
            rerun-failure (first (:failures rerun))]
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
        (require! :fresh-counter-reproduction
                  (and (= :failed (:status rerun))
                       (= "hegel.writ/type-state-mismatch" (:origin rerun-failure))
                       (= [:High 96] (:actual (ex-data (:exception rerun-failure))))
                       (= 23 (count (journal/fixture rerun-failure)))
                       (:reproduced? rerun-failure)
                       (not (:caveat rerun-failure)))
                  (select-keys rerun [:status :failures :stateful-coverage]))
        (println "PASS saved path validates and the pinned defect reproduces:" path)))))
