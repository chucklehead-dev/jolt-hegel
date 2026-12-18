(ns hegel.check.generators
  "A source-compatible subset of `clojure.test.check.generators` backed by
  native Hegel generators.

  Values from this namespace are Hegel generators, not test.check `Generator`
  records.  The familiar names and argument order make application-owned
  generator libraries easier to port; generation, shrinking, replay, size and
  retry semantics remain Hegel's."
  (:refer-clojure :exclude [boolean char hash-map int keyword let list map
                            not-empty return set string symbol vector])
  #?(:cljs (:require-macros [hegel.check.generators]))
  (:require [hegel.core :as h]
            [hegel.generator :as g]))

(defn- unsupported! [operation message data]
  (throw (ex-info message
                  (merge {:type ::unsupported
                          :hegel/usage-error? true
                          :operation operation}
                         data))))

(defn generator?
  "True for native Hegel generators. This does not recognize test.check
  Generator records."
  [value]
  (g/generator? value))

(defn return [value]
  (g/just value))

(defn choose [lower upper]
  (g/integer lower upper))

(def boolean (g/boolean))

;; test.check's size parameter has no direct Hegel equivalent. These bounded
;; defaults preserve the useful domains while making that difference explicit.
(def small-integer (g/integer -100 100))
(def int small-integer)
(def nat (g/integer 0 100))
(def ^{:deprecated "0.10.0"} pos-int nat)
(def ^{:deprecated "0.10.0"} neg-int (g/fmap - nat))
(def ^{:deprecated "0.10.0"} s-pos-int (g/fmap inc nat))
(def ^{:deprecated "0.10.0"} s-neg-int (g/fmap (comp dec -) nat))
(def large-integer (g/integer))

;; test.check 1.1.x bounds `char` to code points 0..255. Hegel represents a
;; generated scalar as a one-code-point string, so expose its first character.
(def char (g/fmap first (g/character {:min-codepoint 0 :max-codepoint 255})))

(defn large-integer*
  [{:keys [min max] :as opts}]
  (when-let [unknown (seq (remove #{:min :max} (keys opts)))]
    (unsupported! :large-integer*
                  "large-integer* received unsupported options"
                  {:options (vec unknown)}))
  (g/integer (or min -9223372036854775808N)
             (or max 9223372036854775807)))

(def string (g/string))
(def string-ascii (g/string {:max-codepoint 127}))
(def string-alphanumeric
  (g/string {:alphabet
             "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"}))

(def ^:private symbol-initial
  "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ*+!-_?.")
(def ^:private symbol-rest
  "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789*+!-_?.")
(def ^:private symbol-token
  (g/bind (fn [initial]
            (g/fmap #(str initial %)
                    (g/string {:alphabet symbol-rest :max-size 11})))
          (g/character {:alphabet symbol-initial})))

(def keyword
  "Generate bounded, readable keywords without namespaces. The lexical domain
  follows test.check; length uses a fixed Hegel bound rather than its size
  ramp."
  (g/fmap clojure.core/keyword symbol-token))

(def keyword-ns
  "Generate bounded, readable namespaced keywords."
  (g/fmap (fn [[namespace name]] (clojure.core/keyword namespace name))
          (g/tuple symbol-token symbol-token)))

(defn elements [values]
  (g/sampled-from values))

(defn fmap [f generator]
  (g/fmap f generator))

(defn bind [generator f]
  (g/bind f generator))

(defn one-of [generators]
  (g/one-of generators))

(defn- weighted-index [pairs draw]
  (loop [index 0
         remaining draw
         [[weight] & more] pairs]
    (if (< remaining weight)
      index
      (recur (inc index) (- remaining weight) more))))

(defn frequency
  "Choose among `[positive-integer-weight generator]` pairs.

  The resulting domain and weights match test.check. Shrink order is native
  Hegel's and is not test.check rose-tree order."
  [pairs]
  (clojure.core/let [declared (vec pairs)
        valid? (every? (fn [pair]
                         (and (sequential? pair)
                              (= 2 (count pair))
                              (clojure.core/let [[weight generator] pair]
                                (and (integer? weight)
                                     (not (neg? weight))
                                     (generator? generator)))))
                       declared)
        pairs (if valid?
                (vec (filter (comp pos? first) declared))
                [])]
    (when-not (and valid? (seq pairs))
      (unsupported! :frequency
                    "frequency requires non-negative integer weights, at least one positive weight, and Hegel generators"
                    {:pairs declared}))
    (clojure.core/let [total (reduce + (clojure.core/map first pairs))]
      (g/bind (fn [draw]
                (second (nth pairs (weighted-index pairs draw))))
              (g/integer 0 (dec total))))))

(def symbol
  "Generate bounded, readable symbols without namespaces, including `/`."
  (frequency [[100 (g/fmap clojure.core/symbol symbol-token)]
              [1 (return '/)]]))

(def symbol-ns
  "Generate bounded, readable namespaced symbols."
  (g/fmap (fn [[namespace name]] (clojure.core/symbol namespace name))
          (g/tuple symbol-token symbol-token)))

(defn tuple [& generators]
  (apply g/tuple generators))

(defn vector
  ([generator]
   (g/vector generator))
  ([generator num-elements]
   (g/vector {:size num-elements} generator))
  ([generator min-elements max-elements]
   (g/vector {:min-size min-elements :max-size max-elements} generator)))

(defn list [generator]
  (g/list generator))

(defn- collection-options [operation opts]
  (clojure.core/let [allowed #{:num-elements :min-elements :max-elements
                               :max-tries :ex-fn}
        unknown (seq (remove allowed (keys opts)))
        unsupported (seq (filter #(contains? opts %) [:max-tries :ex-fn]))]
    (when unknown
      (unsupported! operation
                    "collection generator received unsupported options"
                    {:options (vec unknown)}))
    (when unsupported
      (unsupported! operation
                    "test.check retry customization is not supported; Hegel owns collection retries"
                    {:options (vec unsupported)}))
    (cond-> {}
      (contains? opts :num-elements) (assoc :size (:num-elements opts))
      (contains? opts :min-elements) (assoc :min-size (:min-elements opts))
      (contains? opts :max-elements) (assoc :max-size (:max-elements opts)))))

(defn vector-distinct
  ([generator]
   (g/vector {:unique? true} generator))
  ([generator opts]
   (g/vector (assoc (collection-options :vector-distinct opts) :unique? true)
             generator)))

(defn set
  ([generator]
   (g/set generator))
  ([generator opts]
   (g/set (collection-options :set opts) generator)))

(defn map
  ([key-generator value-generator]
   (g/map key-generator value-generator))
  ([key-generator value-generator opts]
   (g/map (collection-options :map opts) key-generator value-generator)))

(defn hash-map [& key-generators]
  (when-not (even? (count key-generators))
    (unsupported! :hash-map
                  "hash-map requires key/generator pairs"
                  {:argument-count (count key-generators)}))
  (g/hmap (apply clojure.core/hash-map key-generators)))

(defn such-that
  ([pred generator]
   (g/filter pred generator))
  ([_pred _generator max-tries-or-options]
   (unsupported! :such-that
                 "custom such-that retry counts are test.check-specific; use Hegel filtering and assumptions"
                 {:retry-options max-tries-or-options})))

(defn not-empty [generator]
  (g/filter clojure.core/not-empty generator))

(defn sample
  "Generate values for interactive inspection using Hegel's native engine."
  ([generator]
   (sample generator 10))
  ([generator num-samples]
   (if (zero? num-samples)
     []
     (clojure.core/let [values (h/sample num-samples generator)]
       ;; Hegel may stop after exhausting a tiny domain (for example `just`),
       ;; while test.check's helper always returns the requested count.
       (vec (take num-samples (cycle values)))))))

(defn generate
  "Generate one value using Hegel's native engine.

  test.check's size and seed overloads are intentionally rejected: Hegel's
  exploration and replay model cannot preserve their meaning."
  ([generator]
   (first (h/sample 1 generator)))
  ([_generator size]
   (unsupported! :generate
                 "test.check's explicit size is not supported; use bounded Hegel generators"
                 {:size size}))
  ([_generator size seed]
   (unsupported! :generate
                 "test.check's explicit size and RNG seed are not supported; use Hegel replay options"
                 {:size size :seed seed})))

(defn recursive-gen
  "Build a recursive Hegel generator from test.check-style arguments.
  `container-generator` receives the recursive child generator."
  [container-generator scalar-generator]
  (g/recursive scalar-generator container-generator))

(defmacro let
  "Build a native Hegel generator with test.check `gen/let` syntax. The body
  may be an ordinary value or another Hegel generator."
  [bindings & body]
  (when-not (vector? bindings)
    (throw (ex-info
            "First arg to hegel.check.generators/let must be a vector"
            {:type ::invalid-bindings})))
  (when-not (even? (count bindings))
    (throw (ex-info
            "hegel.check.generators/let requires an even binding vector"
            {:type ::invalid-bindings})))
  (if (empty? bindings)
    `(clojure.core/let [value# (do ~@body)]
       (if (hegel.check.generators/generator? value#)
         value#
         (hegel.check.generators/return value#)))
    (clojure.core/let [[binding generator & remaining] bindings]
      `(hegel.check.generators/bind
        ~generator
        (fn [~binding]
          (hegel.check.generators/let [~@remaining] ~@body))))))
