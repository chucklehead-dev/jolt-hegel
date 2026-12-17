(ns vibe.check.conformance.result-test
  "The version 1 result schema and property construction rules."
  (:require [clojure.test :refer [deftest is testing]]
            [vibe.check.conformance.engine :as engine]
            [vibe.check.conformance.engines :as engines]
            [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.property :as p :refer [for-all]]
            [vibe.check.conformance.result :as r]))

(def prop (for-all {:id "schema/sample"} [x (gen/integer 0 1)] true))

(def base (engine/base-result engines/hegel prop))

(def examples
  {:pass (assoc base :status :pass :completion :trials
               :counts {:requested 10 :trials 12 :passed 10 :discarded 2})
   :fail (assoc base :status :fail
                :failure {:original {:outcome :fail :bindings {:x 1} :cause {:kind :falsified}}
                          :minimal {:outcome :fail :bindings {:x 1}
                                    :cause {:kind :thrown :type "class clojure.lang.ExceptionInfo"
                                            :message "m" :data nil}}})
   :exhausted (assoc base :status :exhausted :discards :all :exhausted {:discard :assumption})
   :unsupported (assoc base :status :unsupported
                       :unsupported {:phase :preflight :capabilities #{:draw-during-trial}})
   :error (assoc base :status :error :error {:phase :run :message "boom" :data {}})})

(deftest exactly-five-run-statuses
  (is (= #{:pass :fail :exhausted :unsupported :error} r/run-statuses (set (keys examples)))))

(deftest every-status-has-a-conforming-example
  (doseq [[status run] examples]
    (testing status (is (= [] (r/explain-run run))))))

(deftest status-payloads-are-exclusive
  (is (seq (r/explain-run (assoc (:pass examples) :failure (:failure (:fail examples))))))
  (is (seq (r/explain-run (assoc (:fail examples) :error {:phase :run :message "x"}))))
  (is (seq (r/explain-run (assoc (:unsupported examples) :failure (:failure (:fail examples)))))))

(deftest malformed-runs-are-explained
  (doseq [[label run] {"unknown status" (assoc (:pass examples) :status :passed)
                       "missing engine" (dissoc (:pass examples) :engine)
                       "wrong version" (assoc (:pass examples) :vibe.check/result 2)
                       "unknown capability" (assoc (:pass examples) :requires #{:time-travel})
                       "fail without evidence" (dissoc (:fail examples) :failure)
                       "passing trial as evidence" (assoc-in (:fail examples) [:failure :minimal :outcome] :pass)
                       "symbol binding keys" (assoc-in (:fail examples) [:failure :minimal :bindings] {'x 1})
                       "unsupported without capability" (assoc-in (:unsupported examples) [:unsupported :capabilities] #{})
                       "exhausted without class" (assoc (:exhausted examples) :exhausted {})
                       "error without phase" (assoc (:error examples) :error {:message "x"})
                       "missing identity" (dissoc (:pass examples) :property)
                       "count discards" (assoc (:pass examples) :discards 3)
                       "pass without completion" (dissoc (:pass examples) :completion)
                       "thin pass" (assoc-in (:pass examples) [:counts :passed] 1)
                       "completion on a failure" (assoc (:fail examples) :completion :trials)
                       "counts without request" (update (:pass examples) :counts dissoc :requested)}]
    (testing label (is (seq (r/explain-run run))))))

(deftest verdicts-are-pass-fail-or-exhausted
  (is (= #{:pass :fail :exhausted}
         (set (keep (fn [[status run]] (when (r/verdict? run) status)) examples)))))

(deftest trials-pass-fail-or-discard
  (is (r/trial? {:outcome :pass :bindings {}}))
  (is (r/trial? {:outcome :discard :bindings {:x 1} :discard :generator}))
  (is (not (r/trial? {:outcome :discard :bindings {:x 1}})))
  (is (not (r/trial? {:outcome :pass :bindings {} :cause {:kind :falsified}})))
  (is (not (r/trial? {:outcome :unsupported :bindings {}}))))

(deftest for-all-binds-keyword-keys
  (let [captured (atom nil)
        prop (for-all {:id "schema/keys"} [user (gen/just {:id 1}) n (gen/integer 0 0)]
               (reset! captured [user n]) true)]
    (is (= [[:user [:just {:id 1}]] [:n [:integer 0 0]]] (:bindings prop)))
    (is (= {:outcome :pass :bindings {:user {:id 1} :n 0}}
           (p/evaluate-trial prop {:user {:id 1} :n 0} {:ops {} :used (atom #{})})))
    (is (= [{:id 1} 0] @captured))))

(deftest property-definitions-are-validated-before-any-engine
  (doseq [[label thunk] {"unknown requirement" #(p/property {:id "x" :bindings [] :requires #{:time-travel}} (fn [_] true))
                         "missing id" #(p/property {:bindings []} (fn [_] true))
                         "symbol key" #(p/property {:id "x" :bindings [['x (gen/integer 0 1)]]} (fn [_] true))
                         "not a description" #(p/property {:id "x" :bindings [[:x 3]]} (fn [_] true))
                         "duplicate names" #(p/property {:id "x" :bindings [[:x gen/boolean] [:x gen/boolean]]} (fn [_] true))}]
    (testing label
      (is (= ::p/invalid-property
             (:type (ex-data (try (thunk) nil (catch Throwable e e)))))))))

(deftest trial-operations-outside-a-trial-say-so
  (is (= ::p/no-trial (:type (ex-data (try (p/draw! gen/boolean) (catch Throwable e e)))))))
