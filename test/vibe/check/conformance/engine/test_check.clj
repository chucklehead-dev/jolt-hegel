(ns vibe.check.conformance.engine.test-check
  "Reference test.check adapter for the conformance contract. Test-only.

  test.check generates all inputs before the property body runs and has no
  per-trial operations, so the adapter offers bindings, assume!, shrinking and
  portable replay. draw!, target!, event! and observe! are unsupported: a
  property that declares them is refused at preflight, and an undeclared call
  ends the run as :unsupported instead of a failure."
  (:require [clojure.string :as str]
            [clojure.test.check :as tc]
            [clojure.test.check.generators :as tg]
            [clojure.test.check.properties :as tp]
            [vibe.check.conformance.engine :as engine]
            [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.property :as property]))

(def capabilities #{:assume :shrinking :portable-replay})

(def compilers
  {:integer (fn [[_ lo hi] _] (tg/large-integer* {:min lo :max hi}))
   :boolean (fn [_ _] tg/boolean)
   :elements (fn [[_ values] _] (tg/elements values))
   :just (fn [[_ value] _] (tg/return value))
   :tuple (fn [[_ & ds] walk] (apply tg/tuple (map walk ds)))
   :vector (fn [[_ d {:keys [min-size max-size]}] walk]
             (let [g (walk d)]
               (cond
                 (and min-size max-size) (tg/vector g min-size max-size)
                 min-size (tg/fmap (fn [[a b]] (into a b))
                                   (tg/tuple (tg/vector g min-size) (tg/vector g)))
                 max-size (tg/vector g 0 max-size)
                 :else (tg/vector g))))
   :set (fn [[_ d {:keys [min-size max-size]}] walk]
          (tg/set (walk d) (cond-> {}
                             min-size (assoc :min-elements min-size)
                             max-size (assoc :max-elements max-size))))
   :hash-map (fn [[_ m] walk] (apply tg/hash-map (mapcat (fn [[k d]] [k (walk d)]) m)))
   :fmap (fn [[_ f d] walk] (tg/fmap f (walk d)))
   :bind (fn [[_ d f] walk] (tg/bind (walk d) (fn [v] (walk (f v)))))
   :such-that (fn [[_ pred d] walk] (tg/such-that pred (walk d)))
   :native (fn [[_ engine-id native :as d] _]
             (if (= :test-check engine-id)
               native
               (gen/unsupported! :test-check d :foreign-native-generator)))})

(defn compile-generator [d] (gen/compile-with :test-check compilers d))

(defn- such-that-exhausted? [e]
  (str/starts-with? (or (ex-message e) "") "Couldn't satisfy such-that predicate"))

(defn- evaluator [prop used counters]
  (let [ops {:assume (fn [c]
                       (when-not c
                         (swap! counters update :assumption-rejections inc)
                         (throw (property/discard-signal))))}]
    (fn [bindings]
      (property/evaluate-trial prop bindings
                               {:engine :test-check :ops ops :capabilities capabilities :used used}))))

(defn- fresh-counters []
  (atom {:trials 0 :passed 0 :discarded 0 :assumption-rejections 0}))

(defn- run [eng prop compiled {:keys [trials seed]}]
  (let [used (atom #{})
        counters (fresh-counters)
        unsupported (atom nil)
        failed? (atom false)
        evaluate (evaluator prop used counters)
        names (mapv first compiled)
        bindings-gen (tg/fmap #(zipmap names %) (apply tg/tuple (map second compiled)))
        body (fn [bindings]
               (if @unsupported
                 true ; stop doing work while test.check unwinds its shrink
                 (let [trial (try (evaluate bindings)
                                  (catch Throwable e
                                    (if (property/unsupported-signal? e)
                                      (do (reset! unsupported (ex-data e)) nil)
                                      (throw e))))]
                   (when (and trial (not @failed?))
                     (swap! counters update :trials inc)
                     (case (:outcome trial)
                       :pass (swap! counters update :passed inc)
                       :discard (swap! counters update :discarded inc)
                       nil))
                   (cond
                     (nil? trial) (throw (ex-info "vibe.check unsupported operation" {}))
                     (= :fail (:outcome trial)) (do (reset! failed? true) false)
                     :else true))))
        base (engine/base-result eng prop)
        native (try
                 (tc/quick-check (or trials 100) (tp/for-all* [bindings-gen] body)
                                 :seed (or seed 0))
                 (catch Throwable e
                   (if (such-that-exhausted? e) ::such-that e)))
        counts (select-keys @counters [:trials :passed :discarded])
        partial
        (cond
          @unsupported
          (assoc base :status :unsupported
                 :unsupported {:phase :trial
                               :capabilities #{(:capability @unsupported)}
                               :operation (:operation @unsupported)})

          (= ::such-that native)
          (assoc base :status :exhausted :discards :all :exhausted {:discard :generator})

          (instance? Throwable native)
          (engine/error-result eng prop :run (ex-message native) {})

          (false? (:pass? native))
          ;; Re-evaluate the reported inputs so the evidence carries the same
          ;; trial shape as every other engine, and so a flaky property is an
          ;; :error rather than misleading evidence.
          (let [again (evaluator prop (atom #{}) (fresh-counters))
                original (again (first (:fail native)))
                minimal (again (first (get-in native [:shrunk :smallest])))]
            (if (and (= :fail (:outcome original)) (= :fail (:outcome minimal)))
              (assoc base :status :fail :failure {:original original :minimal minimal}
                     :engine-data {:seed (:seed native)})
              (engine/error-result eng prop :run "failure did not reproduce on re-evaluation"
                                   {:original (:outcome original) :minimal (:outcome minimal)})))

          (and (zero? (:passed counts)) (pos? (:discarded counts)))
          (assoc base :status :exhausted :discards :all :exhausted {:discard :assumption})

          :else (assoc base :status :pass))]
    (engine/finish prop
                   (cond-> (assoc partial :counts counts)
                     (and (not= :all (:discards partial)) (pos? (:discarded counts)))
                     (assoc :discards :some))
                   @used)))

(def engine
  {:id :test-check
   :version nil
   :capabilities capabilities
   :compile compile-generator
   :run (fn [prop compiled opts] (run {:id :test-check :version nil} prop compiled opts))})
