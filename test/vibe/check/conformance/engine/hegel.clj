(ns vibe.check.conformance.engine.hegel
  "Reference Hegel adapter for the conformance contract. Test-only: it drives
  the public hegel.core API and does not move any jolt-hegel code."
  (:require [clojure.string :as str]
            [hegel.core :as h]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.internal.runner-signal :as runner-signal]
            [hegel.replay-bundle :as bundle]
            [hegel.version :as version]
            [vibe.check.conformance.engine :as engine]
            [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.identity :as identity]
            [vibe.check.conformance.property :as property]))

(def capabilities
  #{:draw-during-trial :target :events :observations :assume
    :shrinking :native-replay :portable-replay})

(def compilers
  {:integer (fn [[_ lo hi] _] (g/integer lo hi))
   :boolean (fn [_ _] (g/boolean))
   :elements (fn [[_ values] _] (g/sampled-from values))
   :just (fn [[_ value] _] (g/just value))
   :tuple (fn [[_ & ds] walk] (apply g/tuple (map walk ds)))
   :vector (fn [[_ d opts] walk] (g/vector opts (walk d)))
   :set (fn [[_ d opts] walk] (g/set opts (walk d)))
   :hash-map (fn [[_ m] walk] (g/hmap (into {} (map (fn [[k d]] [k (walk d)])) m)))
   :fmap (fn [[_ f d] walk] (g/fmap f (walk d)))
   :bind (fn [[_ d f] walk] (g/bind (fn [v] (walk (f v))) (walk d)))
   :such-that (fn [[_ pred d] walk] (g/filter pred (walk d)))
   :native (fn [[_ engine-id native :as d] _]
             (if (= :hegel engine-id)
               native
               (gen/unsupported! :hegel d :foreign-native-generator)))})

(defn compile-generator [d] (gen/compile-with :hegel compilers d))

(def engine-version
  (str "jolt-hegel/" version/jolt-hegel-version " libhegel/" version/libhegel-version))

(defn- assumption-signal? [e]
  (contains? #{:hegel.core/assumption-rejected :hegel.ffi/assumption-rejected}
             (:type (ex-data e))))

(defn- failure-origin [{:keys [cause]}]
  (if (= :falsified (:kind cause))
    "vibe.check/falsified"
    (or (get-in cause [:data :hegel/origin]) (:type cause))))

(defn- exhausted-error? [e]
  (and (= :hegel.core/run-error (:type (ex-data e)))
       (str/includes? (or (ex-message e) "") "FilterTooMuch")))

(defn- provenance [{:keys [hegel-sha runtime]} identity]
  {:hegel-sha hegel-sha
   :libhegel-version version/libhegel-version
   :runtime (assoc runtime :host (host/runtime))
   :property-id (:origin identity)
   :generator-revision (:fingerprint identity)
   :model-revision (:revision identity)})

(defn- run-options [{:keys [trials seed observations?]}]
  (cond-> {:test-cases (or trials 100)
           :database ""
           :report-multiple-failures? false
           :verbosity :quiet}
    seed (assoc :seed seed)
    observations? (assoc :observations? true)))

(defn- fresh-counters []
  (atom {:trials 0 :passed 0 :discarded 0 :assumption-rejections 0}))

(defn- case-fn [prop compiled used counters unsupported]
  (let [ops {:draw-during-trial (fn [d label]
                                  (let [gen (compile-generator d)]
                                    (if label (h/draw! gen label) (h/draw! gen))))
             :assume (fn [c]
                       (when-not c (swap! counters update :assumption-rejections inc))
                       (h/assume! c))
             :target (fn [score label] (h/target! score label))
             :events (fn [label] (h/event! label))
             :observations (fn [value label] (h/observe! value label))}]
    (fn [_]
      (swap! counters update :trials inc)
      (try
        (let [bindings (reduce (fn [m [k gen]] (assoc m k (h/draw! gen (name k)))) {} compiled)
              trial (property/evaluate-trial prop bindings
                                             {:engine :hegel :ops ops :capabilities capabilities
                                              :used used :propagate? runner-signal/propagate?})]
          (case (:outcome trial)
            :pass (swap! counters update :passed inc)
            :fail (throw (ex-info "vibe.check trial failed"
                                  {::trial trial :hegel/origin (failure-origin trial)}))))
        (catch Throwable e
          (cond
            (assumption-signal? e) (do (swap! counters update :discarded inc) (throw e))
            (or (property/unsupported-signal? e) (gen/invalid-generator? e)
                (gen/unsupported-generator? e))
            (do (reset! unsupported e)
                ;; Inconclusive errors leave Hegel's run immediately instead of
                ;; becoming an interesting (failing) test case.
                (throw (ex-info (ex-message e) (assoc (ex-data e) :hegel/inconclusive? true))))
            :else (throw e)))))))

(defn- native-reference [config prop native]
  (let [identity (identity/of prop)]
    {:vibe.check/native-reference 1
     :engine {:id :hegel :version engine-version}
     :property identity
     :bundle (bundle/from-result (provenance config identity) native)}))

(defn- run [config prop compiled opts]
  (let [used (atom #{})
        counters (fresh-counters)
        unsupported (atom nil)
        base (engine/base-result (:engine config) prop)
        counts #(select-keys @counters [:trials :passed :discarded])
        discard-class #(if (pos? (:assumption-rejections @counters)) :assumption :generator)
        native (try
                 (h/run-test! (run-options (assoc opts :observations?
                                                  (boolean (some #{:events :observations} (:requires prop)))))
                              (case-fn prop compiled used counters unsupported))
                 (catch Throwable e
                   (cond
                     (some->> @unsupported (engine/generation-result (:engine config) prop))
                     (engine/generation-result (:engine config) prop @unsupported)

                     @unsupported ::unsupported
                     (exhausted-error? e) ::exhausted
                     :else (assoc (engine/error-result (:engine config) prop :run (ex-message e)
                                                       (select-keys (ex-data e) [:type :seed]))
                                  ::thrown true))))
        partial
        (cond
          (= ::unsupported native)
          (assoc base :status :unsupported
                 :unsupported {:phase :trial
                               :capabilities #{(:capability (ex-data @unsupported))}
                               :operation (:operation (ex-data @unsupported))})

          (= ::exhausted native)
          (assoc base :status :exhausted :discards :all
                 :exhausted {:discard (discard-class)})

          (:vibe.check/result native) (dissoc native ::thrown)

          (= :error (:status native))
          (assoc base :status :error :error {:phase :run :message (str (:error native))
                                             :data {:flaky? (:flaky? native)}})

          (= :failed (:status native))
          (let [minimal (::trial (ex-data (get-in native [:final 0 :exception])))
                original (or (get-in native [:observed-failures 0 :first :data ::trial]) minimal)]
            (assoc base :status :fail
                   :failure {:original original :minimal minimal}
                   :replay (if (:flaky? native)
                             {}
                             {:native (native-reference config prop native)})))

          :else
          ;; Hegel's :test-cases counts valid cases, so a passing run reaches
          ;; the request unless Hegel exhausted every distinct input first.
          (cond-> (assoc base :status :pass
                         :completion (if (>= (:passed @counters) (engine/requested-trials opts))
                                       :trials :search-space))
            (:observations native) (assoc :engine-data {:observations (:observations native)})))]
    (engine/finish prop
                   (cond-> (assoc partial :counts (counts))
                     (and (not= :all (:discards partial)) (pos? (:discarded @counters)))
                     (assoc :discards :some))
                   @used)))

(defn- replay-native [config prop reference _opts]
  ;; Expected provenance comes from the property offered now, never from the
  ;; reference, so Hegel's own provenance check is a second guard.
  (let [expected (provenance config (identity/of prop))
        replayed (h/replay-bundle! expected (:bundle reference)
                                   (case-fn prop
                                            (mapv (fn [[k d]] [k (compile-generator d)]) (:bindings prop))
                                            (atom #{}) (fresh-counters) (atom nil)))]
    {:status (:status replayed)
     :trial (::trial (ex-data (get-in replayed [:failures 0 :exception])))
     :mismatches (:mismatches replayed)}))

(defn engine
  "Build the adapter. `config` supplies the deployment identity Hegel's replay
  bundles require: {:hegel-sha 40-hex :runtime {:version :os :arch}}."
  [config]
  (let [config (assoc config :engine {:id :hegel :version engine-version})]
    {:id :hegel
     :version engine-version
     :capabilities capabilities
     :compile compile-generator
     :run (fn [prop compiled opts] (run config prop compiled opts))
     :replay-native (fn [prop reference opts] (replay-native config prop reference opts))}))
