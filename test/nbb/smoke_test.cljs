(ns smoke-test
  "jolt-hegel on JavaScript: libhegel through koffi, driven by the shared
  Clojure implementation. test_runner.cljs runs these tests on nbb (here,
  `npm ci && npm test`) and compiled by shadow-cljs (see test/shadow)."
  (:require [clojure.test :as t :refer [deftest is testing]]
            [hegel.check :as check]
            [hegel.check.clojure-test :refer [defspec]]
            [hegel.check.generators :as tgen]
            [hegel.check.properties :as prop]
            [hegel.check.results :as results]
            [hegel.core :as h]
            [hegel.ffi :as hffi]
            [hegel.ffi.koffi :as koffi-backend]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.internal.portable-data :as portable-data]
            [hegel.replay-bundle :as replay-bundle]
            [hegel.version :as version]))

(def quiet {:database "" :verbosity :quiet})

(defn- run [opts f]
  (h/run-test! (merge quiet {:test-cases 200} opts) (fn [_] (f))))

(defn- minimal [result]
  (-> result :final first :exception ex-data))

(deftest runs-on-a-javascript-host
  ;; :nbb when interpreted, :cljs when compiled.
  (is (contains? #{:nbb :cljs} (host/runtime))))

(deftest integers-shrink-to-the-boundary
  (let [result (run {} #(let [n (h/draw! (g/integer 0 1000))]
                          (when (>= n 10) (throw (ex-info "too big" {:n n})))))]
    (is (false? (:passed? result)))
    (is (= {:n 10} (minimal result)))))

(def ^:private int64-min -9223372036854775808)
(def ^:private int64-max 9223372036854775807)

(deftest default-and-one-sided-integer-ranges
  ;; INT64_MAX has no exact double. It must still cross the ABI as INT64_MAX,
  ;; never wrap to INT64_MIN, or default ranges collapse to one value.
  (testing "the default range spans both signs"
    (let [values (h/sample 100 (g/integer))]
      (is (< 10 (count (distinct values))))
      (is (some neg? values))
      (is (some pos? values))))
  (testing "a minimum alone keeps the upper bound at INT64_MAX"
    (let [values (h/sample 100 (g/integer {:min 0}))]
      (is (every? #(<= 0 %) values))
      (is (< 10 (count (distinct values))))))
  (testing "a maximum alone keeps the lower bound at INT64_MIN"
    (let [values (h/sample 100 (g/integer {:max 0}))]
      (is (every? #(<= % 0) values))
      (is (< 10 (count (distinct values))))))
  (testing "explicit full bounds"
    (is (< 10 (count (distinct (h/sample 100 (g/integer int64-min int64-max)))))))
  (testing "a property over the default range is falsified, not vacuous"
    (let [result (run {} #(let [n (h/draw! (g/integer))]
                            (when (> n 1000) (throw (ex-info "big" {:n n})))))]
      (is (false? (:passed? result)))
      (is (= {:n 1001} (minimal result)))))
  (testing "one-sided ranges shrink toward their bound"
    (is (= {:n 5} (minimal (run {} #(let [n (h/draw! (g/integer {:min 5}))]
                                      (throw (ex-info "any" {:n n})))))))
    (is (= {:n -5} (minimal (run {} #(let [n (h/draw! (g/integer {:max -5}))]
                                       (throw (ex-info "any" {:n n})))))))))

(deftest unbounded-collection-sizes
  ;; UINT64_MAX ("no maximum") also has no exact double.
  (let [values (h/sample 50 (g/vector (g/boolean)))]
    (is (every? vector? values))
    (is (some seq values))))

(deftest fprn-prints-during-diagnostic-passes
  ;; Compiled ClojureScript has no *err*: there fprn's expansion must not name
  ;; it (test/shadow fails the build on the warning that would give).
  (let [result (run {:test-cases 50}
                    #(let [x (h/draw! (g/integer 0 100))]
                       (h/fprn :x x)
                       (when (> x 10) (throw (ex-info "big" {:x x})))))]
    (is (false? (:passed? result)))
    (is (= {:x 11} (minimal result)))))

(deftest passing-properties-pass
  (is (:passed? (run {} #(let [v (h/draw! (g/vector {:max-size 20} (g/integer -5 5)))]
                           (when-not (= v (vec (reverse (reverse v))))
                             (throw (ex-info "reverse" {:v v}))))))))

(deftest strings-round-trip-utf-8
  (testing "text crosses the boundary as UTF-8 and stays valid"
    (is (:passed? (run {} #(let [s (h/draw! (g/string {:max-size 30}))]
                             (when-not (string? s) (throw (ex-info "not a string" {:s s}))))))))
  (testing "a non-ASCII counterexample shrinks"
    (let [result (run {:test-cases 500}
                      #(let [s (h/draw! (g/string {:max-size 10}))]
                         (when (some (fn [^string c] (> (.charCodeAt c 0) 127)) s)
                           (throw (ex-info "non-ascii" {:s s})))))]
      (is (false? (:passed? result)))
      (is (= 1 (count (:s (minimal result))))))))

(deftest structured-generators
  (let [user (g/hmap {:id (g/uuid)
                      :name (g/string {:max-size 10})
                      :admin? (g/boolean)
                      :score (g/double {:min 0.0 :max 1.0})
                      :role (g/sampled-from [:reader :author :admin])
                      :tag (g/one-of [(g/just :none) (g/integer 0 3)])})
        seen (atom [])]
    (is (:passed? (run {:test-cases 50} #(swap! seen conj (h/draw! user)))))
    (is (every? (fn [u] (and (string? (:id u)) (boolean? (:admin? u))
                             (<= 0.0 (:score u) 1.0)
                             (#{:reader :author :admin} (:role u))))
                @seen))))

(deftest dependent-draws-with-let
  (let [result (run {} #(g/let [size (g/integer 1 8)
                                v (g/vector {:size size} (g/octet))]
                          (when-not (= size (count v))
                            (throw (ex-info "size" {:size size :v v})))))]
    (is (:passed? result))))

(deftest assumptions-discard
  (is (:passed? (run {} #(let [n (h/draw! (g/integer 0 100))]
                           (h/assume! (even? n))
                           (when (odd? n) (throw (ex-info "odd" {:n n}))))))))

(deftest dates-cross-by-value-structs
  (is (:passed? (run {:test-cases 50}
                     #(let [d (h/draw! (g/date))]
                        (when-not (some? d) (throw (ex-info "date" {}))))))))

(deftest sample-returns-values
  (let [values (h/sample 5 (g/integer 0 9))]
    (is (= 5 (count values)))
    (is (every? #(<= 0 % 9) values))))

(def addition-commutes
  (prop/for-all [a tgen/small-integer
                 b tgen/small-integer]
    (= (+ a b) (+ b a))))

(defspec addition-spec 50 addition-commutes)

(deftest test-check-facade
  (testing "quick-check passes a law"
    (let [result (check/quick-check 50 addition-commutes :seed 42)]
      (is (true? (:pass? result)))
      (is (= 42 (:seed result)))))
  (testing "quick-check shrinks a counterexample"
    (let [result (check/quick-check 200 (prop/for-all [n (tgen/choose 0 1000)] (< n 10))
                                    :seed 7)]
      (is (false? (:pass? result)))
      (is (= [10] (get-in result [:shrunk :smallest])))))
  (testing "JavaScript primitives are results"
    (is (true? (results/pass? true)))
    (is (false? (results/pass? false)))
    (is (true? (results/pass? 1)))
    (is (false? (results/pass? nil))))
  (testing "defspec is callable and returns a compatibility result"
    (is (true? (:pass? (addition-spec 10 :seed 1))))))

(defn- later ^js [value]
  (js/Promise. (fn [resolve] (js/setTimeout #(resolve value) 0))))

(def ^:private async-opts (merge quiet {:test-cases 100 :seed 3}))

(deftest run-test-async-awaits-each-case
  (t/async done
    (-> (h/run-test-async! async-opts
                           (fn [_]
                             (let [x (h/draw! (g/integer 0 1000))]
                               (.then (later x)
                                      (fn [x]
                                        ;; Draws work after an await.
                                        (let [y (h/draw! (g/integer 0 10))]
                                          (when (>= (+ x y) 500)
                                            (throw (ex-info "too big" {:x x :y y})))
                                          true))))))
        (.then (fn [result]
                 (testing "a rejection fails the case and shrinks"
                   (is (= :failed (:status result)))
                   (is (= {:x 490 :y 10} (minimal result))))
                 (h/run-test-async! async-opts
                                    (fn [_]
                                      (.then (later (h/draw! (g/integer 0 9)))
                                             (fn [x] (h/assume! (even? x)) true))))))
        (.then (fn [result]
                 (testing "assume! after an await rejects the case"
                   (is (= :passed (:status result)))
                   (is (= 100 (:valid-test-cases result)))
                   (is (pos? (:invalid-test-cases result))))
                 (h/run-test-async! async-opts (fn [_] (< (h/draw! (g/integer 0 10)) 11)))))
        (.then (fn [result]
                 (testing "a case function that returns a plain value runs as in run-test!"
                   (is (= :passed (:status result))))
                 (testing "runs may overlap: each case sees only its own test case"
                   (js/Promise.all
                    #js [(h/run-test-async! async-opts (fn [_] (later (h/draw! (g/integer 0 3)))))
                         (h/run-test-async! async-opts (fn [_] (later (h/draw! (g/integer 0 3)))))]))))
        (.then (fn [results]
                 (is (= [:passed :passed] (mapv :status results)))
                 (h/run-test-async! (assoc async-opts :engine-observability {:record-fn identity})
                                    (fn [_] true))))
        (.then (fn [_] (is false "an observability record-fn is refused"))
               (fn [e] (is (= ::h/invalid-option (:type (ex-data e))))))
        (.catch (fn [e] (is (nil? e))))
        (.then done))))

(deftest run-test-async-binds-the-stateful-step-count-before-the-first-await
  (t/async done
    (let [seen (atom #{})]
      (-> (h/run-test-async! (assoc async-opts :test-cases 5 :stateful-step-count 7)
                             (fn [_]
                               (swap! seen conj hffi/*stateful-step-count*)
                               (later true)))
          (.then (fn [result]
                   (is (= :passed (:status result)))
                   (is (= #{7} @seen))))
          (.catch (fn [e] (is (nil? e))))
          (.then done)))))

(deftest run-test-async-nests-and-isolates-its-test-case
  (t/async done
    (let [ambient (atom [])
          probe (fn []
                  (swap! ambient conj
                         (try (h/draw! (g/integer 0 3)) :drew
                              (catch :default e (:type (ex-data e))))))
          pause (fn [ms] (js/Promise. (fn [resolve] (js/setTimeout resolve ms))))]
      ;; A timer that no case started fires while the first case awaits.
      (js/setTimeout probe 5)
      (-> (h/run-test-async!
           (assoc async-opts :test-cases 3)
           (fn [_]
             (let [outer (h/draw! (g/integer 0 3))]
               (-> (pause 20)
                   (.then (fn [_]
                            (h/run-test-async! (assoc async-opts :test-cases 2)
                                               (fn [_] (later (h/draw! (g/integer 0 3)))))))
                   (.then (fn [inner]
                            (when-not (= :passed (:status inner))
                              (throw (ex-info "inner run did not pass" {:inner (:status inner)})))
                            ;; The outer case's test case is still current.
                            (<= 0 (+ outer (h/draw! (g/integer 0 3))))))))))
          (.then (fn [result]
                   (testing "a run nested in a case completes instead of deadlocking"
                     (is (= :passed (:status result))))
                   (later nil)))
          (.then (fn [_]
                   (testing "code outside every case cannot draw from a run in flight"
                     (is (seq @ambient))
                     (is (every? #{::h/no-test-case} @ambient)))))
          (.catch (fn [e] (is (nil? e))))
          (.then done)))))

;; Async tests finish after run-tests returns, so take the verdict from the
;; summary cljs.test reports at the end of the whole run.
(deftest work-a-case-leaves-behind-cannot-reach-its-test-case
  (t/async done
    (let [late (atom nil)
          pause (fn [ms] (js/Promise. (fn [resolve] (js/setTimeout resolve ms))))]
      (-> (h/run-test-async!
           (assoc async-opts :test-cases 1)
           (fn [_]
             ;; Started by the case, but fires after the case has settled and
             ;; its handle has been freed.
             (js/setTimeout #(reset! late (try (h/draw! (g/integer 0 3)) :drew
                                               (catch :default e (:type (ex-data e)))))
                            10)
             true))
          (.then (fn [result]
                   (is (= :passed (:status result)))
                   (pause 30)))
          (.then (fn [_] (is (= ::h/no-test-case @late))))
          (.catch (fn [e] (is (nil? e))))
          (.then done)))))

(deftest a-microtask-queued-by-a-synchronous-case-cannot-draw
  ;; A case that returns a plain value has ended when it returns, even though
  ;; the run only learns that through a promise.
  (t/async done
    (let [late (atom [])]
      (-> (h/run-test-async!
           (assoc async-opts :test-cases 3)
           (fn [_]
             (js/queueMicrotask
              #(swap! late conj (try (h/draw! (g/integer 0 3)) :drew
                                     (catch :default e (:type (ex-data e))))))
             true))
          (.then (fn [result]
                   (is (= :passed (:status result)))
                   (is (seq @late))
                   (is (every? #{::h/no-test-case} @late))))
          (.catch (fn [e] (is (nil? e))))
          (.then done)))))

(deftest without-async-local-storage-a-second-run-is-refused
  ;; Browsers lack AsyncLocalStorage; simulate that host by hiding it.
  (t/async done
    (let [als @#'h/async-local
          ;; set! a private var: nbb and compiled ClojureScript both allow it.
          hide! (fn [v] (set! h/async-local v))
          restore (fn [] (hide! als))
          o (assoc async-opts :test-cases 3)
          refused (atom [])]
      (hide! nil)
      (-> (h/run-test-async!
           o
           (fn [_]
             (h/draw! (g/integer 0 3))
             (.then (h/run-test-async! o (fn [_] true))
                    (fn [_] (throw (ex-info "a nested run ran" {})))
                    (fn [e]
                      (swap! refused conj (:type (ex-data e)))
                      ;; The case still has its test case after the refusal.
                      (h/draw! (g/integer 0 3))))))
          (.then (fn [result]
                   (testing "a nested run is refused at once instead of deadlocking"
                     (is (= :passed (:status result)))
                     (is (seq @refused))
                     (is (every? #{::h/concurrent-async-run} @refused)))
                   (js/Promise.all
                    #js [(h/run-test-async! o (fn [_] true))
                         (.catch (h/run-test-async! o (fn [_] true)) (fn [e] (:type (ex-data e))))])))
          (.then (fn [results]
                   (testing "so is an overlapping run"
                     (is (= :passed (:status (aget results 0))))
                     (is (= ::h/concurrent-async-run (aget results 1))))
                   (h/run-test-async! o (fn [_] true))))
          (.then (fn [result]
                   (testing "a run after the others settle proceeds"
                     (is (= :passed (:status result))))))
          (.catch (fn [e] (is (nil? e))))
          (.then (fn [_] (restore) (done)))))))

(deftest portable-data-and-replay-bundle-uint64-bounds
  (is (= 4 (portable-data/text-size "a😀b")))
  (is (= 3 (portable-data/text-size "aλb")))
  (let [invalid-called (atom nil)
        invalid! (fn [_path reason]
                   (reset! invalid-called reason)
                   (throw (ex-info "invalid" {:reason reason})))
        bundle {:format :hegel/replay-bundle
                :schema-version 1
                :provenance {:hegel-sha "0123456789abcdef0123456789abcdef01234567"
                             :libhegel-version "0.53.10"
                             :runtime {:host :nbb :version "1.6.215" :os "linux" :arch "amd64"}
                             :property-id "test/uint64"
                             :generator-revision "1"
                             :model-revision nil}
                :seed "18446744073709551615"
                :options {}
                :failures [{:origin "o" :reproduction-blob "blob"}]}]
    (is (some? (replay-bundle/validate! bundle)))
    (is (= :canonical-unsigned64-seed-required
           (try (replay-bundle/validate! (assoc bundle :seed "18446744073709551616"))
                nil
                (catch :default e (:reason (ex-data e))))))
    (is (= 42 (portable-data/validate! 42 replay-bundle/limits invalid!)))
    ;; Finite JS Numbers >= 2^64 remain valid finite doubles in EDN, while BigInt
    ;; values outside the portable scalar set are rejected.
    (is (= 1e20 (portable-data/validate! 1e20 replay-bundle/limits invalid!)))
    (is (= :opaque-value
           (try (portable-data/validate! (js/BigInt "18446744073709551616")
                                         replay-bundle/limits invalid!)
                nil
                (catch :default e (:reason (ex-data e))))))
    (is (= :opaque-value @invalid-called))
    ;; Non-finite floats must not silently clamp to INT64/UINT64 bounds in koffi.
    (is (= :hegel.ffi.koffi/invalid-integer
           (try (#'koffi-backend/to-unsigned-64 ##Inf)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= :hegel.ffi.koffi/invalid-integer
           (try (#'koffi-backend/to-unsigned-64 ##-Inf)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= :hegel.ffi.koffi/invalid-integer
           (try (#'koffi-backend/to-unsigned-64 ##NaN)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= :hegel.ffi.koffi/invalid-integer
           (try (#'koffi-backend/to-signed-64 ##Inf)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= :hegel.ffi.koffi/invalid-integer
           (try (#'koffi-backend/to-signed-64 ##-Inf)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= :hegel.ffi.koffi/invalid-integer
           (try (#'koffi-backend/to-signed-64 ##NaN)
                nil
                (catch :default e (:type (ex-data e))))))
    ;; Replay option integer domains reject rounded 2^64 and 2^63 bounds.
    (is (= :integer-out-of-range
           (try (replay-bundle/validate! (assoc-in bundle [:options :test-cases] (js/Math.pow 2 64)))
                nil
                (catch :default e (:reason (ex-data e))))))
    (is (= :integer-out-of-range
           (try (replay-bundle/validate! (assoc-in bundle [:options :stateful-step-count] (js/Math.pow 2 63)))
                nil
                (catch :default e (:reason (ex-data e))))))
    (is (= ::h/invalid-option
           (try (h/run-test! (assoc quiet :test-cases (js/Math.pow 2 64)) (fn [_] true))
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= ::h/invalid-option
           (try (h/run-test! (assoc quiet :stateful-step-count (js/Math.pow 2 63)) (fn [_] true))
                nil
                (catch :default e (:type (ex-data e))))))))

(deftest koffi-by-value-return-checks-arity-before-calling-native
  (let [calls (atom 0)
        fake-lib #js {:func (fn [_sym _ret _args]
                              (fn [& _] (swap! calls inc) :native-result))}
        descriptor {:types {:pair {:kind :struct :fields [{:name :a :type :c/int32}]}}}
        function {:symbol "fake_by_val"
                  :args [:c/int32 :c/int32]
                  :return [:by-value :pair]}
        binding-fn (#'koffi-backend/make-binding fake-lib function descriptor)]
    (is (= ::koffi-backend/wrong-arity
           (try (binding-fn #js {} 1)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (= ::koffi-backend/wrong-arity
           (try (binding-fn #js {} 1 2 3)
                nil
                (catch :default e (:type (ex-data e))))))
    (is (zero? @calls))))

(deftest seed-bounds-are-consistent-across-run-async-and-replay
  (let [max-safe 9007199254740991
        first-unsafe 9007199254740992
        provenance {:hegel-sha "0123456789abcdef0123456789abcdef01234567"
                    :libhegel-version version/libhegel-version
                    :runtime {:host (host/runtime) :version "node" :os "linux" :arch "amd64"}
                    :property-id "smoke/seed-bounds"
                    :generator-revision "1"
                    :model-revision nil}
        failing (fn [_]
                  (let [x (h/draw! (g/integer 0 100))]
                    (when (>= x 10) (throw (ex-info "big" {:x x})))))]
    (testing "2^53 - 1 executes and replays identically"
      (let [result (h/run-test! (merge quiet {:test-cases 200 :seed max-safe}) failing)
            bundle (replay-bundle/from-result provenance result)
            replayed (h/replay-bundle! provenance bundle failing)]
        (is (= :failed (:status result)))
        (is (= (str max-safe) (:seed result)))
        (is (= :reproduced (:status replayed)))))
    (testing "2^53 is rejected by run-test! and run-test-async!"
      (is (= ::h/invalid-option
             (try (h/run-test! (merge quiet {:test-cases 1 :seed first-unsafe}) (fn [_] true))
                  nil
                  (catch :default e (:type (ex-data e))))))
      (is (= ::h/invalid-option
             (try (h/replay-bundle!
                   provenance
                   {:format :hegel/replay-bundle
                    :schema-version 1
                    :provenance provenance
                    :seed "9007199254740993"
                    :options {}
                    :failures [{:origin "o" :reproduction-blob "blob"}]}
                   (fn [_] true))
                  nil
                  (catch :default e (:type (ex-data e))))))))
  (t/async done
    (-> (h/run-test-async! (merge quiet {:test-cases 1 :seed 9007199254740992}) (fn [_] true))
        (.then (fn [_] (is false "run-test-async! must reject seed 2^53"))
               (fn [e] (is (= ::h/invalid-option (:type (ex-data e))))))
        (.catch (fn [e] (is (nil? e))))
        (.then done))))

(defn- with-hegel-seed [value f]
  (let [env (.-env js/process)
        had? (js/Object.prototype.hasOwnProperty.call env "HEGEL_SEED")
        orig (aget env "HEGEL_SEED")]
    (if (some? value)
      (aset env "HEGEL_SEED" value)
      (js-delete env "HEGEL_SEED"))
    (try (f)
         (finally
           (if had?
             (aset env "HEGEL_SEED" orig)
             (js-delete env "HEGEL_SEED"))))))

(deftest inherited-seed-bounds-from-env-and-settings
  (let [provenance {:hegel-sha "0123456789abcdef0123456789abcdef01234567"
                    :libhegel-version version/libhegel-version
                    :runtime {:host (host/runtime) :version "node" :os "linux" :arch "amd64"}
                    :property-id "smoke/inherited-seed-bounds"
                    :generator-revision "1"
                    :model-revision nil}
        failing (fn [_]
                  (let [x (h/draw! (g/integer 0 100))]
                    (when (>= x 10) (throw (ex-info "big" {:x x})))))]
    (testing "HEGEL_SEED=2^53-1 executes and replays identically"
      (with-hegel-seed "9007199254740991"
        (fn []
          (let [result (h/run-test! (merge quiet {:test-cases 200}) failing)
                bundle (replay-bundle/from-result provenance result)
                replayed (h/replay-bundle! provenance bundle failing)]
            (is (= :failed (:status result)))
            (is (= "9007199254740991" (:seed result)))
            (is (= :reproduced (:status replayed)))))))
    (testing "HEGEL_SEED=2^53+1 throws before property execution"
      (let [calls (atom 0)]
        (with-hegel-seed "9007199254740993"
          (fn []
            (is (= ::h/invalid-option
                   (try (h/run-test! (merge quiet {:test-cases 1})
                                     (fn [_] (swap! calls inc) true))
                        nil
                        (catch :default e (:type (ex-data e))))))
            (is (zero? @calls))))))
    (testing "explicit safe :seed overrides unsafe HEGEL_SEED"
      (with-hegel-seed "9007199254740993"
        (fn []
          (let [result (h/run-test! (merge quiet {:test-cases 1 :seed 42}) (fn [_] true))]
            (is (= :passed (:status result)))
            (is (= "42" (:seed result)))))))
    (testing "unsafe seed returned by native settings is rejected unless overridden"
      (let [calls (atom 0)]
        (with-redefs [hffi/settings-seed! (constantly 9007199254740992)]
          (is (= ::h/invalid-option
                 (try (h/run-test! (merge quiet {:test-cases 1})
                                   (fn [_] (swap! calls inc) true))
                      nil
                      (catch :default e (:type (ex-data e))))))
          (is (zero? @calls))
          (is (= "42" (:seed (h/run-test! (merge quiet {:test-cases 1 :seed 42})
                                          (fn [_] true)))))))))
  (let [env (.-env js/process)
        had? (js/Object.prototype.hasOwnProperty.call env "HEGEL_SEED")
        orig (aget env "HEGEL_SEED")
        restore! (fn []
                   (if had?
                     (aset env "HEGEL_SEED" orig)
                     (js-delete env "HEGEL_SEED")))
        calls (atom 0)]
    (aset env "HEGEL_SEED" "9007199254740993")
    (t/async done
      (-> (h/run-test-async! (merge quiet {:test-cases 1}) (fn [_] (swap! calls inc) true))
          (.then (fn [_] (is false "run-test-async! must reject unsafe HEGEL_SEED"))
                 (fn [e]
                   (is (= ::h/invalid-option (:type (ex-data e))))
                   (is (zero? @calls))))
          (.catch (fn [e] (is (nil? e))))
          (.then (fn [_] (restore!) (done)))))))
