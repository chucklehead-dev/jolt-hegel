(ns vibe.check.conformance.corpus-test
  "Runs the shared corpus through Hegel and test.check and compares semantic
  outcomes, evidence validity and portable replay."
  (:require [clojure.test :refer [deftest is testing]]
            [vibe.check.conformance.corpus :as corpus]
            [vibe.check.conformance.engine :as engine]
            [vibe.check.conformance.engines :as engines]
            [vibe.check.conformance.result :as r]))

(defn- run [eng entry]
  (engine/check eng (:property entry) engines/run-opts))

(deftest every-corpus-run-conforms-and-matches-its-semantic-expectation
  (doseq [entry corpus/entries
          eng engines/all]
    (testing (str (:id entry) " on " (:id eng))
      (reset! corpus/invocations {})
      (let [result (run eng entry)
            expected (corpus/expectation entry (:id eng))]
        (is (= [] (r/explain-run result)))
        (is (= expected (r/semantic-outcome result)))
        (is (= (:id eng) (get-in result [:engine :id])))
        (when (contains? (:never-invoked entry) (:id eng))
          (is (nil? (get @corpus/invocations (:id entry)))
              "a preflight refusal never runs the property body"))))))

(deftest failing-evidence-is-valid-on-every-engine
  (doseq [entry corpus/entries
          :when (:counterexample? entry)
          eng engines/all]
    (testing (str (:id entry) " on " (:id eng))
      (let [result (run eng entry)
            {:keys [original minimal]} (:failure result)]
        (is (r/fail? result))
        (is ((:counterexample? entry) (:bindings original)) "original example is a real counterexample")
        (is ((:counterexample? entry) (:bindings minimal)) "minimal example is a real counterexample")
        (is (= (set (map first (get-in entry [:property :bindings])))
               (set (keys (:bindings minimal)))))
        (when-let [cause? (:cause entry)]
          (is (cause? (:cause minimal))))))))

(deftest portable-examples-replay-on-the-property-without-an-engine
  (doseq [entry corpus/entries
          :when (:counterexample? entry)
          eng engines/all]
    (testing (str (:id entry) " from " (:id eng))
      (let [result (run eng entry)
            example (engine/portable-example result)
            replayed (engine/replay-portable (:property entry) example)]
        (is (= :reproduced (:status replayed)))
        (is (= (get-in result [:failure :minimal :bindings]) (get-in replayed [:trial :bindings])))))))

(deftest examples-from-one-engine-are-regressions-for-the-other
  ;; Portable examples are engine-independent by construction. The minimal
  ;; examples may differ; each must still fail the same property.
  (doseq [entry corpus/entries
          :when (:counterexample? entry)]
    (let [[from-hegel from-tc] (map #(engine/portable-example (run % entry)) engines/all)]
      (doseq [example [from-hegel from-tc]]
        (is (= :reproduced (:status (engine/replay-portable (:property entry) example))))))))

(deftest unsupported-and-error-runs-are-never-verdicts
  (doseq [entry corpus/entries
          eng engines/all
          :let [result (run eng entry)]
          :when (#{:unsupported :error} (:status result))]
    (testing (str (:id entry) " on " (:id eng))
      (is (not (r/verdict? result)))
      (is (not (contains? result :failure)))
      (is (nil? (engine/portable-example result))))))

(deftest undeclared-capabilities-are-reported-even-where-they-work
  (let [entry (some #(when (= :undeclared-draw (:id %)) %) corpus/entries)]
    (doseq [eng engines/all]
      (is (= [{:kind :undeclared-capabilities :capabilities #{:draw-during-trial}}]
             (:warnings (run eng entry)))))))

(deftest compile-errors-name-their-phase
  (let [entry (some #(when (= :invalid-description (:id %)) %) corpus/entries)]
    (doseq [eng engines/all]
      (is (= :compile (get-in (run eng entry) [:error :phase]))))))
