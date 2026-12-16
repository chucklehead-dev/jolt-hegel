(ns pilot.writ.malli-backends
  "The Jolt/Hegel half of a one-schema/two-runner Writ pilot.

  The JVM/test.check half is in `pilot.writ.malli-test-check`, because Malli's
  stock generator requires clojure.spec.gen.alpha, which Jolt does not supply."
  (:require [hegel.generator :as hg]
            [hegel.malli :as hm]
            [malli.core :as m]
            [pilot.writ.malli-domain :as domain]
            [pilot.writ.malli-user-spec]
            [writ.hegel :as writ-hegel]
            [writ.spec :as spec]))

(def law 'a-user-roundtrips)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Malli backend pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- hegel-run [target]
  (writ-hegel/check-laws
   spec-ns
   {:target target
    :laws [law]
    :input-generators
    {law (hg/tuple* [(hm/generator domain/user-schema)])}
    :run-options {:test-cases 60
                  :seed 20261224
                  :database ""
                  :verbosity :quiet}}))

(defn- hegel-evidence [report]
  (let [result (get-in report [:runs 0 :result])
        failure (or (first (:failures result)) (first (:final result)))
        data (some-> failure :exception ex-data)
        input (:input data)]
    (cond-> {:backend :hegel
             :status (:status report)
             :law law
             :generator-source
             (get-in report [:provenance :input-generators :laws law :source])}
      failure
      (assoc :input input
             :schema-valid? (m/validate domain/user-schema (get input 'user))
             :reproduced? (:reproduced? failure)
             :origin (:hegel/origin data)))))

(defn qualify []
  ;; Force the same Writ plan seam used by the JVM half before resolving the
  ;; optional Hegel facade.
  (spec/law-execution-plan spec-ns {:target good-target :laws [law]})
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
    (require! :hegel-used-the-explicit-malli-domain
              (= :caller (:generator-source hegel-good))
              evidence)
    evidence))
