(ns hegel.characterization-test
  "Characterization of today's public hegel.core behaviour, pinned before
  vibe.check extraction. These tests describe what jolt-hegel does now,
  including behaviour the vibe.check layer must adapt (for example, run-test!
  ignores a property's return value). They are the guardrail for the
  extraction: a change here is a change to existing consumers."
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is testing]]
            [hegel.core :as h]
            [hegel.ffi :as hffi]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.replay-bundle :as bundle]
            [hegel.version :as version]))

(def opts {:test-cases 100 :seed 5 :database "" :verbosity :quiet
           :report-multiple-failures? false})

(defn- caught [thunk] (try (thunk) nil (catch Throwable e e)))
(defn- error-type [thunk] (:type (ex-data (caught thunk))))

(defn- minimal-data [result] (ex-data (get-in result [:final 0 :exception])))

;; ---------------------------------------------------------------------------
;; Ordinary bindings

(deftest ordinary-draws-stay-in-domain-and-count-valid-cases
  (let [seen (atom [])
        result (h/run-test! opts (fn [_]
                                   (let [x (h/draw! (g/integer -3 3) "x")
                                         v (h/draw! (g/vector {:max-size 4} (g/boolean)))]
                                     (swap! seen conj [x v]))))]
    (is (= :passed (:status result)))
    (is (true? (:passed? result)))
    (is (= "5" (:seed result)) "the seed is reported as a string")
    (is (= (count @seen) (:valid-test-cases result)))
    (is (<= (:valid-test-cases result) 100))
    (is (every? (fn [[x v]] (and (<= -3 x 3) (<= (count v) 4) (every? boolean? v))) @seen))))

(deftest run-test-ignores-the-property-return-value
  ;; hegel.core failures are thrown. A falsy return value passes; vibe.check's
  ;; property layer is responsible for turning false into :falsified.
  (let [result (h/run-test! opts (fn [_] (h/draw! (g/integer 0 10)) false))]
    (is (= :passed (:status result)))))

;; ---------------------------------------------------------------------------
;; Assumptions and filters

(deftest partial-assumptions-pass-and-count-invalid-cases
  (let [result (h/run-test! opts (fn [_] (h/assume! (even? (h/draw! (g/integer 0 10))))))]
    (is (= :passed (:status result)))
    (is (pos? (:invalid-test-cases result)))
    (is (= 100 (:valid-test-cases result)) "rejected cases do not use the valid-case budget")))

(deftest total-rejection-throws-a-filter-too-much-run-error
  (doseq [[label property]
          {"assume!" (fn [_] (h/draw! (g/integer 0 10)) (h/assume! false))
           "filter" (fn [_] (h/draw! (g/filter (constantly false) (g/integer 0 10))))}]
    (testing label
      (let [e (caught #(h/run-test! opts property))]
        (is (= :hegel.core/run-error (:type (ex-data e))))
        (is (str/includes? (ex-message e) "FilterTooMuch"))
        (is (= "5" (:seed (ex-data e))))))))

(deftest assume-outside-a-run-has-no-test-case
  (is (= :hegel.core/no-test-case (error-type #(h/assume! true)))))

;; ---------------------------------------------------------------------------
;; Thrown failures

(deftest thrown-failures-are-shrunk-and-keep-the-exception
  (let [result (h/run-test! opts (fn [_]
                                   (let [x (h/draw! (g/integer 0 100))]
                                     (when (> x 10) (throw (ex-info "too large" {:x x}))))))
        final (get-in result [:final 0])
        observed (first (:observed-failures result))]
    (is (= :failed (:status result)))
    (is (false? (:passed? result)))
    (is (false? (:flaky? result)))
    (is (= 1 (:n-failures result)))
    (is (= :interesting (:status final)))
    (is (= {:x 11} (ex-data (:exception final))) "shrinks to the boundary")
    (is (= "too large" (ex-message (:exception final))))
    (testing "the default origin is the exception class, never its message or data"
      (is (= (str (class (:exception final))) (:origin final))))
    (testing "observed failures keep first and last data"
      (is (= (:origin final) (:origin observed)))
      (is (pos? (:count observed)))
      (is (= {:x 11} (get-in observed [:last :data]))))
    (is (string? (get-in result [:failures 0 :reproduction-blob])))))

(deftest explicit-origins-separate-failures
  (let [result (h/run-test! (assoc opts :report-multiple-failures? true)
                            (fn [_]
                              (let [x (h/draw! (g/integer 0 100))]
                                (cond
                                  (> x 50) (throw (ex-info "a" {:hegel/origin "A" :x x}))
                                  (> x 20) (throw (ex-info "b" {:hegel/origin "B" :x x}))))))]
    (is (= [["A" 51] ["B" 21]]
           (mapv (juxt :origin #(:x (ex-data (:exception %)))) (:final result))))))

(deftest engine-nondeterminism-is-a-flaky-error-result-not-a-failure
  (let [calls (atom 0)
        result (h/run-test! (assoc opts :test-cases 1 :seed 17
                                   :suppress-health-checks [:large-initial-test-case])
                            (fn [_]
                              (h/draw! (g/integer 0 10))
                              (when (= 1 (swap! calls inc))
                                (throw (ex-info "transient" {:hegel/origin "transient"})))))]
    (is (= :error (:status result)))
    (is (true? (:flaky? result)))
    (is (empty? (:final result)))))

;; ---------------------------------------------------------------------------
;; Mid-test drawing

(deftest draws-can-depend-on-earlier-draws-and-shrink-together
  (let [result (h/run-test! opts
                            (fn [_]
                              (let [n (h/draw! (g/integer 1 12) "n")
                                    xs (vec (repeatedly n #(h/draw! (g/integer 0 100) "x")))]
                                (when (> (reduce + xs) 150)
                                  (throw (ex-info "sum" {:n n :xs xs}))))))
        {:keys [n xs]} (minimal-data result)]
    (is (= :failed (:status result)))
    (is (= n (count xs)) "the dependent count is preserved through shrinking")
    (is (= 2 n) "shrinks to the fewest elements that can exceed the sum")
    (is (every? #(<= 0 % 100) xs))
    (is (> (reduce + xs) 150))))

(deftest draw-rejects-non-generators-and-calls-outside-a-run
  (is (= :hegel.core/no-test-case (error-type #(h/draw! (g/integer 0 1)))))
  (let [e (caught #(h/run-test! opts (fn [_] (h/draw! 3))))]
    (is (= :hegel.core/invalid-generator (:type (ex-data e))))
    (is (true? (:hegel/usage-error? (ex-data e))))))

(deftest final-marks-diagnostic-replay
  (let [finals (atom [])]
    (h/run-test! opts (fn [_]
                        (let [x (h/draw! (g/integer 0 1000))]
                          (when (h/final?) (swap! finals conj x))
                          (when (>= x 500) (throw (ex-info "t" {}))))))
    ;; final? may be true more than once, during capture and confirmation; it is
    ;; not a promise that the value is the eventual minimum.
    (is (seq @finals))
    (is (every? #(>= % 500) @finals) "every capture pass is a failing case")
    (is (= 500 (peek @finals)) "the last capture is the minimal case")))

;; ---------------------------------------------------------------------------
;; target, events, observations

(deftest target-accepts-finite-scores-only-inside-a-run
  (let [result (h/run-test! (assoc opts :test-cases 20)
                            (fn [_] (h/target! (double (h/draw! (g/integer 0 100))) "x")
                              (h/target! 1 :keyword-label)))]
    (is (= :passed (:status result))))
  (is (= :hegel.core/no-test-case (error-type #(h/target! 1.0))))
  (testing "a non-finite score is a native error that escapes the run, not a failure"
    (let [e (caught #(h/run-test! (assoc opts :test-cases 3) (fn [_] (h/target! ##NaN "x"))))]
      (is (= :hegel.ffi/error (:type (ex-data e)))))))

(deftest events-and-observations-are-opt-in-result-data
  (let [property (fn [_]
                   (let [x (h/draw! (g/integer 0 100))]
                     (h/event! (if (even? x) "even" "odd"))
                     (h/event! "seen") (h/event! "seen")
                     (h/observe! x "x")))
        without (h/run-test! (assoc opts :test-cases 50) property)
        with (h/run-test! (assoc opts :test-cases 50 :observations? true) property)
        summary (get-in with [:observations :exploration])]
    (is (= :passed (:status without)))
    (is (not (contains? without :observations)))
    (is (= :exploration (get-in with [:observations :scope])))
    (is (= 50 (get-in summary [:cases :valid])))
    (is (= 50 (+ (get-in summary [:events "even" :valid] 0) (get-in summary [:events "odd" :valid] 0))))
    (is (= {:valid 50} (get-in summary [:events "seen"])) "repeated events count once per case")
    (is (= 50 (get-in summary [:numeric "x" :valid :count])))
    (is (= :hegel.core/no-test-case (error-type #(h/event! "outside"))))))

;; ---------------------------------------------------------------------------
;; Shrinking

(deftest integer-threshold-shrinks-to-its-boundary
  (let [result (h/run-test! opts (fn [_]
                                   (let [x (h/draw! (g/integer 0 1000))]
                                     (when (>= x 500) (throw (ex-info "t" {:x x}))))))]
    (is (= {:x 500} (minimal-data result)))))

(deftest dependent-bind-filter-pair-shrinks-to-five-five
  ;; Hegel-only qualification. Shrinking dependent choices to exactly [5 5] is
  ;; native Hegel behaviour; it is not evidence about test.check.
  (let [dependent (g/bind (fn [upper]
                            (g/filter (fn [[echo chosen]] (and (= echo upper) (odd? chosen)))
                                      (g/tuple (g/just upper) (g/integer 0 upper))))
                          (g/integer 1 12))
        result (h/run-test! (assoc opts :test-cases 200 :seed 1)
                            (fn [_]
                              (let [[_ chosen :as input] (h/draw! dependent)]
                                (when (>= chosen 5)
                                  (throw (ex-info "dependent" {:input input}))))))]
    (is (= {:input [5 5]} (minimal-data result)))))

;; ---------------------------------------------------------------------------
;; Replay

(def provenance
  {:hegel-sha "0123456789abcdef0123456789abcdef01234567"
   :libhegel-version version/libhegel-version
   :runtime {:host (host/runtime) :version "characterization" :os "c" :arch "c"}
   :property-id "characterization/threshold" :generator-revision "v1" :model-revision nil})

(defn- threshold [calls]
  (fn [_]
    (swap! calls inc)
    (let [x (h/draw! (g/integer 0 1000))]
      (when (>= x 500) (throw (ex-info "t" {:hegel/origin "threshold" :x x}))))))

(deftest replay-bundles-reproduce-without-generation
  (let [calls (atom 0)
        result (h/run-test! opts (threshold calls))
        exported (bundle/from-result provenance result)]
    (reset! calls 0)
    (with-redefs [hffi/run-start! (fn [& _] (throw (ex-info "must not generate" {})))]
      (let [replayed (h/replay-bundle! provenance exported (threshold calls))]
        (is (= :reproduced (:status replayed)))
        (is (= {:hegel/origin "threshold" :x 500}
               (ex-data (get-in replayed [:failures 0 :exception]))))
        (is (pos? @calls))))))

(deftest replay-bundles-for-another-property-are-refused-before-running
  (let [calls (atom 0)
        exported (bundle/from-result provenance (h/run-test! opts (threshold calls)))]
    (reset! calls 0)
    (doseq [[path value] [[[:property-id] "characterization/other"]
                          [[:generator-revision] "v2"]]]
      (let [replayed (h/replay-bundle! (assoc-in provenance path value) exported (threshold calls))]
        (is (= :incompatible (:status replayed)))
        (is (= [path] (mapv :path (:mismatches replayed))))))
    (is (zero? @calls))))
