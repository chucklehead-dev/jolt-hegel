(ns pilot.relatum.malli-test-check
  "JVM/test.check qualification of the same Relatum law and Malli domain."
  (:require [pilot.relatum.malli-domain :as domain]
            [relatum.query-spec]
            [writ.generated :as generated]))

(def law 'a-union-is-commutative)
(def domains
  {law {'a {:malli domain/row-id-schema}
        'b {:malli domain/row-id-schema}}})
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
             :law-coverage (:law-coverage run)}
      (:failure run)
      (assoc :input (get-in run [:failure :input])
             :schema-valid? (get-in run [:failure :schema :valid?])
             :writ-result (get-in run [:failure :writ-verdict :result])))))

(defn -main [& _]
  (let [good (run 'relatum.query)
        control (run 'pilot.relatum.query-drift)
        result {:schema domain/row-id-schema
                :test-check {:good good :control control}}]
    (when-not (and (= :passed (:status good))
                   (true? (get-in good [:law-coverage :passed?]))
                   (<= 20 (get-in good
                                  [:law-coverage :counts
                                   :conclusion-checks]))
                   (= :failed (:status control))
                   (= :fail (:writ-result control))
                   (true? (:schema-valid? control))
                   (not= (get-in control [:input 'a])
                         (get-in control [:input 'b])))
      (throw (ex-info "Relatum Malli/test.check qualification failed" result)))
    (prn result)
    (shutdown-agents)))
