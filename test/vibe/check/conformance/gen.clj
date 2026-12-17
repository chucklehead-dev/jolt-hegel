(ns vibe.check.conformance.gen
  "Generator values for the conformance contract.

  A generator is a structural description: a vector whose head names the
  combinator. Each engine compiles descriptions into its own generators and may
  refuse one it cannot implement faithfully. Function-valued arguments (fmap,
  bind, such-that) are carried as-is; their shrinking and distribution are not
  portable, only their domain."
  (:refer-clojure :exclude [boolean vector set hash-map]))

(def heads
  "Every description head v0.1 knows, with the argument shape it needs."
  #{:integer :boolean :elements :just :tuple :vector :set :hash-map
    :fmap :bind :such-that :native})

(defn generator? [x] (and (vector? x) (contains? heads (first x))))

(defn integer [lo hi] [:integer lo hi])
(def boolean [:boolean])
(defn elements [values] [:elements (vec values)])
(defn just [value] [:just value])
(defn tuple [& gens] (into [:tuple] gens))
(defn vector
  ([g] (vector g {}))
  ([g opts] [:vector g (select-keys opts [:min-size :max-size])]))
(defn set
  ([g] (set g {}))
  ([g opts] [:set g (select-keys opts [:min-size :max-size])]))
(defn hash-map
  "Fixed keys, one generator per key."
  [m] [:hash-map m])
(defn fmap [f g] [:fmap f g])
(defn bind
  "Draw from g, then from the description returned by (f value)."
  [g f] [:bind g f])
(defn such-that [pred g] [:such-that pred g])
(defn native
  "An engine-specific generator. Only the engine with this id can compile it."
  [engine-id native-gen] [:native engine-id native-gen])

(defn unsupported!
  "Signal from a compiler that it cannot implement `description` faithfully."
  [engine-id description reason]
  (throw (ex-info (str "engine " engine-id " cannot compile " (first description))
                  {:type ::unsupported-generator
                   :engine engine-id
                   :generator description
                   :reason reason})))

(defn invalid!
  [description reason]
  (throw (ex-info (str "invalid generator description: " reason)
                  {:type ::invalid-generator :generator description :reason reason})))

(defn check-description!
  "Shallow structural validation shared by every compiler."
  [d]
  (when-not (generator? d) (invalid! d :unknown-head))
  (let [[head & args] d]
    (case head
      :integer (let [[lo hi] args]
                 (when-not (and (integer? lo) (integer? hi) (<= lo hi))
                   (invalid! d :integer-bounds)))
      (:vector :set) (let [{:keys [min-size max-size]} (second args)]
                       (when (and min-size max-size (> min-size max-size))
                         (invalid! d :size-bounds)))
      :elements (when (empty? (first args)) (invalid! d :empty-elements))
      nil))
  d)

(defn compile-with
  "Walk a description with an engine's leaf compilers. `compilers` maps a head
  to (fn [description compile-child] engine-generator)."
  [engine-id compilers description]
  (letfn [(walk [d]
            (check-description! d)
            (if-let [f (get compilers (first d))]
              (f d walk)
              (unsupported! engine-id d :no-compiler)))]
    (walk description)))

(defn structure
  "Description with functions and native generators replaced by placeholders, for
  fingerprints. Changing a function body does not change the structure: bump
  the property's :revision instead."
  [d]
  (cond
    (fn? d) :vibe.check/fn
    (and (vector? d) (= :native (first d))) [:native (second d) :vibe.check/native]
    (vector? d) (mapv structure d)
    (map? d) (into {} (map (fn [[k v]] [k (structure v)])) d)
    :else d))
