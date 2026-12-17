(ns vibe.check.conformance.corpus
  "The shared conformance corpus. Every entry is one property, written once,
  plus the engine-independent outcome each engine must produce.

  Expectations compare semantic outcomes only (vibe.check.conformance.result/
  semantic-outcome): status, failure kind, discard behaviour and class, and the
  capability refusal. Seeds, trial counts, retry budgets and exact minima are
  never compared. A failing entry instead supplies :counterexample?, which every
  reported example (original and minimal) must satisfy: it is in the generator
  domain and it is a genuine counterexample."
  (:require [hegel.generator :as g]
            [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.property :as p :refer [for-all]]))

(def invocations
  "Counts property-body calls for entries that must never be invoked."
  (atom {}))

(defn- invoked! [id] (swap! invocations update id (fnil inc 0)))

(def domain-id "corpus/")

(defn- id [suffix] (str domain-id suffix))

(def entries
  [;; -- Domain validity and correlated inputs ---------------------------------
   {:id :scalar-domain
    :property (for-all {:id (id "scalar-domain")}
                [n (gen/integer -5 5)
                 b gen/boolean
                 k (gen/elements [:reader :author :admin])
                 c (gen/just :constant)]
                (and (<= -5 n 5) (boolean? b) (contains? #{:reader :author :admin} k)
                     (= :constant c)))
    :expect {:status :pass :discards :none}}

   {:id :collection-domain
    :property (for-all {:id (id "collection-domain")}
                [v (gen/vector (gen/integer 0 9) {:min-size 1 :max-size 5})
                 s (gen/set (gen/elements [:a :b :c]) {:max-size 3})
                 t (gen/tuple (gen/integer 0 1) gen/boolean)
                 m (gen/hash-map {:id (gen/integer 1 99)
                                  :roles (gen/set (gen/elements [:reader :admin]))})]
                (and (vector? v) (<= 1 (count v) 5) (every? #(<= 0 % 9) v)
                     (set? s) (every? #{:a :b :c} s)
                     (vector? t) (= 2 (count t)) (<= 0 (first t) 1) (boolean? (second t))
                     (= #{:id :roles} (set (keys m))) (<= 1 (:id m) 99)
                     (every? #{:reader :admin} (:roles m))))
    :expect {:status :pass :discards :none}}

   {:id :dependent-bindings
    :property (for-all {:id (id "dependent-bindings")}
                [sized (gen/bind (gen/integer 0 6)
                                 (fn [n] (gen/tuple (gen/just n)
                                                    (gen/vector (gen/integer 0 9)
                                                                {:min-size n :max-size n}))))
                 bounds (gen/bind (gen/integer 0 50)
                                 (fn [lo] (gen/tuple (gen/just lo) (gen/integer lo 100))))]
                (let [[n v] sized [lo hi] bounds]
                  (and (= n (count v)) (<= 0 lo hi 100))))
    :expect {:status :pass :discards :none}}

   {:id :mapped-values
    :property (for-all {:id (id "mapped-values")}
                [even (gen/fmap #(* 2 %) (gen/integer 0 50))]
                (and (even? even) (<= 0 even 100)))
    :expect {:status :pass :discards :none}}

   ;; -- Failures -------------------------------------------------------------------
   {:id :falsified-threshold
    :property (for-all {:id (id "falsified-threshold")} [x (gen/integer 0 1000)] (< x 500))
    :expect {:status :fail :discards :none :failure-kind :falsified}
    :counterexample? (fn [{:keys [x]}] (<= 500 x 1000))}

   {:id :thrown-failure
    :property (for-all {:id (id "thrown-failure")} [x (gen/integer 0 100)]
                (when (> x 10) (throw (ex-info "x too large" {:x x})))
                true)
    :expect {:status :fail :discards :none :failure-kind :thrown}
    :counterexample? (fn [{:keys [x]}] (<= 11 x 100))
    :cause (fn [cause] (and (= "x too large" (:message cause))
                            (<= 11 (get-in cause [:data :x]) 100)))}

   {:id :correlated-failure
    :property (for-all {:id (id "correlated-failure")}
                [a (gen/integer 0 10) b (gen/integer 0 10)]
                (not (and (>= a 3) (>= b a))))
    :expect {:status :fail :discards :none :failure-kind :falsified}
    :counterexample? (fn [{:keys [a b]}] (and (<= 3 a 10) (<= a b 10)))}

   {:id :collection-failure
    :property (for-all {:id (id "collection-failure")}
                [v (gen/vector (gen/integer 0 100) {:max-size 20})]
                (<= (reduce + 0 v) 100))
    :expect {:status :fail :discards :none :failure-kind :falsified}
    :counterexample? (fn [{:keys [v]}] (and (<= (count v) 20) (every? #(<= 0 % 100) v)
                                            (> (reduce + 0 v) 100)))}

   ;; -- Discards: compare classes, never counts or budgets ---------------------------
   {:id :partial-discard
    :property (for-all {:id (id "partial-discard")} [x (gen/integer 0 10)]
                (p/assume! (even? x))
                (even? x))
    :expect {:status :pass :discards :some}}

   {:id :total-discard
    :property (for-all {:id (id "total-discard")} [x (gen/integer 0 10)]
                (p/assume! (> x 10))
                true)
    :expect {:status :exhausted :discards :all :discard-class :assumption}}

   {:id :sparse-discard
    ;; About one input in a hundred is valid: too few for the requested 100
    ;; valid trials within either engine's attempt budget.
    :property (for-all {:id (id "sparse-discard")} [x (gen/integer 0 100)]
                (p/assume! (zero? x))
                true)
    :expect {:status :exhausted :discards :all :discard-class :assumption}}

   {:id :generator-discard
    :property (for-all {:id (id "generator-discard")}
                [x (gen/such-that #(> % 10) (gen/integer 0 10))]
                true)
    :expect {:status :exhausted :discards :all :discard-class :generator}}

   ;; -- Capabilities ---------------------------------------------------------------
   {:id :undeclared-draw
    ;; Fails on every trial that reaches the draw, so an engine that turned the
    ;; refusal into a verdict would report :fail.
    :property (for-all {:id (id "undeclared-draw")} [x (gen/integer 0 10)]
                (let [y (p/draw! (gen/integer 0 10) "y")]
                  (< (+ x y) 0)))
    :expect {:hegel {:status :fail :discards :none :failure-kind :falsified}
             :test-check {:status :unsupported :discards :none
                          :unsupported {:phase :trial :capabilities #{:draw-during-trial}
                                        :operation 'draw!}}}}

   {:id :declared-draw
    :property (for-all {:id (id "declared-draw") :requires #{:draw-during-trial}}
                [n (gen/integer 0 5)]
                (invoked! :declared-draw)
                (let [v (vec (repeatedly n #(p/draw! (gen/integer 0 9) "element")))]
                  (and (= n (count v)) (every? #(<= 0 % 9) v))))
    :expect {:hegel {:status :pass :discards :none}
             :test-check {:status :unsupported :discards :none
                          :unsupported {:phase :preflight :capabilities #{:draw-during-trial}}}}
    :never-invoked #{:test-check}}

   {:id :declared-target
    :property (for-all {:id (id "declared-target") :requires #{:target}} [x (gen/integer 0 100)]
                (invoked! :declared-target)
                (p/target! x "x")
                true)
    :expect {:hegel {:status :pass :discards :none}
             :test-check {:status :unsupported :discards :none
                          :unsupported {:phase :preflight :capabilities #{:target}}}}
    :never-invoked #{:test-check}}

   {:id :declared-events-and-observations
    :property (for-all {:id (id "declared-events-and-observations")
                        :requires #{:events :observations}}
                [x (gen/integer 0 100)]
                (invoked! :declared-events-and-observations)
                (p/event! (if (even? x) "even" "odd"))
                (p/observe! x "x")
                true)
    :expect {:hegel {:status :pass :discards :none}
             :test-check {:status :unsupported :discards :none
                          :unsupported {:phase :preflight :capabilities #{:events :observations}}}}
    :never-invoked #{:test-check}}

   {:id :foreign-native-generator
    :property (for-all {:id (id "foreign-native-generator")}
                [x (gen/native :hegel (g/integer 0 3))]
                (<= 0 x 3))
    :expect {:hegel {:status :pass :discards :none}
             :test-check {:status :unsupported :discards :none
                          :unsupported {:phase :compile :capabilities #{}
                                        :generator [:native :hegel :vibe.check/native]
                                        :reason :foreign-native-generator}}}}

   {:id :invalid-description
    :property (for-all {:id (id "invalid-description")} [x [:integer 5 1]] true)
    :expect {:status :error :discards :none}
    :error-phase :compile}])

(defn expectation [entry engine-id]
  (let [e (:expect entry)]
    (if (contains? e :status) e (get e engine-id))))
