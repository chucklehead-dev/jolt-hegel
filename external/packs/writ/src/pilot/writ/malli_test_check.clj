(ns pilot.writ.malli-test-check
  "The JVM/test.check half of the one-schema Writ qualification."
  (:require [pilot.writ.malli-domain :as domain]
            [pilot.writ.malli-user-spec]
            [writ.generated :as generated]))

(def law 'a-user-roundtrips)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)
(def domains {law {'user {:malli domain/user-schema}}})

(defn- run-law [target]
  (let [report (generated/check-laws
                spec-ns
                {:backend :test-check
                 :target target
                 :laws [law]
                 :domains domains
                 :run-options {:test-cases 60 :seed 20261224}
                 :backend-options {:max-size 40}})
        run (get-in report [:runs 0])]
    (cond-> {:backend :test-check
             :status (:status report)
             :law law
             :tests (:cases run)
             :domain-kind (get-in report [:provenance :domains law 0 :kind])}
      (:failure run)
      (assoc :input (get-in run [:failure :input])
             :schema-valid? (get-in run [:failure :schema :valid?])
             :writ-result (get-in run [:failure :writ-verdict :result])))))

(defn -main [& _]
  (let [good (run-law good-target)
        control (run-law drift-target)
        evidence {:schema domain/user-schema
                  :test-check {:good good :control control}}]
    (when-not (and (= :passed (:status good))
                   (= :failed (:status control))
                   (= :fail (:writ-result control))
                   (true? (:schema-valid? control)))
      (throw (ex-info "test.check Malli/Writ qualification failed" evidence)))
    (prn evidence)
    (shutdown-agents)))
