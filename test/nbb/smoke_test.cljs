(ns smoke-test
  "jolt-hegel on nbb: libhegel through koffi, driven by the shared Clojure
  implementation. Run from this directory with `npm ci && npm test`."
  (:require [clojure.test :refer [deftest is testing run-tests]]
            [hegel.core :as h]
            [hegel.generator :as g]
            [hegel.host :as host]))

(def quiet {:database "" :verbosity :quiet})

(defn- run [opts f]
  (h/run-test! (merge quiet {:test-cases 200} opts) (fn [_] (f))))

(defn- minimal [result]
  (-> result :final first :exception ex-data))

(deftest runs-on-nbb
  (is (= :nbb (host/runtime))))

(deftest integers-shrink-to-the-boundary
  (let [result (run {} #(let [n (h/draw! (g/integer 0 1000))]
                          (when (>= n 10) (throw (ex-info "too big" {:n n})))))]
    (is (false? (:passed? result)))
    (is (= {:n 10} (minimal result)))))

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
                         (when (some (fn [c] (> (.charCodeAt c 0) 127)) s)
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

(let [{:keys [fail error]} (run-tests 'smoke-test)]
  (when (pos? (+ fail error))
    (set! (.-exitCode js/process) 1)))
