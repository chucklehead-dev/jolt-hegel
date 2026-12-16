(ns pilot.writ.malli-backends
  "A deliberately local prototype for one-schema/two-runner Writ laws.

  This is qualification evidence, not yet a public facade. It keeps the API
  question small enough to answer from the two real result shapes."
  (:require [clojure.test.check :as tc]
            [clojure.test.check.properties :as prop]
            [hegel.generator :as hg]
            [hegel.malli :as hm]
            [malli.core :as m]
            [malli.generator :as mg]
            [pilot.writ.malli-user-spec]
            [writ.hegel :as writ-hegel]
            [writ.spec :as spec]))

(def user-schema
  [:map {:closed true}
   [:id [:int {:min -20 :max 20}]]
   [:name [:string {:min 1 :max 12}]]
   [:active :boolean]])

(def law 'a-user-roundtrips)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Malli backend pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- plan-law [target]
  (-> (spec/law-execution-plan spec-ns {:target target :laws [law]})
      :laws
      first))

(defn- test-check-run [target]
  (let [{:keys [bindings evaluate!]} (plan-law target)
        generator (mg/generator user-schema)
        result (tc/quick-check
                60
                (prop/for-all* [generator]
                  (fn [user]
                    (= :pass (:result (evaluate! [user])))))
                :seed 20261224
                :max-size 40)]
    (if (:pass? result)
      {:backend :test-check
       :status :passed
       :law law
       :tests (:num-tests result)}
      (let [values (vec (get-in result [:shrunk :smallest]))
            input (zipmap (map :name bindings) values)
            verdict (evaluate! values)]
        {:backend :test-check
         :status :failed
         :law law
         :tests (:num-tests result)
         :input input
         :schema-valid? (m/validate user-schema (get input 'user))
         :writ-result (:result verdict)}))))

(defn- hegel-run [target]
  (writ-hegel/check-laws
   spec-ns
   {:target target
    :laws [law]
    :input-generators
    {law (hg/tuple* [(hm/generator user-schema)])}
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
             :schema-valid? (m/validate user-schema (get input 'user))
             :reproduced? (:reproduced? failure)
             :origin (:hegel/origin data)))))

(defn qualify []
  (let [test-check-good (test-check-run good-target)
        test-check-bad (test-check-run drift-target)
        hegel-good-report (hegel-run good-target)
        hegel-bad-report (hegel-run drift-target)
        hegel-good (hegel-evidence hegel-good-report)
        hegel-bad (hegel-evidence hegel-bad-report)
        evidence {:schema user-schema
                  :test-check {:good test-check-good :control test-check-bad}
                  :hegel {:good hegel-good :control hegel-bad}}]
    (require! :same-law-passes-both-backends
              (and (= :passed (:status test-check-good))
                   (= :passed (:status hegel-good))
                   (= law (:law test-check-good) (:law hegel-good)))
              evidence)
    (require! :same-drift-fails-both-backends
              (and (= :failed (:status test-check-bad))
                   (= :failed (:status hegel-bad))
                   (= :fail (:writ-result test-check-bad))
                   (= law (:law test-check-bad) (:law hegel-bad)))
              evidence)
    (require! :both-minimal-inputs-still-satisfy-the-schema
              (and (true? (:schema-valid? test-check-bad))
                   (true? (:schema-valid? hegel-bad))
                   (true? (:reproduced? hegel-bad)))
              evidence)
    (require! :hegel-used-the-explicit-malli-domain
              (= :caller (:generator-source hegel-good))
              evidence)
    evidence))
