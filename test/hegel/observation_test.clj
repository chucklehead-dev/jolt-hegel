(ns hegel.observation-test
  (:require [clojure.string :as str]
            [clojure.test :as t :refer [deftest is]]
            [hegel.clojure-test :as hc]
            [hegel.core :as h]
            [hegel.ffi :as hffi]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.internal.observation-policy :as policy]
            [hegel.internal.observations :as observations]
            [hegel.internal.rule-coverage :as rule-coverage]
            [hegel.report :as report]
            [hegel.stateful :as stateful]
            [hegel.stateful.history :as history]
            [hegel.stateful.journal :as journal]))

(def run-opts {:test-cases 1 :seed 42 :database "" :verbosity :quiet
               :phases [:generate]})

(def ^:private engine-callback-supported?
  (or (not= :jolt (host/runtime))
      (boolean (ns-resolve 'jolt.ffi 'callback))))

(defn- error-of [thunk]
  (try (thunk) nil (catch Throwable error error)))

(deftest observation-options-reject-usage-errors-before-native-work
  (doseq [opts [{:observations? :yes} {:show-statistics? 1}
               {:engine-observability nil}
               {:engine-observability {}}
               {:engine-observability {:directory ""}}
               {:engine-observability {:record-fn :not-a-function}}
               {:engine-observability {:record-fn identity :redact-fn :not-a-function}}
               {:engine-observability {:record-fn identity :phases [:unknown]}}
               {:engine-observability {:record-fn identity :max-records 0}}
               {:coverage nil} {:coverage {}}
               {:coverage {:scope :exploration :requirements {}}}
               {:coverage {:scope :generation-only :requirements {"branch" {}}}}
               {:coverage {:scope :exploration :requirements {"branch" {:min-count 0}}}}
               {:coverage {:scope :exploration :requirements {"branch" {:min-fraction ##NaN}}}}
               {:coverage {:scope :exploration :requirements {"branch" {:min-fraction 1.1}}}}
               {:coverage {:scope :exploration :requirements {"branch" {:unknown true}}}}
               {:coverage {:scope :exploration :requirements {"" {}}}}]]
    (let [entered (atom false)
          error (with-redefs [hffi/ensure-compatible-version! #(reset! entered true)
                              hffi/context-new! #(reset! entered true)]
                  (error-of #(h/run-test! opts (fn [_] nil))))]
      (is (true? (:hegel/usage-error? (ex-data error))))
      (is (false? @entered)))))

(deftest public-observations-validate-before-native-dispatch
  (let [calls (atom [])]
    (binding [h/*test-case* {:context :ctx :handle :case}]
      (with-redefs [hffi/event! (fn [& args] (swap! calls conj args))
                    hffi/event-value! (fn [& args] (swap! calls conj args))]
        (doseq [label (concat
                      [nil :keyword "" "  " "x\u0000y" (apply str (repeat 257 "x"))
                       (apply str (repeat 129 "😀"))]
                      ;; Jolt rejects surrogate codepoints at construction;
                      ;; UTF-16 hosts can supply malformed strings to the API.
                      (when-not (= :jolt (host/runtime))
                        [(str (char 55296)) (str (char 56320))]))]
          (is (:hegel/usage-error? (ex-data (error-of #(h/event! label))))))
        (when (= :jolt (host/runtime))
          (doseq [codepoint [55296 56320]]
            (let [result (try (str (char codepoint)) (catch IllegalArgumentException _ nil))]
              (is (or (nil? result) (= "�" result))))))
        (doseq [value [nil "2" ##NaN ##Inf ##-Inf]]
          (is (:hegel/usage-error? (ex-data (error-of #(h/observe! value "size"))))))
        (is (empty? @calls))
        (is (nil? (h/event! "branch/😀")))
        (is (nil? (h/observe! 2 "size")))
        (is (= [[:ctx :case "branch/😀"] [:ctx :case 2.0 "size"]]
               (mapv vec @calls)))))))

(deftest native-events-and-numeric-observations-have-distinct-counts
  (let [result
        (h/run-test!
         (assoc run-opts :coverage {:scope :generation-only
                                   :requirements {"branch" {:min-count 1 :min-fraction 1}}})
         (fn [_]
           (h/event! "branch") (h/event! "branch")
           (h/observe! 2.0 "size") (h/observe! -3.5 "size")))
        summary (get-in result [:observations :exploration])]
    (is (:passed? result))
    (is (= :generation-only (get-in result [:observations :scope])))
    (is (= {:valid 1} (get-in summary [:events "branch"])))
    (is (= {:count 2 :min -3.5 :max 2.0} (get-in summary [:numeric "size" :valid])))
    (is (= 1 (get-in result [:coverage :checks 0 :hits])))
    (is (= (observations/empty-summary) (get-in result [:observations :final-replay])))))

(deftest native-dispatch-errors-do-not-publish-frontend-observations
  (let [data (atom (observations/empty-case))]
    (binding [h/*test-case* {:context :ctx :handle :case :observations data}]
      (with-redefs [hffi/event! (fn [& _] (throw (ex-info "native failed" {})))
                    hffi/event-value! (fn [& _] (throw (ex-info "native failed" {})))]
        (is (some? (error-of #(h/event! "not-recorded"))))
        (is (some? (error-of #(h/observe! 2 "not-recorded"))))
        (is (= (observations/empty-case) @data))))))

(deftest statistics-setting-reaches-native-configuration
  (let [original hffi/settings-set-show-statistics!
        settings (atom [])]
    (with-redefs [hffi/settings-set-show-statistics!
                  (fn [ctx handle enabled?]
                    (swap! settings conj enabled?)
                    (original ctx handle enabled?))]
      (doseq [enabled? [true false]]
        (is (:passed? (h/run-test! (assoc run-opts :show-statistics? enabled?)
                                  (fn [_]
                                    (h/event! "statistics/branch")
                                    (h/observe! 2 "statistics/value")))))))
    (is (= [true false] @settings))))

(deftest engine-observability-streams-bounded-records-after-native-cleanup
  (if-not engine-callback-supported?
    (is true "engine callbacks require Jolt 0.8.28+")
    (let [records (atom [])
        freed? (atom false)
        original-free hffi/run-free!
        result
        (with-redefs [hffi/run-free! (fn [ctx run]
                                       (original-free ctx run)
                                       (reset! freed? true))]
          (h/run-test!
           (assoc run-opts
                  :engine-observability
                  {:record-fn (fn [record]
                                (is @freed?)
                                (swap! records conj record))})
           (fn [_]
             (h/event! "engine/observed")
             (h/observe! 3 "engine/value"))))]
    (is (:passed? result))
    (is (= (count @records) (get-in result [:engine-observability :records])))
    (is (pos? (get-in result [:engine-observability :bytes])))
    (is (some #(str/includes? % "\"type\":\"test_case\"") @records))
    (is (some #(str/includes? % "\"type\":\"info\"") @records))
    (is (some #(str/includes? % "engine/observed") @records))
      (is (every? #(str/includes? % "\"arguments\":{}")
                  (filter #(str/includes? % "\"type\":\"test_case\"") @records))))))

(deftest engine-observability-redacts-before-calling-consumer
  (if-not engine-callback-supported?
    (is true "engine callbacks require Jolt 0.8.28+")
    (let [records (atom [])
        result (h/run-test!
                (assoc run-opts
                       :engine-observability
                       {:redact-fn (constantly "redacted")
                        :record-fn #(swap! records conj %)})
                (fn [_] true))]
    (is (:passed? result))
    (is (seq @records))
      (is (every? #{"redacted"} @records)))))

(deftest engine-observability-enforces-native-record-bound
  (if-not engine-callback-supported?
    (is true "engine callbacks require Jolt 0.8.28+")
    (let [error (error-of
               #(h/run-test!
                 (assoc run-opts
                        :engine-observability
                        {:record-fn identity :max-record-bytes 1})
                 (fn [_] true)))]
      (is (= :hegel.ffi/observation-record-too-large (:type (ex-data error)))))))

(deftest missed-coverage-is-not-a-native-counterexample
  (let [calls (atom 0)
        result (h/run-test!
                (assoc run-opts :coverage {:scope :generation-only
                                          :requirements {"missing" {}}})
                (fn [_] (swap! calls inc) (h/observe! 99 "missing")))]
    (is (= 1 @calls))
    (is (false? (:passed? result)))
    (is (= :coverage-failed (:status result)))
    (is (= 0 (:n-failures result)))
    (is (empty? (:failures result)))
    (is (empty? (:final result)))
    (is (= 0 (get-in result [:coverage :checks 0 :hits])))))

(deftest final-replay-does-not-satisfy-coverage-or-hide-property-failure
  (let [result
        (h/run-test!
         (assoc run-opts :coverage {:scope :exploration :requirements {"replay-only" {}}})
         (fn [_]
           (when (h/final?) (h/event! "replay-only"))
           (throw (ex-info "intentional failure" {:hegel/origin "observation/replay"}))))]
    (is (= :failed (:status result)))
    (is (false? (:passed? result)))
    (is (= 1 (:n-failures result)))
    (is (true? (get-in result [:failures 0 :reproduced?])))
    (is (false? (get-in result [:coverage :passed?])))
    (is (= 0 (get-in result [:coverage :checks 0 :hits])))
    (is (pos? (get-in result [:observations :final-replay :events "replay-only" :interesting])))))

(deftest zero-valid-and-rejected-observations-cannot-satisfy-requirements
  (let [case-data (observations/event (observations/empty-case) "rejected")
        opts {:coverage {:scope :exploration :requirements {"rejected" {:min-fraction 0}}}}
        initial (policy/initial opts)
        initial (update initial :exploration observations/record-case :invalid case-data)
        result (policy/finish {:passed? true :status :passed} opts initial)]
    (is (= :exploration (:scope initial)))
    (is (= :all (:phases initial)))
    (is (= :coverage-failed (:status result)))
    (is (= 0 (get-in result [:coverage :valid-cases])))
    (is (nil? (get-in result [:coverage :checks 0 :fraction])))
    (is (= 0 (get-in result [:coverage :checks 0 :hits])))))

(deftest native-rejected-cases-are-counted-but-do-not-satisfy-coverage
  (let [result
        (h/run-test!
         (assoc run-opts :test-cases 10
                :coverage {:scope :generation-only
                           :requirements {"rejected-only" {}}})
         (fn [_]
           (let [n (h/draw! (g/integer 0 1))]
             (when (zero? n) (h/event! "rejected-only"))
             (h/assume! (pos? n))
             (h/event! "accepted"))))]
    (is (pos? (:invalid-test-cases result)))
    (is (= (:invalid-test-cases result)
           (get-in result [:observations :exploration :events "rejected-only" :invalid])))
    (is (= (:valid-test-cases result)
           (get-in result [:observations :exploration :events "accepted" :valid])))
    (is (= :coverage-failed (:status result)))
    (is (= 0 (get-in result [:coverage :checks 0 :hits])))))

(deftest rounded-display-fractions-cannot-satisfy-exact-coverage
  (let [opts {:coverage {:scope :exploration
                         :requirements {"all" {:min-fraction 1.0}}}}
        observed (-> (policy/initial opts)
                     (assoc-in [:exploration :cases :valid] 9007199254740993N)
                     (assoc-in [:exploration :events "all" :valid] 9007199254740992N))
        failed (policy/finish {:passed? true :status :passed} opts observed)
        passed (policy/finish {:passed? true :status :passed} opts
                              (assoc-in observed [:exploration :events "all" :valid]
                                        9007199254740993N))]
    (is (= :coverage-failed (:status failed)))
    (is (:passed? passed))))

(defn- visit-depth! [depth]
  (if (zero? depth)
    (h/event! "depth/leaf")
    (visit-depth! (dec depth))))

(deftest mandatory-boundary-depth-and-state-witnesses-detect-omitted-branch
  (let [opts (assoc run-opts :coverage
                    {:scope :generation-only
                     :requirements {"boundary" {} "depth/leaf" {} "state/advanced" {}}})
        property (fn [emit-state?]
                   (fn [_]
                     (let [n (h/draw! (g/integer 8 8))]
                       (when (= n 8) (h/event! "boundary"))
                       (visit-depth! n)
                       (stateful/run!
                        {:initial-state 0
                         :rules [(stateful/rule :advance
                                                (fn [state]
                                                  (when emit-state? (h/event! "state/advanced"))
                                                  (inc state)))]}))))
        good (h/run-test! opts (property true))
        mutant (h/run-test! opts (property false))]
    (is (:passed? good))
    (is (= :coverage-failed (:status mutant)))
    (is (= ["state/advanced"]
           (mapv :label (remove :passed? (get-in mutant [:coverage :checks])))))))

(deftest coverage-failure-is-visible-to-both-reporting-integrations
  (let [opts (assoc run-opts :coverage {:scope :generation-only :requirements {"missing" {}}})
        events (atom [])
        result (binding [t/report #(swap! events conj %)]
                 (hc/run-with-reports! opts "coverage-test" (fn [] nil)))
        runner (report/counting-runner {:reporter (fn [_] nil)})]
    (is (= :coverage-failed (:status result)))
    (is (= [:fail] (mapv :type @events)))
    (is (= (:coverage result) (:actual (first @events))))
    (report/run! runner "coverage" (fn [] result))
    (is (= 1 (report/failure-count runner)))))

(deftest unchanged-runs-do-not-acquire-observation-results
  (let [result (h/run-test! run-opts (fn [_] (h/event! "uncollected")))]
    (is (:passed? result))
    (is (not (contains? result :observations)))
    (is (not (contains? result :coverage)))))

(defn -main [& _]
  (let [{:keys [fail error]} (t/run-tests 'hegel.observation-test)]
    (when (pos? (+ fail error))
      (throw (ex-info "observation tests failed" {:fail fail :error error})))))

(deftest rule-coverage-counts-steps-without-rechecking-the-selected-guard
  (doseq [census? [false true]]
    (let [guard-calls (atom 0)
          result (h/run-test!
                  (assoc run-opts :test-cases 6 :stateful-coverage
                         {:census? census? :rules {:advance {:min-applied 10} :blocked {:min-applied 1}}})
                  (fn [_]
                    (stateful/run!
                     {:initial-state 0
                      :rules [(stateful/rule :advance {:precondition (fn [_] (swap! guard-calls inc) true)} inc)
                              (stateful/rule :blocked {:precondition (constantly false)} inc)]})))
          {:keys [rules checks]} (:stateful-coverage result)]
      (is (= :coverage-failed (:status result)))
      (is (= (if census? (:eligible (:advance rules)) (:selected (:advance rules))) @guard-calls))
      (is (= (get-in checks [:advance :applied]) (get-in rules [:advance :applied])))
      (is (true? (get-in checks [:advance :passed?])))
      (is (false? (get-in checks [:blocked :passed?])))
      (is (= (when census? 0) (get-in rules [:blocked :eligible]))))))

(deftest confirmed-journal-redacts-and-counts-utf8-bytes
  (let [run (fn [opts]
              (h/run-test! (assoc run-opts :stateful-coverage {:rules {:absent {:min-applied 1}}})
                (fn [_]
                  (journal/run! opts
                    {:initial-state nil
                     :rules [(stateful/rule :write
                              (fn [_]
                                (journal/entry! {:input "private" :outcome "😀"})
                                (throw (ex-info "stop" {:hegel/origin "write"}))))]}))))
        opts {:redact #(dissoc % :input)}
        result (run opts)
        failure (first (:failures result))
        capture (::journal/journal (ex-data (:exception failure)))
        replay-size (:bytes capture)]
    (is (= :failed (:status result)))
    (is (= 1 (get-in result [:stateful-coverage :rules :write :failed])))
    (is (= [{:rule "write" :outcome "😀"}] (journal/fixture failure)))
    (is (= (journal/fixture failure)
           (journal/fixture (first (:failures (run (assoc opts :max-bytes replay-size)))))))
    (let [f (first (:failures (run (assoc opts :max-bytes (dec replay-size)))))]
      (is (= :incomplete-journal (:reason (ex-data (error-of #(journal/fixture f)))))))))

(deftest journal-entry-thunk-runs-only-during-capture
  (let [evaluations (atom 0)
        entries (atom [])
        entry #(do (swap! evaluations inc) {:outcome :recorded})]
    (journal/entry! entry)
    (is (zero? @evaluations))
    (binding [stateful/*journal-entry!* #(swap! entries conj %)]
      (journal/entry! entry)
      (journal/entry! {:outcome :map}))
    (is (= 1 @evaluations))
    (is (= [{:outcome :recorded} {:outcome :map}] @entries))))

(deftest journal-redaction-errors-fail-closed
  (let [attempt (fn [redact]
                  (error-of #(h/run-test! run-opts
                               (fn [_] (journal/run! {:redact redact}
                                 {:initial-state nil
                                  :rules [(stateful/rule :command
                                           (fn [_] (journal/entry! {:input "sensitive-marker"})
                                             (throw (ex-info "property failed" {}))))]})))))]
    (doseq [[reason redact] [[:redaction-failed (fn [_] (throw (ex-info "sensitive-marker" {})))]
                             [:opaque-value (fn [_] {:input (list 1)})]]]
      (let [error (attempt redact)]
        (is (:hegel/usage-error? (ex-data error)))
        (is (= reason (:reason (ex-data error))))
        (is (not (.contains (str error) "sensitive-marker")))))))

(deftest invariant-failure-is-distinguished-from-a-throwing-rule
  (let [result (h/run-test! (assoc run-opts :stateful-coverage {})
                 (fn [_]
                   (stateful/run! {:initial-state 0 :rules [(stateful/rule :advance inc)]
                                   :invariants [(stateful/invariant :zero zero?)]})))
        row (get-in result [:stateful-coverage :rules :advance])]
    (is (= :failed (:status result)))
    (is (= 1 (:applied row) (:invariant-failed row)))
    (is (= 0 (:failed row)))))

(deftest rule-minima-check-each-metric-on-valid-cases
  (let [machine (fn [_] (stateful/run! {:initial-state 0
                                       :rules [(stateful/rule :store/tick inc)
                                               (stateful/rule :blocked {:precondition (constantly false)} inc)]}))
        requirements {:store/tick {:min-applied 2 :min-eligible 2 :min-selected 2}
                      :blocked {:min-guard-rejected 1 :min-eligible 1}}
        result (h/run-test! (assoc run-opts :test-cases 10
                                   :stateful-coverage {:rules requirements :census? true}) machine)
        checks (get-in result [:stateful-coverage :checks])]
    (is (= :coverage-failed (:status result)))
    (is (true? (:passed? (:store/tick checks))))
    (is (pos? (:guard-rejected (:blocked checks))))
    (is (zero? (:eligible (:blocked checks))))
    (is (false? (:passed? (:blocked checks))))
    (is (:hegel/usage-error? (ex-data (error-of #(h/run-test! (assoc run-opts :stateful-coverage
                                                                       {:rules requirements}) machine)))))
    (is (= "store/tick" (stateful/rule-id :store/tick) (stateful/rule-id 'store/tick)
           (stateful/rule-id "store/tick")))))

(deftest journal-final-check-preserves-state-and-control-flow
  (let [machine {:initial-state 0 :rules [(stateful/rule :tick inc)]}
        calls (atom [])]
    (is (:passed? (h/run-test! run-opts
                    (fn [_]
                      (let [state (journal/run! {:final-check #(do (swap! calls conj %) nil)} machine)]
                        (is (= state (peek @calls))))))))
    (is (pos? (count @calls)))
    (is (true? (:hegel/inconclusive?
                (ex-data (error-of #(h/run-test! run-opts
                                      (fn [_]
                                        (journal/run! {:final-check
                                                       (fn [_] (throw (ex-info "unknown" {:hegel/inconclusive? true})))}
                                                      machine))))))))))

(deftest missed-rule-evidence-only-counts-valid-cases
  ;; Fixed selection histories make the never-selected branch deterministic.
  (doseq [[census? valid expected]
          [[true {:ineligible 7 :guard-rejected 2 :selected 2}
            "eligible at 0 of 7 sampled steps, selected 2, guard rejected 2"]
           [true {:eligible 7} "eligible at 7 of 7 sampled steps, selected 0"]
           [false {:selected 3 :assumption-rejected 3}
            "eligibility was not measured, selected 3, guard rejected 0, assumption rejected 3"]]]
    (let [summary (-> {}
                      (rule-coverage/record-case {:update {:applied 9 :eligible 10}} :invalid)
                      (rule-coverage/record-case {:update valid} :valid))
          result (rule-coverage/finish {:passed? true}
                                       {:census? census? :rules {:update {:min-applied 1}}}
                                       summary)
          output (with-out-str (report/run! (report/counting-runner) "coverage" (constantly result)))]
      (is (= :coverage-failed (:status result)))
      (is (.contains output expected)))))

(deftest guarding-journal-projection-preserves-confirmed-fixture
  (let [run (fn [guarded?]
              (let [calls (atom {})
                    result (h/run-test! (dissoc run-opts :phases)
                             (fn [_]
                               (journal/run! {}
                                 {:initial-state nil
                                  :rules [(stateful/rule :write
                                           (fn [_]
                                             (let [project! (fn []
                                                              (swap! calls update (h/final?) (fnil inc 0))
                                                              (journal/entry! {:input 42}))]
                                               (if guarded? (h/when-final (project!)) (project!)))
                                             (throw (ex-info "failed write" {:hegel/origin "write"}))))]})))]
                [@calls (journal/fixture (first (:failures result)))]))
        [eager-calls eager] (run false)
        [guarded-calls guarded] (run true)]
    (is (pos? (get eager-calls false 0)))
    (is (zero? (get guarded-calls false 0)))
    (is (pos? (get guarded-calls true 0)))
    (is (= [{:rule "write" :input 42}] eager guarded))))

(deftest machine-reports-eligible-but-unselected-rules
  (let [ids [:one :two :three]
        result (h/run-test! (assoc run-opts :stateful-step-count 1
                                   :stateful-coverage {:census? true
                                                       :rules (zipmap ids (repeat {:min-applied 1}))})
                 (fn [_] (stateful/run! {:initial-state 0 :rules (mapv #(stateful/rule % inc) ids)})))
        missed (remove :passed? (vals (get-in result [:stateful-coverage :checks])))]
    (is (= :coverage-failed (:status result)))
    (is (= 2 (count missed)))
    (is (every? #(= 1 (get-in % [:valid-counts :eligible])) missed))
    (is (every? #(zero? (get-in % [:valid-counts :selected] 0)) missed))))

(deftest final-check-minimum-counts-distinct-valid-cases
  (let [machine {:initial-state 0 :rules [(stateful/rule :tick inc)]}
        run (fn [opts]
              (h/run-test! (assoc run-opts :stateful-coverage {:min-final-checks 2})
                           (fn [_] (dotimes [_ 2] (journal/run! opts machine)))))
        result (run {:final-check identity})
        checks (get-in result [:stateful-coverage :final-checks])]
    (is (= :coverage-failed (:status result)))
    (is (= 1 (:valid-cases checks)))
    (is (= 2 (get-in checks [:other :completed])))
    (is (zero? (get-in (run {}) [:stateful-coverage :final-checks :valid-cases])))))

(deftest ratio-excludes-selections-with-false-guards
  (doseq [[eligible guard-passed expected] [[0 0 false] [10 1 false] [10 2 true]]]
    (let [summary (rule-coverage/record-case {} {:write {:eligible eligible :selected 20
                                                         :guard-passed guard-passed}} :valid)
          result (rule-coverage/finish {:passed? true}
                   {:census? true :rules {:write {:min-eligible 5 :min-selection-ratio 0.2}}}
                   summary)]
      (is (= expected (:passed? result)))))
  (is (:hegel/usage-error?
       (ex-data (error-of #(rule-coverage/validate!
                            {:stateful-coverage {:rules {:write {:min-selection-ratio 0.2}}}}))))))

(deftest passing-history-requires-complete-projections
  (doseq [[n opts reason] [[0 {} :expected-one-command-entry] [2 {} :expected-one-command-entry]
                            [1 {:max-bytes 2} :incomplete-journal]]]
    (let [error (error-of #(h/run-test! (assoc run-opts :stateful-step-count 1)
                            (fn [_]
                              (journal/history! opts {:initial-state nil
                                                     :rules [(stateful/rule :x
                                                              (fn [_] (dotimes [_ n] (journal/entry! {}))))]}))))]
      (is (= reason (:reason (ex-data error))))))
  (let [history {:events [{:rule "a"} {:rule "b" :outcome :ok} {:rule "c"}]}]
    (is (journal/covers? history [{:rule "a"} {:rule "c"}]))
    (is (not (journal/covers? history [{:rule "c"} {:rule "a"}])))
    (is (not (journal/covers? history [{:outcome nil}])))))

(deftest failing-final-comparison-retains-failure-and-capture-evidence
  (let [result (h/run-test! (assoc run-opts :stateful-coverage {:min-final-checks 1})
                 (fn [_] (journal/run! {:final-check (fn [_] (throw (ex-info "stale" {})))}
                                       {:initial-state nil :rules [(stateful/rule :idle identity)]})))
        checks (get-in result [:stateful-coverage :final-checks])]
    (is (= :failed (:status result)))
    (is (zero? (:valid-cases checks)))
    (is (pos? (get-in checks [:capture :failed] 0)))
    (is (pos? (get-in checks [:other :failed] 0)))))

(deftest equivalent-rule-ids-match-across-declarations-and-requirements
  (doseq [id [:store/write 'store/write "store/write"]]
    (let [r (h/run-test! (assoc run-opts :stateful-step-count 1
                                :stateful-coverage {:rules {id {:min-applied 1}}})
              (fn [_] (stateful/run! {:initial-state 0 :rules [(stateful/rule :store/write inc)]})))]
      (is (:passed? r))
      (is (= 1 (get-in r [:stateful-coverage :checks id :applied])))))
  (is (:hegel/usage-error?
       (ex-data (error-of #(rule-coverage/validate!
                            {:stateful-coverage {:rules {:x {:min-applied 1} "x" {:min-selected 1}}}}))))))

(deftest nested-plain-machine-cannot-supply-outer-command
  (doseq [explicit? [false true]]
    (let [seen (atom nil)
          inner {:initial-state nil :rules [(stateful/rule :inner (fn [_] (journal/entry! {})))]}
          run #(h/run-test! (assoc run-opts :stateful-step-count 1)
                 (fn [_] (reset! seen (journal/history! {}
                                       {:initial-state nil
                                        :rules [(stateful/rule :outer
                                                 (fn [_] (stateful/run! inner)
                                                   (when explicit? (journal/entry! {}))))]}))))]
      (if explicit?
        (do (is (:passed? (run))) (is (= [{:rule "outer"}] (:events @seen))))
        (is (= :expected-one-command-entry (:reason (ex-data (error-of run)))))))))

(deftest distinct-case-and-named-final-minima
  (let [opts (assoc run-opts :stateful-step-count 3
                    :stateful-coverage {:rules {"tick" {:min-applied 2 :min-applied-cases 2
                                                        :min-selected-cases 2}}
                                        :final-checks {:ingest 1 :sharing 1}})
        machine {:initial-state 0 :rules [(stateful/rule :tick inc)]}
        result (h/run-test! opts (fn [_] (dotimes [_ 2]
                                          (journal/run! {:final-check identity :final-check-id "ingest"} machine))))
        check (get-in result [:stateful-coverage :checks "tick"])
        named (get-in result [:stateful-coverage :final-checks :by-id])]
    (is (= :coverage-failed (:status result)))
    (is (= 1 (:applied-cases check) (:selected-cases check)))
    (is (<= 2 (:applied check)))
    (is (= 1 (get-in named [:ingest :valid-cases])))
    (is (zero? (get-in named [:sharing :valid-cases])))))

(deftest final-check-summary-when-switching-to-named-minima
  (let [run #(rule-coverage/finish {:passed? true} %
                                   {:final-checks {:valid-cases 2} :named-checks {"ingest" 2}})
        checks #(get-in % [:stateful-coverage :final-checks])
        named {:final-checks {:ingest 2 :sharing 1}}
        missing (run named)
        combined (run (assoc named :min-final-checks 2))
        output (with-out-str (report/run! (report/counting-runner) "coverage" (constantly missing)))]
    (is (true? (:passed? (checks (run {:final-checks {:ingest 2}})))))
    (is (false? (:passed? (checks missing))))
    (is (false? (get-in (checks missing) [:by-id :sharing :passed?])))
    (is (re-find #"Final check.*sharing" output))
    (is (not (re-find #"Final check completed in" output)))
    (is (true? (:passed? (checks combined))))
    (is (false? (get-in combined [:stateful-coverage :passed?])))
    (is (not (contains? (checks (run {})) :passed?)))))

(deftest correlated-scenarios-return-event-indexes
  (let [scenario [{:rule :insert} {:outcome :revised} {:outcome :stale}]
        events [{:rule "insert" :id 1} {:outcome :revised :id 2} {:outcome :stale :id 2}
                {:outcome :revised :id 1} {:outcome :stale :id 1}]
        match #(history/match-scenario {:events %} scenario :id)]
    (is (journal/covers? {:events (subvec events 0 3)} scenario))
    (is (= {:matched? false :indexes [0] :next-pattern {:outcome :revised}} (match (subvec events 0 3))))
    (is (= {:matched? true :indexes [0 3 4]} (match events)))
    (is (not (journal/covers-by? {:events events} scenario (constantly [nil nil]))))))

(defn- subsequences-with-indexes [events]
  (reduce (fn [choices i]
            (into choices (map #(conj % i) choices)))
          [[]] (range (count events))))

(deftest correlated-matcher-agrees-with-exhaustive-subsequences
  (let [keys [[:p 1] [:q 1] [:p nil]]
        alphabet (for [k keys, outcome [:ok :stale]] {:key k :outcome outcome})
        extend-histories (fn [histories] (for [events histories, e alphabet] (conj events e)))
        histories (mapcat identity (take 5 (iterate extend-histories [[]])))
        scenarios [[:ok :stale] [:ok :ok :stale] [:stale :ok]]]
    (doseq [events histories]
      (let [choices (for [indexes (subsequences-with-indexes events)
                          :let [selected (mapv events indexes)
                                ks (map :key selected)]
                          :when (or (empty? ks)
                                    (and (every? some? (first ks)) (apply = ks)))]
                      [indexes (mapv :outcome selected)])]
        (doseq [scenario scenarios]
          (let [patterns (mapv #(hash-map :outcome %) scenario)
                matches (for [[indexes outcomes] choices
                              :when (and (<= (count outcomes) (count scenario))
                                         (= outcomes (subvec scenario 0 (count outcomes))))]
                          indexes)
                longest (apply max (map count matches))
                result (history/match-scenario {:events events} patterns :key)]
            ;; Either entity is a valid witness when they tie.
            (is (and (= longest (count (:indexes result)))
                     (some #{(:indexes result)} matches)
                     (= (= longest (count scenario)) (:matched? result))
                     (= (get patterns longest) (:next-pattern result)))
                (pr-str [events patterns result]))))))))

(deftest history-ends-before-terminal-comparison
  (doseq [helper-id [:primary :other]]
    (let [seen (atom nil)
          machine (fn [rule outcome]
                    {:initial-state nil
                     :rules [(stateful/rule rule (fn [_] (journal/entry! {:outcome outcome})))]})
          result (h/run-test! (assoc run-opts :stateful-step-count 1)
                   (fn [_] (reset! seen (journal/history!
                                         {:final-check (fn [_] (stateful/run! (machine helper-id :helper)))}
                                         (machine :primary :recorded)))))]
      (is (:passed? result))
      (is (= [{:rule "primary" :outcome :recorded}] (:events @seen))))))

(deftest final-check-origin-overrides-and-unnamed-default
  (doseq [[opts details expected]
          [[{} {} "hegel.stateful/final-check"]
           [{:final-check-id :sharing} {:hegel/origin "app/custom"} "app/custom"]]]
    (let [result (h/run-test! (assoc run-opts :stateful-step-count 1)
                   (fn [_] (journal/run! (assoc opts :final-check (fn [_] (throw (ex-info "failed" details))))
                                         {:initial-state 0 :rules [(stateful/rule :tick inc)]})))]
      (is (= [expected] (mapv :origin (:failures result)))))))
