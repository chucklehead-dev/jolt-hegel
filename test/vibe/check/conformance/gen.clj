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

(def ^:private size-option-keys #{:min-size :max-size})

(defn- size-options! [d opts]
  (when-not (map? opts) (invalid! d :size-options-map-required))
  (when-let [unknown (seq (remove size-option-keys (keys opts)))]
    (invalid! d {:unknown-options (vec unknown)}))
  (doseq [k size-option-keys :when (contains? opts k)]
    (let [v (get opts k)]
      (when-not (and (integer? v) (not (neg? v))) (invalid! d {:option k :non-negative-integer-required v}))))
  (let [{:keys [min-size max-size]} opts]
    (when (and min-size max-size (> min-size max-size))
      (invalid! d :size-bounds))))

(defn- arity! [d n]
  (when-not (= n (count (rest d))) (invalid! d {:arity-required n})))

(defn check-node!
  "Validate one description node's own arguments, not its children. Children
  are validated when the walk reaches them."
  [d]
  (when-not (generator? d) (invalid! d :unknown-head))
  (let [[head & args] d]
    (case head
      :integer (do (arity! d 2)
                   (let [[lo hi] args]
                     (when-not (and (integer? lo) (integer? hi) (<= lo hi))
                       (invalid! d :integer-bounds))))
      :boolean (arity! d 0)
      :elements (do (arity! d 1)
                    (when-not (and (sequential? (first args)) (seq (first args)))
                      (invalid! d :non-empty-elements-required)))
      :just (arity! d 1)
      :tuple nil
      (:vector :set) (do (arity! d 2) (size-options! d (second args)))
      :hash-map (do (arity! d 1)
                    (when-not (map? (first args)) (invalid! d :map-of-generators-required)))
      (:fmap :such-that) (do (arity! d 2)
                             (when-not (fn? (first args)) (invalid! d :function-required)))
      :bind (do (arity! d 2)
                (when-not (fn? (second args)) (invalid! d :function-required)))
      :native (do (arity! d 2)
                  (when-not (keyword? (first args)) (invalid! d :engine-id-required)))))
  d)

(defn children
  "The child descriptions of a node that are known before generation."
  [[head & args]]
  (case head
    :tuple args
    (:vector :set) [(first args)]
    :hash-map (vals (first args))
    (:fmap :such-that) [(second args)]
    :bind [(first args)]
    []))

(defn check-description!
  "Validate a whole description tree. A bind result is only known during
  generation; compile-with validates it when it is produced."
  [d]
  (check-node! d)
  (doseq [child (children d)] (check-description! child))
  d)

(defn invalid-generator? [e] (= ::invalid-generator (:type (ex-data e))))
(defn unsupported-generator? [e] (= ::unsupported-generator (:type (ex-data e))))

(defn compile-with
  "Walk a description with an engine's compilers. `compilers` maps a head to
  (fn [description compile-child] engine-generator). The whole tree is
  validated before any compiler runs, so a malformed child never reaches an
  engine as an ordinary exception."
  [engine-id compilers description]
  (check-description! description)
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
