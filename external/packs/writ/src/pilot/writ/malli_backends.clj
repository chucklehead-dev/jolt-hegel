(ns pilot.writ.malli-backends
  "The Jolt/Hegel half of a one-schema/two-runner Writ pilot.

  The JVM/test.check half is in `pilot.writ.malli-test-check`, because Malli's
  stock generator requires clojure.spec.gen.alpha, which Jolt does not supply."
  (:require [pilot.writ.malli-domain :as domain]
            [pilot.writ.malli-user-spec]
            [writ.generated :as generated]))

(def law 'a-user-roundtrips)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)
(def domains {law {'user {:malli domain/user-schema}}})

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Malli backend pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- hegel-run [target]
  (generated/check-laws
   spec-ns
   {:backend :hegel
    :target target
    :laws [law]
    :domains domains
    :run-options {:test-cases 60 :seed 20261224}
    :backend-options {:database "" :verbosity :quiet}}))

(defn- hegel-evidence [report]
  (let [run (get-in report [:runs 0])
        failure (:failure run)]
    (cond-> {:backend :hegel
             :status (:status report)
             :law law
             :domain-kind
             (get-in report [:provenance :domains law 0 :kind])}
      failure
      (assoc :input (:input failure)
             :schema-valid? (get-in failure [:schema :valid?])
             :reproduced? (:reproduced? failure)
             :origin (:origin failure)))))

(defn qualify []
  (let [hegel-good-report (hegel-run good-target)
        hegel-bad-report (hegel-run drift-target)
        hegel-good (hegel-evidence hegel-good-report)
        hegel-bad (hegel-evidence hegel-bad-report)
        evidence {:schema domain/user-schema
                  :hegel {:good hegel-good :control hegel-bad}}]
    (require! :law-passes-with-malli-domain
              (and (= :passed (:status hegel-good))
                   (= law (:law hegel-good)))
              evidence)
    (require! :drift-fails-with-malli-domain
              (and (= :failed (:status hegel-bad))
                   (= law (:law hegel-bad)))
              evidence)
    (require! :minimal-input-still-satisfies-the-schema
              (and (true? (:schema-valid? hegel-bad))
                   (true? (:reproduced? hegel-bad)))
              evidence)
    (require! :hegel-used-the-writ-owned-malli-domain
              (= :malli (:domain-kind hegel-good))
              evidence)
    evidence))
