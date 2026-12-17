(ns pilot.writ.malli-backends
  "The Jolt/Hegel half of a one-schema/two-runner Writ pilot.

  The JVM/test.check half is in `pilot.writ.malli-test-check`, because Malli's
  stock generator requires clojure.spec.gen.alpha, which Jolt does not supply."
  (:require [ensemble.life-spec]
            [ensemble.match-spec]
            [pilot.writ.malli-domain :as domain]
            [pilot.writ.malli-user-spec]
            [writ.generated :as generated]))

(def law 'a-user-roundtrips)
(def guarded-law 'an-active-user-roundtrips)
(def ensemble-law 'waking-is-only-from-hibernation)
(def matcher-law 'a-repeated-name-rejects-different-elements)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)
(def ensemble-target 'ensemble.life)
(def ensemble-drift-target 'pilot.writ.ensemble-life-drift)
(def matcher-target 'ensemble.match)
(def matcher-drift-target 'pilot.writ.ensemble-match-drift)
(def guarded-requirements
  {guarded-law {:min-hypothesis-true 10
                :min-hypothesis-false 5
                :min-conclusion-checks 10
                :max-discard-ratio 0.9}})

(def ensemble-requirements
  {ensemble-law {:min-hypothesis-true 1
                 :min-hypothesis-false 1
                 :min-conclusion-checks 1}})

(def matcher-requirements
  {matcher-law {:min-hypothesis-true 10
                :min-hypothesis-false 1
                :min-conclusion-checks 10}})

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Malli backend pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- hegel-run [target selected-law schema requirements]
  (generated/check-laws
   spec-ns
   (cond-> {:backend :hegel
            :target target
            :laws [selected-law]
            :domains {selected-law {'user {:malli schema}}}
            :run-options {:test-cases 60 :seed 20261224}
            :backend-options {:database "" :verbosity :quiet}}
     requirements (assoc :law-coverage requirements))))

(defn- hegel-evidence [selected-law report]
  (let [run (get-in report [:runs 0])
        failure (:failure run)]
    (cond-> {:backend :hegel
             :status (:status report)
             :law selected-law
             :target-mode (get-in report [:provenance :target-mode])
             :target-source-checked?
             (get-in report [:provenance :target-source-checked?])
             :domain-kind
             (get-in report [:provenance :domains selected-law 0 :kind])}
      (:law-coverage run)
      (assoc :law-coverage (:law-coverage run))
      failure
      (assoc :input (:input failure)
             :schema-valid? (get-in failure [:schema :valid?])
             :reproduced? (:reproduced? failure)
             :origin (:origin failure)))))

(defn- ensemble-run [target]
  (generated/check-laws
   'ensemble.life-spec
   {:backend :hegel
    :target target
    :laws [ensemble-law]
    :domains {ensemble-law
              {'l {:malli domain/life-schema}
               'e {:malli domain/event-schema}}}
    :law-coverage ensemble-requirements
    :run-options {:test-cases 60 :seed 20261225}
    :backend-options {:database "" :verbosity :quiet
                      :suppress-health-checks [:filter-too-much]}}))

(defn- matcher-run [target]
  (generated/check-laws
   'ensemble.match-spec
   {:backend :hegel
    :target-mode :runtime
    :target target
    :laws [matcher-law]
    :domains {matcher-law
              {'a {:malli domain/match-value-schema}
               'b {:malli domain/match-value-schema}}}
    :law-coverage matcher-requirements
    :run-options {:test-cases 60 :seed 20261226}
    :backend-options {:database "" :verbosity :quiet}}))

(defn qualify []
  (let [hegel-good (hegel-evidence
                    law (hegel-run good-target law domain/user-schema nil))
        hegel-bad (hegel-evidence
                   law (hegel-run drift-target law domain/user-schema nil))
        guarded-good
        (hegel-evidence
         guarded-law
         (hegel-run good-target guarded-law domain/user-schema
                    guarded-requirements))
        guarded-control
        (hegel-evidence
         guarded-law
         (hegel-run drift-target guarded-law domain/user-schema
                    guarded-requirements))
        one-sided
        (hegel-evidence
         guarded-law
         (hegel-run good-target guarded-law domain/active-only-user-schema
                    {guarded-law {:min-hypothesis-false 1}}))
        ensemble-good
        (hegel-evidence ensemble-law (ensemble-run ensemble-target))
        ensemble-control
        (hegel-evidence ensemble-law (ensemble-run ensemble-drift-target))
        matcher-good
        (hegel-evidence matcher-law (matcher-run matcher-target))
        matcher-control
        (hegel-evidence matcher-law (matcher-run matcher-drift-target))
        evidence {:schema domain/user-schema
                  :matcher-source-sha256
                  (System/getenv "PILOT_ENSEMBLE_MATCH_SPEC_SHA256")
                  :hegel {:good hegel-good
                          :control hegel-bad
                          :guarded-good guarded-good
                          :guarded-control guarded-control
                          :one-sided one-sided
                          :ensemble-good ensemble-good
                          :ensemble-control ensemble-control
                          :matcher-good matcher-good
                          :matcher-control matcher-control}}]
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
    (require! :guarded-law-exercises-both-semantic-paths
              (and (= :passed (:status guarded-good))
                   (true? (get-in guarded-good [:law-coverage :passed?]))
                   (pos? (get-in guarded-good
                                 [:law-coverage :counts
                                  :hypothesis-true]))
                   (pos? (get-in guarded-good
                                 [:law-coverage :counts
                                  :hypothesis-false])))
              evidence)
    (require! :guarded-drift-is-a-real-counterexample
              (and (= :failed (:status guarded-control))
                   (true? (:schema-valid? guarded-control))
                   (true? (:reproduced? guarded-control)))
              evidence)
    (require! :unreachable-semantic-path-is-not-a-pass
              (and (= :failed (:status one-sided))
                   (zero? (get-in one-sided
                                  [:law-coverage :counts
                                   :hypothesis-false]))
                   (false? (get-in one-sided
                                   [:law-coverage :passed?])))
              evidence)
    (require! :real-ensemble-law-exercises-both-paths
              (and (= :passed (:status ensemble-good))
                   (true? (get-in ensemble-good [:law-coverage :passed?]))
                   (pos? (get-in ensemble-good
                                 [:law-coverage :counts :hypothesis-true]))
                   (pos? (get-in ensemble-good
                                 [:law-coverage :counts :hypothesis-false])))
              evidence)
    (require! :real-ensemble-mutation-still-fails
              (and (= :failed (:status ensemble-control))
                   (true? (:schema-valid? ensemble-control))
                   (true? (:reproduced? ensemble-control)))
              evidence)
    (require! :real-ensemble-matcher-law-exercises-both-paths
              (and (= :passed (:status matcher-good))
                   (= :runtime (:target-mode matcher-good))
                   (false? (:target-source-checked? matcher-good))
                   (true? (get-in matcher-good [:law-coverage :passed?]))
                   (pos? (get-in matcher-good
                                 [:law-coverage :counts :hypothesis-true]))
                   (pos? (get-in matcher-good
                                 [:law-coverage :counts :hypothesis-false])))
              evidence)
    (require! :real-ensemble-matcher-law-is-pinned-source
              (boolean
               (re-matches #"[0-9a-f]{64}"
                           (or (:matcher-source-sha256 evidence) "")))
              evidence)
    (require! :real-ensemble-matcher-mutation-fails
              (and (= :failed (:status matcher-control))
                   (true? (:schema-valid? matcher-control))
                   (true? (:reproduced? matcher-control)))
              evidence)
    evidence))
