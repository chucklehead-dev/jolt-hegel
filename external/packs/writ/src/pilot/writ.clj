(ns pilot.writ
  (:require [clojure.edn :as edn]
            [clojure.string :as str]
            [ensemble.life-spec]
            [pilot.writ.ensemble-behavior :as ensemble-behavior]
            [pilot.writ.ensemble-behavior-drift-spec]
            [pilot.writ.ensemble-behavior-spec]
            [pilot.writ.counter-spec]
            [pilot.writ.turnstile-spec]
            [writ.hegel :as writ-hegel]
            [writ.spec :as spec]
            [writ.trace :as writ-trace]))

(defn- call [sym & args]
  (apply (requiring-resolve sym) args))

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

(def ensemble-run-options
  {:test-cases 160
   :seed 8675309
   :database ""
   :verbosity :quiet
   :phases [:generate]
   :stateful-step-count 12})

(def ensemble-law-run-options
  {:test-cases 250
   :seed 20261218
   :database ""
   :verbosity :quiet
   ;; Both source laws deliberately discard most constructor pairs. Their
   ;; explicit semantic-path obligations below replace the generic heuristic.
   :suppress-health-checks [:filter-too-much]})

(def ensemble-behavior-run-options
  {:test-cases 30
   :seed 20261219
   :database ""
   :verbosity :quiet})

(def ensemble-laws
  ['waking-is-only-from-hibernation
   'only-a-hibernated-process-is-passivated])

(def ensemble-bindings
  (vec (for [life [[:Running] [:Hibernated] [:Passivated] [:Dead]]
             event [[:Hibernate] [:Passivate] [:Mail] [:Signal] [:Exit]]]
         [life event])))

(def ensemble-law-coverage
  (into {}
        (map (fn [law]
               [law {:min-hypothesis-true 1
                     :min-hypothesis-false 1
                     :min-conclusion-checks 1}]))
        ensemble-laws))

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

(defn- exploration-report [target]
  (writ-hegel/explore 'pilot.writ.counter-spec
                      {:kind :type-state
                       :target target :run-options run-options}))

(defn- hegel-result [target]
  (:result (exploration-report target)))

(defn- graph-result [result]
  (first (:graphs result)))

(defn- turnstile-result [target]
  (writ-hegel/explore 'pilot.writ.turnstile-spec
                      {:graph 'turnstile
                       :kind :value-state
                       :target target
                       :run-options value-run-options}))

(defn- ensemble-life-result [target]
  ;; Deliberately omit :stateful-coverage: this qualifies the Writ facade's
  ;; default non-vacuity obligation through the real Hegel backend.
  (writ-hegel/explore 'ensemble.life-spec
                      {:graph 'life
                       :kind :value-state
                       :target target
                       :run-options ensemble-run-options}))

(defn- ensemble-law-result [target laws]
  (writ-hegel/check-laws
   'ensemble.life-spec
   {:target target
    :laws laws
    :law-coverage (select-keys ensemble-law-coverage laws)
    :run-options ensemble-law-run-options}))

(defn- ensemble-behavior-result [target]
  (writ-hegel/check-behavior
   'pilot.writ.ensemble-behavior-spec
   {:target target
    :setup ensemble-behavior/fixture
    :execute (partial ensemble-behavior/trace! target)
    :teardown ensemble-behavior/teardown!
    :run-options ensemble-behavior-run-options}))

(defn- ensemble-exhaustive-evidence [target]
  (let [plan (spec/law-execution-plan
              'ensemble.life-spec {:target target :laws ensemble-laws})]
    {:types (:types plan)
     :paths
     (into {}
           (map (fn [{:keys [id evaluate!]}]
                  [id (frequencies
                       (map (comp :path evaluate!) ensemble-bindings))]))
           (:laws plan))}))

(defn- ensemble-law-coverage-evidence [report]
  (into {}
        (map (fn [{:keys [law law-coverage]}]
               [law (select-keys law-coverage
                                 [:law :logic :scope :confirmed? :counts
                                  :requirements :checks :passed?])]))
        (:runs report)))

(defn- final-law-failure [report]
  (let [result (get-in report [:runs 0 :result])]
    (or (first (:final result)) (first (:failures result)))))

(defn- run-pilot [good-report]
  (let [good-plan (counter-plan 'pilot.writ.counter)
        callback-called? (atom false)
        invalid-plan (-> good-plan
                         (assoc :future true)
                         (update-in [:rules 0 :apply!]
                                    (fn [apply!]
                                      (fn [state]
                                        (reset! callback-called? true)
                                        (apply! state)))))
        integration-error
        (error-of #(call 'hegel.writ/type-state-machine invalid-plan))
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
            (let [error (error-of
                         #(call 'hegel.writ/type-state-machine plan))]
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
        hegel-good (:result good-report)
        hegel-bad (hegel-result 'pilot.writ.counter-drift)
        hegel-wrong-edge (hegel-result 'pilot.writ.counter-wrong-edge)
        failure (first (:failures hegel-bad))
        wrong-edge-failure (first (:failures hegel-wrong-edge))
        turnstile-good (turnstile-result 'pilot.writ.turnstile)
        turnstile-bad (turnstile-result 'pilot.writ.turnstile-drift)
        turnstile-failure (first (get-in turnstile-bad [:result :failures]))
        ensemble-good (ensemble-life-result 'ensemble.life)
        ensemble-bad (ensemble-life-result 'pilot.writ.ensemble-life-drift)
        ensemble-failure (first (get-in ensemble-bad [:result :failures]))
        ensemble-law-good (ensemble-law-result 'ensemble.life ensemble-laws)
        ensemble-exhaustive (ensemble-exhaustive-evidence 'ensemble.life)
        ensemble-law-bad
        (ensemble-law-result 'pilot.writ.ensemble-life-drift
                             ['waking-is-only-from-hibernation])
        ensemble-law-failure (final-law-failure ensemble-law-bad)
        ensemble-law-data (ex-data (:exception ensemble-law-failure))
        ensemble-behavior-good
        (ensemble-behavior-result 'pilot.writ.ensemble-behavior)
        ensemble-behavior-bad
        (ensemble-behavior-result 'pilot.writ.ensemble-behavior-drift)
        ensemble-behavior-failure
        (or (first (get-in ensemble-behavior-bad [:result :final]))
            (first (get-in ensemble-behavior-bad [:result :failures])))
        ensemble-behavior-data
        (ex-data (:exception ensemble-behavior-failure))
        malli-backends (call 'pilot.writ.malli-backends/qualify)
        events (call 'hegel.stateful.journal/fixture failure)
        trace (call 'hegel.writ/failure->trace failure)]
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
    (require! :writ-owned-exploration-envelope
              (and (= 1 (:writ/hegel good-report))
                   (= :generated (:evidence good-report))
                   (= :type-state (:kind good-report))
                   (= 'counter (:graph good-report))
                   (= 'pilot.writ.counter (:target good-report))
                   (not (contains? good-report :plan))
                   (not (contains? good-report :run-options)))
              good-report)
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
    (require! :ensemble-life-target
              (and (:ok ensemble-good)
                   (= :value-state (:kind ensemble-good))
                   (= :writ/value-state
                      (get-in ensemble-good [:provenance :source]))
                   (= #{:all-state-event-pairs :final-reachability
                        :path-constraints}
                      (get-in ensemble-good [:provenance :not-checked]))
                   (= 5 (count (get-in ensemble-good
                                       [:result :stateful-coverage :rules]))))
              ensemble-good)
    (require! :ensemble-life-default-keep-drift
              (let [data (ex-data (:exception ensemble-failure))]
                (and (= :failed (get-in ensemble-bad [:result :status]))
                     (= "hegel.writ/value-state-mismatch"
                        (:origin ensemble-failure))
                     (= [:Dead] (:state data))
                     (= [:Mail] (:event data))
                     (= [:Dead] (:expected data))
                     (= [:Running] (:actual data))
                     (false? (:listed? data))))
              (:result ensemble-bad))
    (require! :ensemble-application-laws
              (and (:ok ensemble-law-good)
                   (= ensemble-laws (mapv :law (:runs ensemble-law-good)))
                   (every? #(and (get-in % [:law-coverage :passed?])
                                 (pos? (get-in % [:law-coverage :counts
                                                  :hypothesis-true]))
                                 (pos? (get-in % [:law-coverage :counts
                                                  :hypothesis-false]))
                                 (pos? (get-in % [:law-coverage :counts
                                                  :conclusion-checks])))
                           (:runs ensemble-law-good))
                   (every? #(= :derived
                               (get-in ensemble-law-good
                                       [:provenance :input-generators :laws %
                                        :source]))
                           ensemble-laws)
                   (boolean
                    (re-matches #"[0-9a-f]{64}"
                                (or (System/getenv
                                     "PILOT_ENSEMBLE_SPEC_SHA256")
                                    ""))))
              ensemble-law-good)
    (require! :ensemble-automatic-data-descriptors
              (and (= #{:Running :Hibernated :Passivated :Dead}
                      (set (map :tag
                                (get-in ensemble-exhaustive
                                        [:types 'Life :constructors]))))
                   (= #{:Hibernate :Passivate :Mail :Signal :Exit}
                      (set (map :tag
                                (get-in ensemble-exhaustive
                                        [:types 'Event :constructors]))))
                   (= {:hypothesis-true 7 :hypothesis-false 13}
                      (get-in ensemble-exhaustive
                              [:paths 'waking-is-only-from-hibernation]))
                   (= {:hypothesis-true 4 :hypothesis-false 16}
                      (get-in ensemble-exhaustive
                              [:paths 'only-a-hibernated-process-is-passivated])))
              ensemble-exhaustive)
    (require! :ensemble-original-law-control
              (and (not (:ok ensemble-law-bad))
                   (= 'waking-is-only-from-hibernation
                      (:writ/law ensemble-law-data))
                   (= {'l [:Dead] 'e [:Mail]}
                      (:input ensemble-law-data))
                   (= "hegel.writ/law-failed/ensemble.life-spec/waking-is-only-from-hibernation"
                      (:hegel/origin ensemble-law-data)))
              ensemble-law-bad)
    (require! :ensemble-real-behavior
              (and (:ok ensemble-behavior-good)
                   (= :behaviour (:kind ensemble-behavior-good))
                   (= :writ/behaviour
                      (get-in ensemble-behavior-good [:provenance :source]))
                   (= :derived
                      (get-in ensemble-behavior-good
                              [:provenance :input-generator :source]))
                   (get-in ensemble-behavior-good [:result :passed?]))
              ensemble-behavior-good)
    (require! :ensemble-real-behavior-control
              (and (not (:ok ensemble-behavior-bad))
                   (= :failed (get-in ensemble-behavior-bad [:result :status]))
                   (= "hegel.writ/behaviour-mismatch"
                      (:hegel/origin ensemble-behavior-data))
                   (= :failed
                      (get-in ensemble-behavior-data
                              [:writ/verdict :report :status])))
              ensemble-behavior-bad)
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
     :ensemble-life
     {:target {:status (get-in ensemble-good [:result :status])
               :coverage (get-in ensemble-good [:result :stateful-coverage])}
      :control {:status (get-in ensemble-bad [:result :status])
                :state (:state (ex-data (:exception ensemble-failure)))
                :event (:event (ex-data (:exception ensemble-failure)))}
      :laws {:target (mapv #(select-keys % [:law :status])
                           (:runs ensemble-law-good))
             :coverage (ensemble-law-coverage-evidence ensemble-law-good)
             :exhaustive ensemble-exhaustive
             :control {:status (:status ensemble-law-bad)
                       :law (:writ/law ensemble-law-data)
                       :input (:input ensemble-law-data)
                       :origin (:hegel/origin ensemble-law-data)}
             :source-sha256 (System/getenv "PILOT_ENSEMBLE_SPEC_SHA256")}
      :behavior
      {:target {:status (get-in ensemble-behavior-good [:result :status])
                :provenance (:provenance ensemble-behavior-good)}
       :control {:status (get-in ensemble-behavior-bad [:result :status])
                 :origin (:hegel/origin ensemble-behavior-data)
                 :writ-status (get-in ensemble-behavior-data
                                      [:writ/verdict :report :status])}}
      :migration :retired-machine-to-value-graph}
     :malli-backends malli-backends
     :trace trace}))

(defn -main [mode output]
  (try
    (when-not (contains? #{"run" "replay"} mode)
      (throw (ex-info "expected run or replay" {:mode mode})))
    (require! :facade-is-lazy-before-first-call
              (and (nil? (find-ns 'hegel.core))
                   (nil? (find-ns 'hegel.writ)))
              {:hegel-core (find-ns 'hegel.core)
               :hegel-writ (find-ns 'hegel.writ)})
    (let [good-report (exploration-report 'pilot.writ.counter)
          _ (require! :facade-loads-backend-on-first-call
                      (and (find-ns 'hegel.core) (find-ns 'hegel.writ))
                      {:hegel-core (find-ns 'hegel.core)
                       :hegel-writ (find-ns 'hegel.writ)})
          _ (call 'pilot.runner/check-pins! :writ)
          path (str output "/counter-report.edn")]
      (if (= "run" mode)
        (let [report (run-pilot good-report)]
          (spit path (str (pr-str report) "\n"))
          (println "PASS Writ and Hegel agree on the counter drift; evidence:" path))
        (let [report (edn/read-string (slurp path))
              trace (:trace report)
              rerun (hegel-result 'pilot.writ.counter-drift)
              rerun-failure (first (:failures rerun))
              ensemble-law-good (ensemble-law-result 'ensemble.life
                                                      ensemble-laws)
              ensemble-law-bad
              (ensemble-law-result 'pilot.writ.ensemble-life-drift
                                   ['waking-is-only-from-hibernation])
              ensemble-law-data
              (ex-data (:exception (final-law-failure ensemble-law-bad)))
              ensemble-behavior-good
              (ensemble-behavior-result 'pilot.writ.ensemble-behavior)
              ensemble-behavior-bad
              (ensemble-behavior-result 'pilot.writ.ensemble-behavior-drift)
              ensemble-behavior-data
              (ex-data (:exception
                        (or (first (get-in ensemble-behavior-bad
                                           [:result :final]))
                            (first (get-in ensemble-behavior-bad
                                           [:result :failures])))))
              malli-backends (call 'pilot.writ.malli-backends/qualify)
              fresh-ensemble-laws
              {:target (mapv #(select-keys % [:law :status])
                             (:runs ensemble-law-good))
               :coverage (ensemble-law-coverage-evidence ensemble-law-good)
               :exhaustive (ensemble-exhaustive-evidence 'ensemble.life)
               :control {:status (:status ensemble-law-bad)
                         :law (:writ/law ensemble-law-data)
                         :input (:input ensemble-law-data)
                         :origin (:hegel/origin ensemble-law-data)}
               :source-sha256 (System/getenv "PILOT_ENSEMBLE_SPEC_SHA256")}]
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
                         (= 23 (count (call 'hegel.stateful.journal/fixture
                                            rerun-failure)))
                         (:reproduced? rerun-failure)
                         (not (:caveat rerun-failure)))
                    (select-keys rerun [:status :failures :stateful-coverage]))
          (require! :fresh-ensemble-law-requalification
                    (and (:ok ensemble-law-good)
                         (= (get-in report [:ensemble-life :laws])
                            fresh-ensemble-laws))
                    {:saved (get-in report [:ensemble-life :laws])
                     :fresh fresh-ensemble-laws})
          (require! :fresh-ensemble-behavior-requalification
                    (and (:ok ensemble-behavior-good)
                         (not (:ok ensemble-behavior-bad))
                         (= "hegel.writ/behaviour-mismatch"
                            (:hegel/origin ensemble-behavior-data))
                         (= (get-in report [:ensemble-life :behavior :control])
                            {:status (get-in ensemble-behavior-bad
                                             [:result :status])
                             :origin (:hegel/origin ensemble-behavior-data)
                             :writ-status
                             (get-in ensemble-behavior-data
                                     [:writ/verdict :report :status])}))
                    {:saved (get-in report [:ensemble-life :behavior])
                     :target ensemble-behavior-good
                     :control ensemble-behavior-bad})
          (require! :fresh-malli-backend-requalification
                    (= (:malli-backends report) malli-backends)
                    {:saved (:malli-backends report)
                     :fresh malli-backends})
          (println "PASS saved path validates and the pinned defect reproduces:" path))))
    (finally
      (shutdown-agents))))
