(ns pilot.relatum.malli-backends
  "Hegel qualification of a real Relatum law from shared Malli domains."
  (:require [pilot.relatum.malli-domain :as domain]
            [relatum.query-spec]
            [writ.generated :as generated]))

(def law 'a-union-is-commutative)
(def good-target 'relatum.query)
(def drift-target 'pilot.relatum.query-drift)
(def domains
  {law {'a {:malli domain/row-id-schema}
        'b {:malli domain/row-id-schema}}})
(def coverage {law {:min-conclusion-checks 20}})

(defn- run [target]
  (generated/check-laws
   'relatum.query-spec
   {:backend :hegel
    :target target
    :laws [law]
    :domains domains
    :law-coverage coverage
    :run-options {:test-cases 80 :seed 20261226}
    :backend-options {:database "" :verbosity :quiet}}))

(defn- evidence [report]
  (let [run (get-in report [:runs 0])
        failure (:failure run)]
    (cond-> {:backend :hegel
             :status (:status report)
             :law law
             :law-coverage (:law-coverage run)
             :domain-kind
             (get-in report [:provenance :domains law 0 :kind])}
      failure
      (assoc :input (:input failure)
             :schema-valid? (get-in failure [:schema :valid?])
             :reproduced? (:reproduced? failure)
             :origin (:origin failure)))))

(defn qualify []
  (let [good (evidence (run good-target))
        control (evidence (run drift-target))
        result {:schema domain/row-id-schema
                :hegel {:good good :control control}}]
    (when-not (and (= :passed (:status good))
                   (true? (get-in good [:law-coverage :passed?]))
                   (<= 20 (get-in good
                                  [:law-coverage :counts
                                   :conclusion-checks]))
                   (= :failed (:status control))
                   (true? (:schema-valid? control))
                   (true? (:reproduced? control))
                   (not= (get-in control [:input 'a])
                         (get-in control [:input 'b])))
      (throw (ex-info "Relatum Malli/Hegel qualification failed" result)))
    result))
