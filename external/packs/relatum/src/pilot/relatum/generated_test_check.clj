(ns pilot.relatum.generated-test-check
  "JVM/test.check qualification of the same Relatum law and Writ types."
  (:require [relatum.query-spec]
            [writ.generated :as generated]))

(def law 'a-union-is-commutative)
(def domains {:from :writ})
(def coverage {law {:min-conclusion-checks 20}})

(defn- run [target]
  (let [report
        (generated/check-laws
         'relatum.query-spec
         {:backend :test-check
          :target target
          :laws [law]
          :domains domains
          :law-coverage coverage
          :run-options {:test-cases 80 :seed 20261226}
          :backend-options {:max-size 40}})
        run (get-in report [:runs 0])]
    (cond-> {:backend :test-check
             :status (:status report)
             :law law
             :tests (:cases run)
             :law-coverage (:law-coverage run)
             :domain-source
             (get-in report [:provenance :domains law :source])
             :domain-profile
             (get-in report [:provenance :domains law :profile])}
      (:failure run)
      (assoc :input (get-in run [:failure :input])
             :domain-valid? (get-in run [:failure :domain :valid?])
             :writ-result (get-in run [:failure :writ-verdict :result])))))

(defn -main [& _]
  (let [good (run 'relatum.query)
        control (run 'pilot.relatum.query-drift)
        result {:domains domains
                :test-check {:good good :control control}}]
    (when-not (and (= :passed (:status good))
                   (true? (get-in good [:law-coverage :passed?]))
                   (<= 20 (get-in good
                                  [:law-coverage :counts
                                   :conclusion-checks]))
                   (= :failed (:status control))
                   (= :fail (:writ-result control))
                   (= :writ (:domain-source good) (:domain-source control))
                   (= :portable-structural-v1
                      (:domain-profile good) (:domain-profile control))
                   (true? (:domain-valid? control))
                   (not= (get-in control [:input 'a])
                         (get-in control [:input 'b])))
      (throw (ex-info "Relatum Writ/test.check qualification failed" result)))
    (prn result)
    (shutdown-agents)))
