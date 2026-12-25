(ns hegel.replay-bundle-native-test
  (:require [clojure.edn :as edn]
            [clojure.test :refer [deftest is]]
            [hegel.core :as h]
            [hegel.ffi :as hffi]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.replay-bundle :as bundle]
            [hegel.replay-bundle.codec :as codec]
            [hegel.stateful :as hs]
            [hegel.stateful.journal :as journal]
            [hegel.version :as version]))

;; Explicit test identity, not a runtime auto-discovery claim. Production
;; callers supply their independently recorded deployment/property manifest.
(def provenance
  {:hegel-sha "0123456789abcdef0123456789abcdef01234567"
   :libhegel-version version/libhegel-version
   :runtime {:host (host/runtime) :version "test-runtime" :os "test-os"
             :arch "test-arch"}
   :property-id "native-bundle/control" :generator-revision "v1"
   :model-revision nil})

(defn- fixture-bundle [version]
  (let [fixture (edn/read-string (host/resource-text (str "fixtures/hegel-" version "/step-51.edn")))]
    {:format :hegel/replay-bundle :schema-version 1
     :provenance (assoc provenance :libhegel-version (:libhegel-version fixture))
     :seed (:seed fixture)
     :options {:stateful-step-count (:stateful-step-count fixture) :verbosity :quiet}
     :failures [(select-keys fixture [:origin :reproduction-blob])]}))

(def step-bundle (fixture-bundle "0.53.10"))

(defn- step-property [_]
  (hs/run! {:initial-state {:count 0}
            :rules [(hs/rule :inc #(update % :count inc))]
            :invariants [(hs/invariant :below-fifty-one #(< (:count %) 51))]}))

(defn- failing-property [_]
  (let [n (h/draw! (g/integer 1 10))]
    (throw (ex-info "positive integer" {:hegel/origin "native-bundle/positive"
                                       :draw n}))))

(defn- caught [thunk]
  (try (thunk) nil (catch Throwable e e)))

(deftest actual-result-exports-and-replays-without-starting-generation
  (let [result (h/run-test! {:test-cases 1 :seed 1 :database ""
                             :name "not-exported" :verbosity :quiet}
                            failing-property)
        exported (codec/decode (codec/encode (bundle/from-result provenance result)))
        calls (atom 0)]
    (is (= {:test-cases 1 :verbosity :quiet} (select-keys (:replay-options result) [:test-cases :verbosity])))
    (is (false? (:passed? result)))
    (is (false? (:flaky? result)))
    (is (= 1 (:draw (ex-data (get-in result [:final 0 :exception])))))
    (with-redefs [hffi/run-start! (fn [& _] (throw (ex-info "must not generate" {})))]
      (let [replay (h/replay-bundle! provenance exported
                                     (fn [tc]
                                       (swap! calls inc)
                                       (is (true? (h/final?)))
                                       (failing-property tc)))]
        (is (= :reproduced (:status replay)))
        (is (true? (:reproduced? replay)))
        (is (false? (:flaky? replay)))
        (is (= 1 @calls))
        (is (= 1 (:draw (ex-data (get-in replay [:failures 0 :exception])))))))))

(deftest direct-replay-preserves-stateful-budget-and-unsigned-seed
  (with-redefs [hffi/run-start! (fn [& _] (throw (ex-info "must not generate" {})))]
    (let [replayed (h/replay-bundle! provenance step-bundle step-property)
          too-short (h/replay-bundle! provenance
                                      (assoc-in step-bundle [:options :stateful-step-count] 50)
                                      step-property)
          max-seed (h/replay-bundle! provenance
                                     (assoc step-bundle :seed "18446744073709551615")
                                     step-property)]
      (is (= :reproduced (:status replayed)))
      (is (= 51 (count (::hs/trace (ex-data (get-in replayed [:failures 0 :exception]))))))
      (is (= :not-reproduced (:status too-short)))
      (is (true? (:flaky? too-short)))
      (is (= :reproduced (:status max-seed)))
      (is (= "18446744073709551615" (:seed max-seed))))))

(deftest mismatches-and-malformed-schema-do-not-allocate-or-execute
  (let [calls (atom [])
        forbidden (fn [& _] (swap! calls conj :native) (throw (ex-info "unexpected native" {})))
        property (fn [_] (swap! calls conj :property))]
    (with-redefs [hffi/ensure-compatible-version! forbidden
                  hffi/context-new! forbidden hffi/run-start! forbidden]
      ;; A matching blob encoding does not establish compatibility across releases.
      (is (= [{:path [:libhegel-version] :source :bundle
               :expected "0.53.10" :actual "0.51.6"}]
             (:mismatches (h/replay-bundle! provenance (fixture-bundle "0.51.6") property))))
      (is (empty? @calls))
      (doseq [[path changed] [[[:hegel-sha] "abcdef0123456789abcdef0123456789abcdef01"]
                              [[:libhegel-version] "0.33.3"]
                              [[:runtime :version] "changed"]
                              [[:runtime :os] "changed"]
                              [[:runtime :arch] "changed"]
                              [[:property-id] "changed"]
                              [[:generator-revision] "changed"]
                              [[:model-revision] "changed"]]]
        (let [replayed (h/replay-bundle! provenance
                                         (assoc-in step-bundle (into [:provenance] path) changed)
                                         property)]
          (is (= :incompatible (:status replayed)))
          (is (= [{:path path :source :bundle
                   :expected (get-in provenance path) :actual changed}]
                 (:mismatches replayed))))
        (is (empty? @calls)))
      (is (= :hegel.replay-bundle/invalid-bundle
             (:type (ex-data (caught #(h/replay-bundle!
                                      provenance (assoc step-bundle :seed "01") property))))))
      (let [wrong (assoc-in provenance [:runtime :host]
                            (if (= :bb (host/runtime)) :jvm :bb))]
        (is (= :incompatible
               (:status (h/replay-bundle! wrong (assoc step-bundle :provenance wrong) property))))
        (is (= [{:path [:runtime :host] :source :runtime
                 :expected (get-in wrong [:runtime :host]) :actual (host/runtime)}]
               (:mismatches (h/replay-bundle! wrong (assoc step-bundle :provenance wrong) property)))))
      (let [wrong (assoc provenance :libhegel-version "0.33.3")]
        (is (= [{:path [:libhegel-version] :source :native-binding
                 :expected "0.33.3" :actual version/libhegel-version}]
               (:mismatches (h/replay-bundle! wrong (assoc step-bundle :provenance wrong) property)))))
      ;; Mismatched provenance returns :incompatible before execution validation
      ;; (including case-fn validation), while strict v1 schema validation still
      ;; rejects unknown options first.
      (let [other-sha "ffffffffffffffffffffffffffffffffffffffff"
            mismatched (assoc-in step-bundle [:provenance :hegel-sha] other-sha)]
        (is (= :incompatible
               (:status (h/replay-bundle! provenance mismatched :not-a-fn))))
        (is (= :hegel.replay-bundle/invalid-bundle
               (:type (ex-data (caught #(h/replay-bundle!
                                         provenance
                                         (assoc-in mismatched [:options :future-option] true)
                                         property)))))))
      (is (empty? @calls)))))

(deftest missed-replays-explain-the-observed-outcome
  (doseq [[reason property] [[:passed (fn [_] nil)]
                             [:different-origin
                              (fn [_] (throw (ex-info "different" {:hegel/origin "wrong-origin"})))]
                             [:overrun (fn [_] (dotimes [_ 1000] (h/draw! (g/integer 0 65535))))]
                             [:assumption-rejected (fn [_] (h/assume! false))]]]
    (let [replayed (h/replay-bundle! provenance step-bundle property)
          failure (first (:failures replayed))]
      (is (= :not-reproduced (:status replayed)))
      (is (= reason (:reason failure) (get-in replayed [:final 0 :reason])))
      (is (= (if (= reason :different-origin) {:observed-origin "wrong-origin"} {})
             (select-keys failure [:observed-origin])))
      (is (false? (:reproduced? replayed)))
      (is (true? (:flaky? replayed))))))

(deftest replay-cleans-up-after-native-and-harness-errors
  (hffi/ensure-compatible-version!)
  (let [ctx-free hffi/context-free!
        settings-free hffi/settings-free!
        case-free hffi/test-case-free!
        events (atom [])
        marker (ex-info "inconclusive" {:hegel/inconclusive? true})]
    (with-redefs [hffi/context-free! (fn [ctx] (swap! events conj :context) (ctx-free ctx))
                  hffi/settings-free! (fn [ctx settings]
                                        (swap! events conj :settings) (settings-free ctx settings))
                  hffi/test-case-free! (fn [ctx tc] (swap! events conj :case) (case-free ctx tc))]
      (let [error (caught #(h/replay-bundle!
                           provenance
                           (assoc-in step-bundle [:failures 0 :reproduction-blob] "not-base64!")
                           (fn [_] (swap! events conj :unexpected-body))))]
        (is (= :hegel.ffi/error (:type (ex-data error))))
        (is (= [:settings :context] @events)))
      (reset! events [])
      (is (identical? marker
                      (caught #(h/replay-bundle! provenance step-bundle
                                                 (fn [tc]
                                                   (h/register-native-cleanup!
                                                    tc (fn [] (swap! events conj :registered)))
                                                   (throw marker))))))
      (is (= [:registered :case :settings :context] @events)))))

(defn -main [& _]
  (let [result (clojure.test/run-tests 'hegel.replay-bundle-native-test)]
    (System/exit (if (zero? (+ (:fail result) (:error result))) 0 1))))

(deftest named-terminal-failures-replay-independently
  (let [property (fn [_]
                   (let [branch (h/draw! (g/integer 0 2))]
                     (when (< branch 2)
                       (let [id (nth [:store/ingest :sharing] branch)
                             primary {:initial-state nil
                                      :rules [(hs/rule :tick (fn [_] (journal/entry! {:outcome id})))]}]
                         (journal/run! {:final-check-id id
                                        :final-check (fn [_]
                                                       (hs/run! {:initial-state nil
                                                                 :rules [(hs/rule :tick (fn [_] (journal/entry! {})))]})
                                                       (throw (ex-info "comparison failed" {})))}
                                       primary)))))
        result (h/run-test! {:seed 7 :database "" :verbosity :quiet :test-cases 50
                             :stateful-step-count 1 :report-multiple-failures? true} property)
        by-origin (into {} (map (juxt :origin identity) (:failures result)))]
    (is (= 2 (count by-origin)))
    (doseq [[origin id] [["hegel.stateful/final-check/store/ingest" :store/ingest]
                         ["hegel.stateful/final-check/sharing" :sharing]]]
      (let [expected [{:rule "tick" :outcome id}]
            artifact (journal/to-bundle provenance result origin)
            replay (h/replay-bundle! provenance artifact property)]
        (is (= expected (journal/fixture (get by-origin origin)) (get-in artifact [:trace :events])))
        (is (= :reproduced (:status replay)))
        (is (= [origin] (mapv :origin (:failures replay))))
        (is (= expected (journal/fixture (first (:failures replay)))))))))
