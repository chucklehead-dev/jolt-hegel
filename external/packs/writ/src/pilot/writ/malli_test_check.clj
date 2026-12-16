(ns pilot.writ.malli-test-check
  "The JVM/test.check half of the one-schema Writ qualification."
  (:require [clojure.test.check :as tc]
            [clojure.test.check.properties :as prop]
            [malli.core :as m]
            [malli.generator :as mg]
            [pilot.writ.malli-domain :as domain]
            [pilot.writ.malli-user-spec]
            [writ.spec :as spec]))

(def law 'a-user-roundtrips)
(def spec-ns 'pilot.writ.malli-user-spec)
(def good-target 'pilot.writ.malli-user)
(def drift-target 'pilot.writ.malli-user-drift)

(defn- run-law [target]
  (let [{:keys [bindings evaluate!]}
        (-> (spec/law-execution-plan spec-ns {:target target :laws [law]})
            :laws first)
        result (tc/quick-check
                60
                (prop/for-all* [(mg/generator domain/user-schema)]
                  (fn [user]
                    (= :pass (:result (evaluate! [user])))))
                :seed 20261224
                :max-size 40)]
    (if (:pass? result)
      {:backend :test-check :status :passed :law law
       :tests (:num-tests result)}
      (let [values (vec (get-in result [:shrunk :smallest]))
            input (zipmap (map :name bindings) values)]
        {:backend :test-check :status :failed :law law
         :tests (:num-tests result)
         :input input
         :schema-valid? (m/validate domain/user-schema (get input 'user))
         :writ-result (:result (evaluate! values))}))))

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
