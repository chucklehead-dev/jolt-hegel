(ns pilot.relatum.generated-backends
  "Hegel qualification of a real Relatum law from its Writ types."
  (:require [relatum.query-spec]
            [writ.generated :as generated]))

(def law 'a-union-is-commutative)
(def good-target 'relatum.query)
(def drift-target 'pilot.relatum.query-drift)
(def domains {:from :writ})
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
             :domain-source
             (get-in report [:provenance :domains law :source])
             :domain-profile
             (get-in report [:provenance :domains law :profile])}
      failure
      (assoc :input (:input failure)
             :domain-valid? (get-in failure [:domain :valid?])
             :reproduced? (:reproduced? failure)
             :origin (:origin failure)))))

(defn qualify []
  (let [good (evidence (run good-target))
        control (evidence (run drift-target))
        result {:domains domains
                :hegel {:good good :control control}}]
    (when-not (and (= :passed (:status good))
                   (true? (get-in good [:law-coverage :passed?]))
                   (<= 20 (get-in good
                                  [:law-coverage :counts
                                   :conclusion-checks]))
                   (= :failed (:status control))
                   (= :writ (:domain-source good) (:domain-source control))
                   (= :portable-structural-v1
                      (:domain-profile good) (:domain-profile control))
                   (true? (:domain-valid? control))
                   (true? (:reproduced? control))
                   (not= (get-in control [:input 'a])
                         (get-in control [:input 'b])))
      (throw (ex-info "Relatum Writ/Hegel qualification failed" result)))
    result))
