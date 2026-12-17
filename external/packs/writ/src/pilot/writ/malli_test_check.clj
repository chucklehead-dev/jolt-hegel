(ns pilot.writ.malli-test-check
  "The JVM/test.check half of the one-schema Writ qualification."
  (:require [ensemble.match-spec]
            [pilot.writ.malli-domain :as domain]
            [pilot.writ.malli-user-spec]
            [writ.generated :as generated]))

(def law 'a-user-roundtrips)
(def guarded-law 'an-active-user-roundtrips)
(def matcher-law 'a-repeated-name-rejects-different-elements)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)
(def matcher-target 'ensemble.match)
(def matcher-drift-target 'pilot.writ.ensemble-match-drift)
(def guarded-requirements
  {guarded-law {:min-hypothesis-true 10
                :min-hypothesis-false 5
                :min-conclusion-checks 10
                :max-discard-ratio 0.9}})

(def matcher-requirements
  {matcher-law {:min-hypothesis-true 10
                :min-hypothesis-false 1
                :min-conclusion-checks 10}})

(defn- run-law [target selected-law schema requirements]
  (let [report (generated/check-laws
                spec-ns
                (cond-> {:backend :test-check
                         :target target
                         :laws [selected-law]
                         :domains {selected-law {'user {:malli schema}}}
                         :run-options {:test-cases 60 :seed 20261224}
                         :backend-options {:max-size 40}}
                  requirements (assoc :law-coverage requirements)))
        run (get-in report [:runs 0])]
    (cond-> {:backend :test-check
             :status (:status report)
             :law selected-law
             :tests (:cases run)
             :domain-kind
             (get-in report [:provenance :domains selected-law 0 :kind])}
      (:law-coverage run)
      (assoc :law-coverage (:law-coverage run))
      (:failure run)
      (assoc :input (get-in run [:failure :input])
             :schema-valid? (get-in run [:failure :schema :valid?])
             :writ-result (get-in run [:failure :writ-verdict :result])))))

(defn- run-matcher [target]
  (let [report (generated/check-laws
                'ensemble.match-spec
                {:backend :test-check
                 :target-mode :runtime
                 :target target
                 :laws [matcher-law]
                 :domains {matcher-law
                           {'a {:malli domain/match-value-schema}
                            'b {:malli domain/match-value-schema}}}
                 :law-coverage matcher-requirements
                 :run-options {:test-cases 60 :seed 20261226}
                 :backend-options {:max-size 40}})
        run (get-in report [:runs 0])]
    (cond-> {:backend :test-check
             :status (:status report)
             :law matcher-law
             :target-mode (get-in report [:provenance :target-mode])
             :target-source-checked?
             (get-in report [:provenance :target-source-checked?])
             :domain-kind
             (get-in report [:provenance :domains matcher-law 0 :kind])
             :law-coverage (:law-coverage run)}
      (:failure run)
      (assoc :input (get-in run [:failure :input])
             :schema-valid? (get-in run [:failure :schema :valid?])
             :writ-result (get-in run [:failure :writ-verdict :result])))))

(defn -main [& _]
  (let [good (run-law good-target law domain/user-schema nil)
        control (run-law drift-target law domain/user-schema nil)
        guarded-good (run-law good-target guarded-law domain/user-schema
                              guarded-requirements)
        guarded-control (run-law drift-target guarded-law domain/user-schema
                                 guarded-requirements)
        one-sided (run-law good-target guarded-law
                           domain/active-only-user-schema
                           {guarded-law {:min-hypothesis-false 1}})
        matcher-good (run-matcher matcher-target)
        matcher-control (run-matcher matcher-drift-target)
        evidence {:schema domain/user-schema
                  :test-check {:good good
                               :control control
                               :guarded-good guarded-good
                               :guarded-control guarded-control
                               :one-sided one-sided
                               :matcher-good matcher-good
                               :matcher-control matcher-control}}]
    (when-not (and (= :passed (:status good))
                   (= :failed (:status control))
                   (= :fail (:writ-result control))
                   (true? (:schema-valid? control))
                   (= :passed (:status guarded-good))
                   (true? (get-in guarded-good [:law-coverage :passed?]))
                   (pos? (get-in guarded-good
                                 [:law-coverage :counts :hypothesis-true]))
                   (pos? (get-in guarded-good
                                 [:law-coverage :counts :hypothesis-false]))
                   (= :failed (:status guarded-control))
                   (= :fail (:writ-result guarded-control))
                   (true? (:schema-valid? guarded-control))
                   (= :failed (:status one-sided))
                   (zero? (get-in one-sided
                                  [:law-coverage :counts :hypothesis-false]))
                   (false? (get-in one-sided [:law-coverage :passed?]))
                   (= :passed (:status matcher-good))
                   (= :runtime (:target-mode matcher-good))
                   (false? (:target-source-checked? matcher-good))
                   (true? (get-in matcher-good [:law-coverage :passed?]))
                   (pos? (get-in matcher-good
                                 [:law-coverage :counts :hypothesis-true]))
                   (pos? (get-in matcher-good
                                 [:law-coverage :counts :hypothesis-false]))
                   (= :failed (:status matcher-control))
                   (= :fail (:writ-result matcher-control))
                   (true? (:schema-valid? matcher-control)))
      (throw (ex-info "test.check Malli/Writ qualification failed" evidence)))
    (prn evidence)
    (shutdown-agents)))
