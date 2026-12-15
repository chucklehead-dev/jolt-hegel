(ns hegel.writ-test
  (:require [clojure.edn :as edn]
            [clojure.test :refer [deftest is testing]]
            [hegel.stateful.journal :as journal]
            [hegel.writ :as writ]))

(def history
  {:format :hegel/stateful-history
   :schema-version 1
   :stateful-step-count 50
   :rules [{:id "store/insert" :weight 1.0}
           {:id "store/revise" :weight 2.0}]
   :invariants ["receipt-consistent"]
   :max-entries 64
   :max-bytes 16384
   :events [{:rule "store/insert" :input nil :outcome :inserted
             :model-after {:revision 0}}
            {:rule "store/revise" :input {:expected 0} :outcome :updated
             :model-before {:revision 0} :model-after {:revision 1}}]})

(defn- error-of [f]
  (try (f) nil (catch Throwable error error)))

(deftest successful-history-is-a-lossless-writ-path-projection
  (let [trace (writ/history->trace history {:meta {:target 'store}})]
    (is (= 1 (:writ/trace trace)))
    (is (= {:source :hegel.stateful
            :kind :path
            :target 'store
            :hegel/history (dissoc history :events)}
           (:meta trace)))
    (is (= [] (:vars trace)))
    (is (nil? (:loop trace)))
    (is (= [{:kind :step :step 'store/insert
             :value (first (:events history))}
            {:kind :step :step 'store/revise
             :value (second (:events history))}]
           (:states trace)))
    (is (= trace (edn/read-string (pr-str trace))))))

(deftest invalid-histories-fail-before-projection
  (let [error (error-of #(writ/history->trace
                         (assoc history :schema-version 2)))]
    (is (:hegel/usage-error? (ex-data error)))
    (is (= :unsupported-format (:reason (ex-data error))))))

(deftest rule-step-mapping-must-be-readable-symbols-and-one-to-one
  (testing "the default rejects a Hegel ID that is not readable EDN"
    (let [bad (-> history
                  (assoc :rules [{:id "rule with spaces" :weight 1.0}])
                  (assoc :events [{:rule "rule with spaces"}]))
          error (error-of #(writ/history->trace bad))]
      (is (= :invalid-step (:reason (ex-data error))))))
  (testing "a caller can provide a stable safe mapping"
    (let [odd (-> history
                  (assoc :rules [{:id "rule with spaces" :weight 1.0}])
                  (assoc :events [{:rule "rule with spaces"}]))]
      (is (= 'counter/step
             (get-in (writ/history->trace odd {:rule->step (constantly 'counter/step)})
                     [:states 0 :step])))))
  (testing "two rules cannot collapse to one Writ step"
    (let [error (error-of #(writ/history->trace
                           history {:rule->step (constantly 'same)}))]
      (is (= :duplicate-steps (:reason (ex-data error))))))
  (testing "a custom step must also round-trip through EDN"
    (let [error (error-of #(writ/history->trace
                           history {:rule->step (constantly (symbol "bad step"))}))]
      (is (= :invalid-step (:reason (ex-data error)))))))

(deftest reserved-metadata-cannot-change-the-projection-contract
  (doseq [key [:source :kind :hegel/history :hegel/origin]]
    (let [error (error-of #(writ/history->trace history {:meta {key :override}}))]
      (is (= :reserved-meta-keys (:reason (ex-data error)))))))

(deftest metadata-must-be-portable-edn
  (let [error (error-of #(writ/history->trace history {:meta {:secret identity}}))]
    (is (= :invalid-meta (:reason (ex-data error))))))

(deftest failure-projection-uses-only-confirmed-projected-evidence
  (let [events [{:rule "store/insert" :input {:id 1} :outcome :inserted}]
        failure {:origin "store/durable"
                 :exception (ex-info "secret exception text" {})}
        trace (with-redefs [journal/fixture (fn [actual]
                                             (is (identical? failure actual))
                                             events)]
                (writ/failure->trace failure))]
    (is (= :counterexample (get-in trace [:meta :kind])))
    (is (= "store/durable" (get-in trace [:meta :hegel/origin])))
    (is (= events (mapv :value (:states trace))))
    (is (not (.contains (pr-str trace) "secret exception text")))))
