(ns vibe.check.conformance.corpus-test
  "Runs the shared corpus through Hegel and test.check and compares semantic
  outcomes, evidence validity and portable replay."
  (:require [clojure.test :refer [deftest is testing]]
            [vibe.check.conformance.corpus :as corpus]
            [vibe.check.conformance.engine :as engine]
            [vibe.check.conformance.engines :as engines]
            [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.property :as p :refer [for-all]]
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

(deftest examples-found-by-either-engine-still-falsify-the-property
  ;; This evaluates each engine's example with the engine-independent example
  ;; evaluator. It shows the evidence is portable data that still falsifies the
  ;; property; it does not run the example through the other engine's runner.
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

(deftest a-pass-means-the-requested-valid-trials-passed
  (doseq [entry corpus/entries
          eng engines/all
          :let [result (run eng entry)]
          :when (r/pass? result)]
    (testing (str (:id entry) " on " (:id eng))
      (is (= :trials (:completion result)))
      (is (>= (get-in result [:counts :passed]) (get-in result [:counts :requested])))))
  (testing "discarded trials never count toward the request"
    (let [entry (some #(when (= :partial-discard (:id %)) %) corpus/entries)]
      (doseq [eng engines/all]
        (let [{:keys [counts]} (run eng entry)]
          (is (= 100 (:requested counts)))
          (is (>= (:passed counts) 100))
          (is (pos? (:discarded counts))))))))

(deftest the-attempt-budget-is-separate-from-the-valid-trial-request
  ;; test.check's adapter allows max-discard-ratio discards per requested
  ;; trial. With no discard allowance, a half-discarding property cannot reach
  ;; 100 valid trials and is :exhausted rather than a thin :pass.
  (let [entry (some #(when (= :partial-discard (:id %)) %) corpus/entries)
        result (engine/check engines/test-check (:property entry)
                             (assoc engines/run-opts :max-discard-ratio 0))]
    (is (= [] (r/explain-run result)))
    (is (= {:status :exhausted :discards :all :discard-class :assumption}
           (r/semantic-outcome result)))
    (is (< 0 (get-in result [:counts :passed]) 100))))

(deftest an-engine-may-finish-early-only-by-exhausting-the-search-space
  (let [prop (p/property {:id "corpus/no-inputs" :bindings []} (fn [_] true))
        hegel (engine/check engines/hegel prop engines/run-opts)
        test-check (engine/check engines/test-check prop engines/run-opts)]
    (is (= [] (r/explain-run hegel) (r/explain-run test-check)))
    (is (= :search-space (:completion hegel)) "Hegel knows a property with no inputs has one case")
    (is (< (get-in hegel [:counts :passed]) 100))
    (is (= :trials (:completion test-check)))))

(def malformed
  "Descriptions that pass the head check in for-all but are malformed below it."
  {"bad nested bounds" [:tuple [:integer 1 0]]
   "unknown nested head" [:vector [:bogus]]
   "negative size" [:vector [:integer 0 1] {:min-size -1}]
   "unknown size option" [:vector [:integer 0 1] {:size 3}]
   "inverted set size" [:set gen/boolean {:min-size 3 :max-size 1}]
   "missing integer bound" [:tuple [:integer 0]]
   "empty elements" [:hash-map {:a [:elements []]}]
   "fmap without a function" [:fmap :inc gen/boolean]
   "size options not a map" [:vector gen/boolean [1 2]]
   "malformed inside bind" [:bind (gen/vector gen/boolean {:max-size -2}) (fn [_] gen/boolean)]})

(deftest malformed-descriptions-are-compile-errors-on-every-engine
  (doseq [[label d] malformed
          eng engines/all]
    (testing (str label " on " (:id eng))
      (let [result (engine/check eng (p/property {:id "corpus/malformed" :bindings [[:x d]]}
                                                 (fn [_] true))
                                 engines/run-opts)]
        (is (= [] (r/explain-run result)))
        (is (= :error (:status result)))
        (is (= :compile (get-in result [:error :phase])))
        (is (some? (get-in result [:error :data :reason])))))))

(deftest descriptions-found-during-generation-are-validated-too
  (testing "a bind result"
    (doseq [eng engines/all]
      (let [result (engine/check eng (for-all {:id "corpus/bind-result"}
                                       [x (gen/bind (gen/integer 0 3) (fn [n] [:integer n 0]))]
                                       (integer? x))
                                 engines/run-opts)]
        (is (= [] (r/explain-run result)))
        (is (= :error (:status result)) (str (:id eng)))
        (is (= {:phase :compile} (select-keys (:error result) [:phase])))
        (is (= :generation (get-in result [:error :data :during]))))))
  (testing "a description passed to draw!"
    (let [bad (engine/check engines/hegel
                            (for-all {:id "corpus/bad-draw" :requires #{:draw-during-trial}}
                              [x (gen/integer 0 3)]
                              (< x (p/draw! [:integer 5 1])))
                            engines/run-opts)
          foreign (engine/check engines/hegel
                                (for-all {:id "corpus/foreign-draw" :requires #{:draw-during-trial}}
                                  [x (gen/integer 0 3)]
                                  (< x (p/draw! (gen/native :test-check :anything))))
                                engines/run-opts)]
      (is (= [] (r/explain-run bad) (r/explain-run foreign)))
      (is (= [:error :compile] [(:status bad) (get-in bad [:error :phase])]))
      (is (= [:unsupported :compile] [(:status foreign) (get-in foreign [:unsupported :phase])])))))
