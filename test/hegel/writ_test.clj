(ns hegel.writ-test
  (:require [clojure.edn :as edn]
            [clojure.test :refer [deftest is testing]]
            [hegel.core :as h]
            [hegel.generator :as g]
            [hegel.stateful :as hs]
            [hegel.stateful.journal :as journal]
            [hegel.writ :as writ]))

(def history
  {:format :hegel/stateful-history
   :schema-version 1
   :stateful-step-count 50
   :rules [{:id "store/insert" :weight 1.0}
           {:id "store/revise" :weight 2.0}]
   :invariants ["receipt-consistent"]
   :max-entries 64
   :max-bytes 16384
   :events [{:rule "store/insert" :input nil :outcome :inserted
             :model-after {:revision 0}}
            {:rule "store/revise" :input {:expected 0} :outcome :updated
             :model-before {:revision 0} :model-after {:revision 1}}]})

(defn- error-of [f]
  (try (f) nil (catch Throwable error error)))

(defn- exception-info-suppression-supported? []
  (let [primary (ex-info "primary" {})
        secondary (ex-info "secondary" {})]
    (try
      (.addSuppressed ^Throwable primary ^Throwable secondary)
      (= [secondary] (vec (.getSuppressed ^Throwable primary)))
      (catch Throwable _ false))))

(def behaviour-plan
  {:writ/behaviour-execution-plan 1
   :spec 'example.signup-spec
   :target 'example.signup
   :graph {:id 'signup :kind :behaviour}
   :input {:id 'Int :active 'Bool}
   :check! (fn [input trace]
             (if (= input (:input trace))
               {:result :pass :status :ok}
               {:result :fail :status :input-mismatch}))})

(deftest behaviour-plans-derive-inputs-and-bracket-every-execution
  (let [events (atom [])
        compiled (writ/behavior-property
                  behaviour-plan
                  {:setup #(do (swap! events conj :setup) :fixture)
                   :execute (fn [fixture input]
                              (swap! events conj [fixture input])
                              {:input input})
                   :teardown #(swap! events conj [:teardown %])})
        input {:id 7 :active true}]
    (is (= :derived (get-in compiled [:provenance :input-generator :source])))
    (is (= :fixed-map
           (get-in compiled [:provenance :input-generator :domain :kind])))
    (with-redefs [h/draw! (fn [_ label]
                            (is (= "input" label))
                            input)]
      ((:property compiled) nil))
    (is (= [:setup [:fixture input] [:teardown :fixture]] @events))))

(deftest behaviour-failures-still-teardown-and-have-a-stable-origin
  (let [torn-down (atom [])
        compiled (writ/behavior-property
                  behaviour-plan
                  {:input-generator (g/just {:id 1 :active false})
                   :setup (constantly :fixture)
                   :execute (fn [_ _] {:input :wrong})
                   :teardown #(swap! torn-down conj %)})
        error (with-redefs [h/draw! (fn [& _] {:id 1 :active false})]
                (error-of #((:property compiled) nil)))]
    (is (= "hegel.writ/behaviour-mismatch"
           (:hegel/origin (ex-data error))))
    (is (= [:fixture] @torn-down))))

(deftest behaviour-teardown-does-not-hide-the-primary-counterexample
  (let [cleanup (ex-info "cleanup failed" {:phase :teardown})
        compiled (writ/behavior-property
                  behaviour-plan
                  {:input-generator (g/just {:id 1 :active false})
                   :execute (fn [_ _] {:input :wrong})
                   :teardown (fn [_] (throw cleanup))})
        error (with-redefs [h/draw! (fn [& _] {:id 1 :active false})]
                (error-of #((:property compiled) nil)))]
    (is (= "hegel.writ/behaviour-mismatch"
           (:hegel/origin (ex-data error))))
    (is (= (if (exception-info-suppression-supported?) [cleanup] [])
           (vec (.getSuppressed ^Throwable error))))))

(deftest behaviour-teardown-failure-propagates-after-successful-execution
  (let [cleanup (ex-info "cleanup failed" {:phase :teardown})
        compiled (writ/behavior-property
                  behaviour-plan
                  {:input-generator (g/just {:id 1 :active false})
                   :execute (fn [_ input] {:input input})
                   :teardown (fn [_] (throw cleanup))})
        error (with-redefs [h/draw! (fn [& _] {:id 1 :active false})]
                (error-of #((:property compiled) nil)))]
    (is (identical? cleanup error))))

(deftest behaviour-plans-require-an-executor
  (let [error (error-of #(writ/behavior-property behaviour-plan {}))]
    (is (= :missing-execute (:reason (ex-data error))))))

(deftest successful-history-is-a-lossless-writ-path-projection
  (let [trace (writ/history->trace history {:meta {:target 'store}})]
    (is (= 1 (:writ/trace trace)))
    (is (= {:source :hegel.stateful
            :kind :path
            :target 'store
            :hegel/history (dissoc history :events)}
           (:meta trace)))
    (is (= [] (:vars trace)))
    (is (nil? (:loop trace)))
    (is (= [{:kind :step :step 'store/insert
             :value (first (:events history))}
            {:kind :step :step 'store/revise
             :value (second (:events history))}]
           (:states trace)))
    (is (= trace (edn/read-string (pr-str trace))))))

(deftest invalid-histories-fail-before-projection
  (let [error (error-of #(writ/history->trace
                         (assoc history :schema-version 2)))]
    (is (:hegel/usage-error? (ex-data error)))
    (is (= :unsupported-format (:reason (ex-data error))))))

(deftest rule-step-mapping-must-be-readable-symbols-and-one-to-one
  (testing "the default rejects a Hegel ID that is not readable EDN"
    (let [bad (-> history
                  (assoc :rules [{:id "rule with spaces" :weight 1.0}])
                  (assoc :events [{:rule "rule with spaces"}]))
          error (error-of #(writ/history->trace bad))]
      (is (= :invalid-step (:reason (ex-data error))))))
  (testing "a caller can provide a stable safe mapping"
    (let [odd (-> history
                  (assoc :rules [{:id "rule with spaces" :weight 1.0}])
                  (assoc :events [{:rule "rule with spaces"}]))]
      (is (= 'counter/step
             (get-in (writ/history->trace odd {:rule->step (constantly 'counter/step)})
                     [:states 0 :step])))))
  (testing "two rules cannot collapse to one Writ step"
    (let [error (error-of #(writ/history->trace
                           history {:rule->step (constantly 'same)}))]
      (is (= :duplicate-steps (:reason (ex-data error))))))
  (testing "a custom step must also round-trip through EDN"
    (let [error (error-of #(writ/history->trace
                           history {:rule->step (constantly (symbol "bad step"))}))]
      (is (= :invalid-step (:reason (ex-data error)))))))

(deftest reserved-metadata-cannot-change-the-projection-contract
  (doseq [key [:source :kind :hegel/history :hegel/origin]]
    (let [error (error-of #(writ/history->trace history {:meta {key :override}}))]
      (is (= :reserved-meta-keys (:reason (ex-data error)))))))

(deftest metadata-must-be-portable-edn
  (let [error (error-of #(writ/history->trace history {:meta {:secret identity}}))]
    (is (= :invalid-meta (:reason (ex-data error))))))

(deftest failure-projection-uses-only-confirmed-projected-evidence
  (let [events [{:rule "store/insert" :input {:id 1} :outcome :inserted}]
        failure {:origin "store/durable"
                 :exception (ex-info "secret exception text" {})}
        trace (with-redefs [journal/fixture (fn [actual]
                                             (is (identical? failure actual))
                                             events)]
                (writ/failure->trace failure))]
    (is (= :counterexample (get-in trace [:meta :kind])))
    (is (= "store/durable" (get-in trace [:meta :hegel/origin])))
    (is (= events (mapv :value (:states trace))))
    (is (not (.contains (pr-str trace) "secret exception text")))))

(def turnstile-descriptor
  {:writ/graph-descriptors 1
   :spec 'example.turnstile-spec
   :target 'example.turnstile
   :graphs
   [{:id 'turnstile
     :kind :value-state
     :operation {:name 'step :target 'example.turnstile}
     :states [[:Locked] [:Unlocked] [:Broken]]
     :events [[:Coin] [:Push] [:Kick] [:Repair]]
     :start [:Locked]
     :final [[:Locked]]
     :default-transition :keep
     :rules [{:id [[:Locked] [:Coin]] :from [:Locked] :event [:Coin] :to [:Unlocked]}
             {:id [[:Locked] [:Kick]] :from [:Locked] :event [:Kick] :to [:Broken]}
             {:id [[:Unlocked] [:Push]] :from [:Unlocked] :event [:Push] :to [:Locked]}
             {:id [[:Unlocked] [:Kick]] :from [:Unlocked] :event [:Kick] :to [:Broken]}]
     :path-constraints {:before [[[:Locked] [:Unlocked]]]}
     :capabilities #{:stepwise :exhaustive-domain}}]})

(defn- turnstile-step [state event]
  (get { [[:Locked] [:Coin]] [:Unlocked]
         [[:Locked] [:Kick]] [:Broken]
         [[:Unlocked] [:Push]] [:Locked]
         [[:Unlocked] [:Kick]] [:Broken]}
       [state event] state))

(defn- repair-unlocks [state event]
  (if (= [:Repair] event) [:Unlocked] (turnstile-step state event)))

(def value-state-run-options
  {:seed 424242 :test-cases 50 :stateful-step-count 6 :database "" :verbosity :quiet})

(deftest value-state-descriptors-compile-to-ordinary-state-machines
  (let [resolved (atom [])
        compiled (writ/value-state-machine
                  turnstile-descriptor
                  {:resolve-operation (fn [operation]
                                        (swap! resolved conj operation)
                                        #'turnstile-step)})]
    (is (= [{:name 'step :target 'example.turnstile}] @resolved))
    (is (= [:Locked] (get-in compiled [:machine :initial-state])))
    (is (= ["writ/example.turnstile-spec/turnstile/event-0"
            "writ/example.turnstile-spec/turnstile/event-1"
            "writ/example.turnstile-spec/turnstile/event-2"
            "writ/example.turnstile-spec/turnstile/event-3"]
           (mapv :name (get-in compiled [:machine :rules]))))
    (is (= [{:rule "writ/example.turnstile-spec/turnstile/event-0" :event [:Coin]}
            {:rule "writ/example.turnstile-spec/turnstile/event-1" :event [:Push]}
            {:rule "writ/example.turnstile-spec/turnstile/event-2" :event [:Kick]}
            {:rule "writ/example.turnstile-spec/turnstile/event-3" :event [:Repair]}]
           (get-in compiled [:provenance :rule-events])))
    (is (= #{:all-state-event-pairs :final-reachability :path-constraints}
           (get-in compiled [:provenance :not-checked])))
    (is (:passed? (h/run-test! value-state-run-options
                               (fn [_] (hs/run! (:machine compiled))))))))

(deftest value-state-default-keeps-fail-with-structured-evidence-and-safe-journal
  (let [{:keys [machine]}
        (writ/value-state-machine turnstile-descriptor
                                  {:resolve-operation (constantly repair-unlocks)})
        result (h/run-test! value-state-run-options
                            (fn [_] (journal/run! {} machine)))
        failure (first (:failures result))
        data (ex-data (:exception failure))
        events (journal/fixture failure)]
    (is (= :failed (:status result)))
    (is (= "hegel.writ/value-state-mismatch" (:origin failure)))
    (is (= [:Repair] (:event data)))
    (is (= [:Locked] (:expected data)))
    (is (= [:Unlocked] (:actual data)))
    (is (false? (:listed? data)))
    (is (= :mismatch (:outcome (last events))))
    (is (every? #(every? #{:rule :outcome} (keys %)) events))))

(deftest value-state-operation-errors-remain-distinct
  (let [{:keys [machine]}
        (writ/value-state-machine
         turnstile-descriptor
         {:resolve-operation (constantly (fn [_ _] (throw (ex-info "target boom" {}))))})
        result (h/run-test! (assoc value-state-run-options :test-cases 1)
                            (fn [_] (journal/run! {} machine)))
        failure (first (:failures result))]
    (is (= "hegel.writ/value-state-operation" (:origin failure)))
    (is (= :threw (:outcome (last (journal/fixture failure)))))))

(deftest invalid-value-state-descriptors-fail-before-resolution
  (doseq [[reason descriptor opts]
          [[:unsupported-version (assoc turnstile-descriptor :writ/graph-descriptors 2) {}]
           [:duplicate-domain-value
            (assoc-in turnstile-descriptor [:graphs 0 :events]
                      [[:Coin] [:Coin]]) {}]
           [:duplicate-transition
            (update-in turnstile-descriptor [:graphs 0 :rules]
                       conj (first (get-in turnstile-descriptor [:graphs 0 :rules]))) {}]
           [:invalid-operation
            (assoc-in turnstile-descriptor [:graphs 0 :operation :target] 'other.target) {}]
           [:invalid-graph-id
            (assoc-in turnstile-descriptor [:graphs 0 :id] nil) {}]]]
    (let [calls (atom 0)
          error (error-of #(writ/value-state-machine
                            descriptor
                            (merge {:resolve-operation (fn [_] (swap! calls inc) turnstile-step)}
                                   opts)))]
      (is (= reason (:reason (ex-data error))))
      (is (zero? @calls)))))

(deftest false-is-a-valid-value-state-and-final
  (let [descriptor
        {:writ/graph-descriptors 1
         :spec 'example.boolean-spec
         :target 'example.boolean
         :graphs [{:id 'boolean
                   :kind :value-state
                   :operation {:name 'step :target 'example.boolean}
                   :states [true false]
                   :events [:toggle]
                   :start false
                   :final [false]
                   :default-transition :keep
                   :rules []
                   :capabilities #{:stepwise :exhaustive-domain}}]}
        compiled (writ/value-state-machine
                  descriptor {:resolve-operation (constantly (fn [state _] state))})]
    (is (false? (get-in compiled [:machine :initial-state])))
    (is (= :passed
           (:status (h/run-test! (assoc value-state-run-options :test-cases 1)
                                 (fn [_] (hs/run! (:machine compiled)))))))))

(deftest resolver-failures-retain-their-cause
  (let [cause (ex-info "missing target" {:private :detail})
        error (error-of #(writ/value-state-machine
                          turnstile-descriptor
                          {:resolve-operation (fn [_] (throw cause))}))]
    (is (= :operation-resolution-failed (:reason (ex-data error))))
    (is (identical? cause (ex-cause error)))))

(deftest resolver-must-return-an-operation-not-a-callable-data-value
  (let [error (error-of #(writ/value-state-machine
                          turnstile-descriptor
                          {:resolve-operation (constantly 'turnstile-step)}))]
    (is (= :invalid-resolved-operation (:reason (ex-data error))))))

(deftest resolved-operations-propagate-runner-control-signals
  (testing "assumption rejection remains a rejected rule"
    (let [{:keys [machine]}
          (writ/value-state-machine
           turnstile-descriptor
           {:resolve-operation (constantly (fn [_ _] (h/assume! false)))})
          result (h/run-test! (assoc value-state-run-options
                                     :test-cases 1 :stateful-step-count 1)
                              (fn [_] (hs/run! machine)))]
      (is (:passed? result))
      (is (not-any? #(= "hegel.writ/value-state-operation" (:origin %))
                    (:failures result)))))
  (testing "usage signals are not relabeled as operation defects"
    (let [{:keys [machine]}
          (writ/value-state-machine
           turnstile-descriptor
           {:resolve-operation
            (constantly (fn [_ _]
                          (throw (ex-info "bad setup" {:hegel/usage-error? true}))))})
          error (error-of #(h/run-test! (assoc value-state-run-options
                                               :test-cases 1 :stateful-step-count 1)
                                        (fn [_] (hs/run! machine))))]
      (is (:hegel/usage-error? (ex-data error)))
      (is (not= "hegel.writ/value-state-operation"
                (:hegel/origin (ex-data error)))))))

(deftest value-state-graph-selection-is-explicit-when-ambiguous
  (let [second-graph (assoc (first (:graphs turnstile-descriptor)) :id 'other)
        descriptor (update turnstile-descriptor :graphs conj second-graph)
        ambiguous (error-of #(writ/value-state-machine
                              descriptor {:resolve-operation (constantly turnstile-step)}))
        selected (writ/value-state-machine
                  descriptor {:graph 'other
                              :resolve-operation (constantly turnstile-step)})]
    (is (= :ambiguous-value-graph (:reason (ex-data ambiguous))))
    (is (= 'other (get-in selected [:provenance :graph])))))

(def type-state-descriptor
  {:writ/graph-descriptors 1
   :spec 'example.counter-spec
   :target 'example.counter
   :graphs
   [{:id 'counter
     :kind :type-state
     :states [{:id :low :type 'Low} {:id :high :type 'High}]
     :start [:low 'start-value]
     :final []
     :rules
     [{:id [:low 'step]
       :from :low
       :operation {:kind :target :name 'step :target 'example.counter
                   :arity 1 :state-position 0 :arguments []}
       :targets [:low :high]}
      {:id [:high 'step]
       :from :high
       :operation {:kind :target :name 'step :target 'example.counter
                   :arity 1 :state-position 0 :arguments []}
       :targets [:high]}]
     :invariants []
     :testing {:depth 3}
     :features #{}
     :execution :adapter-required
     :capabilities #{:declarative}}]})

(defn- type-state-plan [apply!]
  {:writ/state-graph-explorer-plan 1
   :descriptor type-state-descriptor
   :graph 'counter
   :initial {:state :low :value [:Low 0]}
   :max-steps 3
   :states #{:low :high}
   :rules [{:id "step"
            :operation {:kind :target :name 'step :target 'example.counter
                        :arity 1 :state-position 0 :arguments []}
            :from #{:low :high}
            :apply! apply!}]})

(defn- generated-type-state-plan [apply!]
  (let [operation {:kind :target :name 'step :target 'example.counter
                   :arity 2 :state-position 1
                   :arguments [{:kind :generated :type 'Int}]}
        descriptor (-> type-state-descriptor
                       (assoc-in [:graphs 0 :features] #{:generated-arguments})
                       (update-in [:graphs 0 :rules]
                                  (fn [rules]
                                    (mapv #(assoc % :operation operation) rules))))]
    {:writ/state-graph-explorer-plan 3
     :descriptor descriptor
     :graph 'counter
     :initial {:state :low :value [:Low 0]}
     :max-steps 3
     :states #{:low :high}
     :selection {:scope :complete :operations ['step] :omitted []}
     :rules [{:id "step"
              :operation operation
              :from #{:low :high}
              :apply! apply!}]}))

(deftest type-state-plans-compile-to-grouped-machines
  (let [compiled (writ/type-state-machine
                  (type-state-plan
                   (fn [{:keys [state value]}]
                     {:state state :value (update value 1 inc)})))]
    (is (= ["step"] (mapv :name (get-in compiled [:machine :rules]))))
    (is (= {:stateful-step-count 3} (:run-options compiled)))
    (is (= :writ/type-state (get-in compiled [:provenance :source])))
    (is (= #{:all-paths :final-reachability :writ-proof-obligations}
           (get-in compiled [:provenance :not-checked])))
    (is (:passed? (h/run-test! (assoc value-state-run-options
                                      :test-cases 1 :stateful-step-count 3)
                               (fn [_] (hs/run! (:machine compiled))))))))

(deftest selected-type-state-plans-retain-selection-provenance
  (let [plan (-> (type-state-plan identity)
                 (assoc :writ/state-graph-explorer-plan 2
                        :selection {:scope :complete
                                    :operations ['step]
                                    :omitted []}))
        compiled (writ/type-state-machine plan)]
    (is (= {:scope :complete :operations ['step] :omitted []}
           (get-in compiled [:provenance :selection])))
    (is (not (contains? (get-in compiled [:provenance :not-checked])
                        :omitted-operations)))
    (let [error (error-of #(writ/type-state-machine
                            (assoc-in plan [:selection :omitted] ['step])))]
      (is (= :invalid-selection (:reason (ex-data error)))))))

(deftest generated-type-state-arguments-are-drawn-without-entering-evidence
  (let [seen (atom [])
        compiled
        (writ/type-state-machine
         (generated-type-state-plan
          (fn [{:keys [state value]} arguments]
            (swap! seen conj arguments)
            {:state state :value (update value 1 + (first arguments))}))
         {:argument-generators {'step [(g/just 7)]}})
        result (h/run-test! (assoc value-state-run-options
                                   :test-cases 1 :stateful-step-count 1)
                            (fn [_] (journal/run! {} (:machine compiled))))
        provenance (:provenance compiled)]
    (is (:passed? result))
    (is (= [[7]] @seen))
    (is (= 3 (:plan-version provenance)))
    (is (= {:source :caller :operations {'step 1}}
           (:argument-generators provenance)))
    (is (= provenance (edn/read-string (pr-str provenance))))
    (is (not (re-find #"generator" (pr-str (get-in provenance [:rules 0])))))))

(deftest version-three-keeps-unary-callbacks-unary-in-mixed-plans
  (let [operation {:kind :target :name 'step :target 'example.counter
                   :arity 1 :state-position 0 :arguments []}
        plan (-> (generated-type-state-plan
                  (fn [{:keys [state value]}]
                    {:state state :value (update value 1 inc)}))
                 (assoc-in [:rules 0 :operation] operation)
                 (update-in [:descriptor :graphs 0 :rules]
                            (fn [rules]
                              (mapv #(assoc % :operation operation) rules))))
        compiled (writ/type-state-machine plan)
        result (h/run-test! (assoc value-state-run-options
                                   :test-cases 1 :stateful-step-count 1)
                            (fn [_] (hs/run! (:machine compiled))))]
    (is (:passed? result))))

(deftest generated-type-state-argument-options-fail-before-callbacks
  (let [calls (atom 0)
        plan (generated-type-state-plan
              (fn [state _] (swap! calls inc) state))]
    (doseq [[reason opts]
            [[:missing-argument-generators {}]
             [:unknown-argument-generators
              {:argument-generators {'step [(g/just 1)]
                                     'other [(g/just 2)]}}]
             [:argument-generator-count
              {:argument-generators {'step []}}]
             [:invalid-argument-generator
              {:argument-generators {'step [identity]}}]]]
      (let [error (error-of #(writ/type-state-machine plan opts))]
        (is (= reason (:reason (ex-data error))) (str reason))))
    (let [error (error-of #(writ/type-state-machine
                            (type-state-plan identity)
                            {:argument-generators {'step [(g/just 1)]}}))]
      (is (= :unsupported-argument-generators
             (:reason (ex-data error)))))
    (is (zero? @calls))))

(deftest generated-type-state-failures-keep-arguments-out-of-journals
  (let [{:keys [machine]}
        (writ/type-state-machine
         (generated-type-state-plan
          (fn [_ [argument]]
            (throw (ex-info "bad landing"
                            {:writ/error :invalid-landing
                             :reason :disallowed-state
                             :rule "step" :from :low :allowed [:high]
                             :matching-states [:low] :actual argument}))))
         {:argument-generators {'step [(g/just 37)]}})
        result (h/run-test! (assoc value-state-run-options
                                   :test-cases 1 :stateful-step-count 1)
                            (fn [_] (journal/run! {} machine)))
        failure (first (:failures result))]
    (is (= "hegel.writ/type-state-mismatch" (:origin failure)))
    (is (= [{:rule "step" :outcome :mismatch}]
           (journal/fixture failure)))
    (is (not (re-find #"37" (pr-str (journal/fixture failure)))))))

(deftest generated-type-state-arguments-shrink-and-replay
  (let [{:keys [machine]}
        (writ/type-state-machine
         (generated-type-state-plan
          (fn [{:keys [state value]} [argument]]
            (if (zero? argument)
              {:state state :value value}
              (throw (ex-info "argument-dependent landing"
                              {:writ/error :invalid-landing
                               :reason :disallowed-state
                               :rule "step" :from state :allowed [:high]
                               :matching-states [:low] :actual argument})))))
         {:argument-generators {'step [(g/integer -100 100)]}})
        result (h/run-test! (assoc value-state-run-options
                                   :seed 20261217
                                   :test-cases 20
                                   :stateful-step-count 1)
                            (fn [_] (journal/run! {} machine)))
        failure (first (:failures result))]
    (is (= :failed (:status result)))
    (is (= "hegel.writ/type-state-mismatch" (:origin failure)))
    (is (:reproduced? failure))
    (is (not (:caveat failure)))
    (is (= 1 (Math/abs (long (:actual (ex-data (:exception failure)))))))
    (is (= [{:rule "step" :outcome :mismatch}]
           (journal/fixture failure)))))

(deftest type-state-plan-failures-have-stable-origins-and-safe-journals
  (testing "invalid landings remain property failures"
    (let [{:keys [machine]}
          (writ/type-state-machine
           (type-state-plan
            (fn [_]
              (throw (ex-info "Writ landing"
                              {:writ/error :invalid-landing
                               :reason :disallowed-state
                               :rule "step" :from :low :allowed [:high]
                               :matching-states [:low] :actual [:Low 0]})))))
          result (h/run-test! (assoc value-state-run-options
                                     :test-cases 1 :stateful-step-count 1)
                              (fn [_] (journal/run! {} machine)))
          failure (first (:failures result))]
      (is (= "hegel.writ/type-state-mismatch" (:origin failure)))
      (is (= :disallowed-state (:reason (ex-data (:exception failure)))))
      (is (= [{:rule "step" :outcome :mismatch}]
             (journal/fixture failure)))))
  (testing "target exceptions are distinct and retain their Writ wrapper"
    (let [cause (ex-info "target secret" {:secret true})
          {:keys [machine]}
          (writ/type-state-machine
           (type-state-plan
            (fn [_]
              (throw (ex-info "Writ target"
                              {:writ/error :target-threw :rule "step" :from :low}
                              cause)))))
          result (h/run-test! (assoc value-state-run-options
                                     :test-cases 1 :stateful-step-count 1)
                              (fn [_] (journal/run! {} machine)))
          failure (first (:failures result))]
      (is (= "hegel.writ/type-state-operation" (:origin failure)))
      (is (some #(= {:secret true} (ex-data %))
                (take-while some? (iterate ex-cause (:exception failure)))))
      (is (= :threw (:outcome (last (journal/fixture failure))))))))

(deftest type-state-plan-usage-signals-abort-runs
  (let [{:keys [machine]}
        (writ/type-state-machine
         (type-state-plan
          (fn [_]
            (throw (ex-info "bad Writ callback input"
                            {:writ/usage-error? true :reason :invalid-current})))))
        error (error-of #(h/run-test! (assoc value-state-run-options
                                             :test-cases 1 :stateful-step-count 1)
                                      (fn [_] (hs/run! machine))))]
    (is (:hegel/usage-error? (ex-data error)))
    (is (= :invalid-current (:reason (ex-data error))))))

(deftest malformed-type-state-plans-fail-before-callbacks-run
  (let [calls (atom 0)
        plan (type-state-plan (fn [state] (swap! calls inc) state))
        error (error-of #(writ/type-state-machine
                          (assoc plan :states #{:low})))]
    (is (= :descriptor-states-mismatch (:reason (ex-data error))))
    (is (zero? @calls))))

(deftest type-state-plans-require-one-rule-per-operation
  (let [plan (type-state-plan identity)
        duplicate (assoc (first (:rules plan)) :id "step-again")
        error (error-of #(writ/type-state-machine
                          (update plan :rules conj duplicate)))]
    (is (= :duplicate-rule-operations (:reason (ex-data error))))))

(deftest wrapped-runner-control-signals-propagate-through-writ
  (doseq [[label control]
          [[:assumption (fn [] (h/assume! false))]
           [:usage (fn [] (throw (ex-info "setup" {:hegel/usage-error? true})))]]]
    (testing (name label)
      (let [{:keys [machine]}
            (writ/type-state-machine
             (type-state-plan
              (fn [_]
                (try (control)
                     (catch Throwable signal
                       (throw (ex-info "Writ target wrapper"
                                       {:writ/error :target-threw
                                        :rule "step" :from :low}
                                       signal)))))))]
        (if (= :assumption label)
          (let [result (h/run-test! (assoc value-state-run-options
                                           :test-cases 1 :stateful-step-count 1)
                                    (fn [_] (hs/run! machine)))]
            (is (:passed? result))
            (is (not-any? #(= "hegel.writ/type-state-operation" (:origin %))
                          (:failures result))))
          (let [error (error-of #(h/run-test! (assoc value-state-run-options
                                                     :test-cases 1
                                                     :stateful-step-count 1)
                                              (fn [_] (hs/run! machine))))]
            (is (:hegel/usage-error? (ex-data error)))))))))

(defn- law-plan [id bindings evaluate!]
  {:writ/law-execution-plan 1
   :spec 'shop.query-spec
   :target 'shop.query
   :laws [{:id id :bindings bindings :evaluate! evaluate!}]})

(defn- law-plan-v2 [id bindings logic types evaluate!]
  {:writ/law-execution-plan 2
   :spec 'shop.query-spec
   :target 'shop.query
   :types types
   :laws [{:id id :bindings bindings :logic {:kind logic}
           :evaluate! evaluate!}]})

(defn- law-plan-v3 [id bindings logic types evaluate!]
  {:writ/law-execution-plan 3
   :spec 'shop.query-spec
   :target 'shop.query
   :types types
   :laws [{:id id :bindings bindings :logic {:kind logic}
           :evaluate! evaluate!}]})

(def law-run-options
  {:test-cases 40 :seed 20261216 :database "" :verbosity :quiet})

(deftest writ-scalar-types-derive-native-hegel-inputs
  (let [plan (law-plan
              'commutes
              [{:name 'a :type 'Int} {:name 'b :type 'Int}]
              (fn [[a b]]
                {:result (if (= (+' a b) (+' b a)) :pass :fail)}))
        compiled (writ/law-properties plan {})
        result (h/run-test! law-run-options
                            (get-in compiled [:properties 0 :property]))]
    (is (:passed? result))
    (is (= :derived
           (get-in compiled
                   [:provenance :input-generators :laws 'commutes :source])))
    (is (= [{:kind :signed-integer
             :min -9223372036854775808N
             :max 9223372036854775807}
            {:kind :signed-integer
             :min -9223372036854775808N
             :max 9223372036854775807}]
           (get-in compiled
                   [:provenance :input-generators :laws 'commutes :domains])))
    (is (not-any? fn? (tree-seq coll? seq (:provenance compiled))))))

(deftest whole-input-overrides-support-correlated-law-bindings
  (let [equal-cases (atom 0)
        plan (law-plan
              'same-pair
              [{:name 'a :type 'Int} {:name 'b :type 'Int}]
              (fn [[a b]]
                (when (= a b) (swap! equal-cases inc))
                {:result :pass}))
        pair-generator (g/fmap (fn [x] [x x]) (g/integer -100 100))
        compiled (writ/law-properties
                  plan {:input-generators {'same-pair pair-generator}})
        result (h/run-test! law-run-options
                            (get-in compiled [:properties 0 :property]))]
    (is (:passed? result))
    (is (pos? @equal-cases))
    (is (= {:source :caller}
           (get-in compiled
                   [:provenance :input-generators :laws 'same-pair])))))

(deftest sparse-binding-overrides-compose-with-derived-bindings-in-law-order
  (let [seen (atom [])
        plan (law-plan
              'mixed-input
              [{:name 'n :type 'Int} {:name 'order :type 'Order}]
              (fn [values]
                (swap! seen conj values)
                {:result :pass}))
        compiled (writ/law-properties
                  plan {:binding-generators
                        {'mixed-input {'order (g/just :safe)}}})
        result (h/run-test! (assoc law-run-options :test-cases 20
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))
        provenance (get-in compiled
                           [:provenance :input-generators :laws 'mixed-input])]
    (is (:passed? result))
    (is (every? (fn [[n order]]
                  (and (integer? n) (= :safe order)))
                @seen))
    (is (= :mixed (:source provenance)))
    (is (= :derived (get-in provenance [:domains 0 :source])))
    (is (= :caller (get-in provenance [:domains 1 :source])))
    (is (= :signed-integer (get-in provenance [:domains 0 :kind])))))

(deftest all-binding-overrides-retain-declared-order-and-provenance
  (let [seen (atom nil)
        plan (law-plan
              'caller-bindings
              [{:name 'first :type 'First} {:name 'second :type 'Second}]
              (fn [values]
                (reset! seen values)
                {:result :pass}))
        compiled (writ/law-properties
                  plan {:binding-generators
                        {'caller-bindings
                         {'second (g/just :b) 'first (g/just :a)}}})
        result (h/run-test! (assoc law-run-options :test-cases 1)
                            (get-in compiled [:properties 0 :property]))
        provenance (get-in compiled
                           [:provenance :input-generators :laws
                            'caller-bindings])]
    (is (:passed? result))
    (is (= [:a :b] @seen))
    (is (= :caller-bindings (:source provenance)))
    (is (= [{:source :caller} {:source :caller}]
           (:domains provenance)))))

(deftest sparse-overrides-still-require-every-underived-binding
  (let [plan (law-plan
              'partly-supplied
              [{:name 'supplied :type 'Opaque}
               {:name 'missing :type 'Refined}]
              (constantly {:result :pass}))
        error (error-of
               #(writ/law-properties
                 plan {:binding-generators
                       {'partly-supplied {'supplied (g/just :value)}}}))]
    (is (= :missing-binding-generator (:reason (ex-data error))))
    (is (= 'partly-supplied (:law (ex-data error))))
    (is (= 'missing (:binding (ex-data error))))
    (is (= 'Refined (:declared-type (ex-data error))))
    (is (= :supply-binding-generator (:remedy (ex-data error))))))

(deftest sparse-binding-overrides-validate-identities-and-conflicts
  (let [plan (law-plan
              'mixed-input
              [{:name 'n :type 'Int} {:name 'order :type 'Order}]
              (constantly {:result :pass}))]
    (doseq [[opts reason]
            [[{:binding-generators
               {'unknown {'n (g/just 1)}}}
              :unknown-binding-generator-laws]
             [{:binding-generators
               {'mixed-input {'unknown (g/just 1)}}}
              :unknown-binding-generators]
             [{:binding-generators
               {'mixed-input {'n :not-a-generator}}}
              :invalid-binding-generator]
             [{:binding-generators {'mixed-input {}}}
              :empty-law-binding-generators]
             [{:input-generators
               {'mixed-input (g/tuple (g/just 1) (g/just :safe))}
               :binding-generators
               {'mixed-input {'order (g/just :safe)}}}
              :conflicting-input-generators]]]
      (is (= reason (:reason (ex-data (error-of #(writ/law-properties
                                                  plan opts)))))))))

(deftest writ-law-failures-carry-the-minimized-binding-environment
  (let [plan (law-plan
              'not-seven
              [{:name 'n :type 'Int}]
              (fn [[n]]
                (if (= 7 n)
                  {:result :fail :detail [['n "was seven"]]}
                  {:result :pass})))
        compiled (writ/law-properties
                  plan {:input-generators
                        {'not-seven (g/tuple (g/just 7))}})
        result (h/run-test! (assoc law-run-options :test-cases 1)
                            (get-in compiled [:properties 0 :property]))
        error (-> result :final first :exception)]
    (is (= :failed (:status result)))
    (is (= 'not-seven (:writ/law (ex-data error))))
    (is (= {'n 7} (:input (ex-data error))))
    (is (= "hegel.writ/law-failed/shop.query-spec/not-seven"
           (:hegel/origin (ex-data error))))))

(deftest unsupported-binder-types-ask-for-an-explicit-input-generator
  (let [plan (law-plan 'custom [{:name 'x :type 'Order}]
                       (constantly {:result :pass}))
        error (error-of #(writ/law-properties plan {}))]
    (is (= :missing-input-generator (:reason (ex-data error))))
    (is (= ['Order] (:types (ex-data error))))))

(deftest writ-v2-data-descriptors-derive-application-values
  (let [seen (atom #{})
        types {'Life {:kind :data :parameters []
                      :constructors [{:tag :Running :fields []}
                                     {:tag :Dead :fields []}]}
               'Event {:kind :data :parameters []
                       :constructors [{:tag :Mail :fields []}
                                      {:tag :Exit :fields []}]}}
        plan (law-plan-v2
              'life-law
              [{:name 'life :type 'Life} {:name 'event :type 'Event}]
              :unconditional types
              (fn [values]
                (swap! seen conj values)
                {:result :pass :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 80
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))]
    (is (:passed? result))
    (is (= #{[[:Running] [:Mail]] [[:Running] [:Exit]]
             [[:Dead] [:Mail]] [[:Dead] [:Exit]]}
           @seen))
    (is (= :writ-data
           (get-in compiled [:provenance :input-generators :laws 'life-law
                             :domains 0 :kind])))
    (is (= 2 (get-in compiled [:provenance :plan-version])))))

(def prio-refinement
  {:kind :refinement
   :base 'Double
   :generate {:kind :range :min -1000.0 :max 1000.0}})

(defn- bounded-priority? [value]
  (and (double? value)
       (= value value)
       (< ##-Inf value ##Inf)
       (<= -1000.0 value 1000.0)))

(deftest writ-v3-refinement-ranges-derive-finite-native-doubles
  (let [seen (atom [])
        plan (law-plan-v3
              'priority-law
              [{:name 'pa :type 'Prio} {:name 'pb :type 'Prio}]
              :unconditional {'Prio prio-refinement}
              (fn [values]
                (swap! seen conj values)
                {:result :pass :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 80
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))
        domains (get-in compiled
                        [:provenance :input-generators :laws
                         'priority-law :domains])]
    (is (:passed? result))
    (is (seq @seen))
    (is (every? #(every? bounded-priority? %) @seen))
    (is (= [{:kind :writ-refinement
             :type 'Prio
             :base 'Double
             :generate {:kind :range :min -1000.0 :max 1000.0}}
            {:kind :writ-refinement
             :type 'Prio
             :base 'Double
             :generate {:kind :range :min -1000.0 :max 1000.0}}]
           domains))
    (is (= 3 (get-in compiled [:provenance :plan-version])))
    (is (not-any? fn? (tree-seq coll? seq (:provenance compiled))))))

(deftest writ-v3-refinements-compose-through-data-and-collections
  (let [seen (atom [])
        types {'Prio prio-refinement
               'Offer {:kind :data :parameters []
                       :constructors [{:tag :Offer :fields ['Prio]}]}}
        plan (law-plan-v3
              'offers-law [{:name 'offers :type '(List Offer)}]
              :unconditional types
              (fn [[offers]]
                (swap! seen conj offers)
                {:result :pass :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 100
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))]
    (is (:passed? result))
    (is (some seq @seen))
    (is (every? (fn [offers]
                  (every? #(and (= :Offer (first %))
                                (bounded-priority? (second %)))
                          offers))
                @seen))
    (is (= :writ-refinement
           (get-in compiled
                   [:provenance :input-generators :laws 'offers-law
                    :domains 0 :item :constructors 0 :fields 0 :kind])))))

(def proposal-refinement
  {:kind :refinement
   :base {:op 'Keyword :priority 'Prio}
   :generate {:kind :base}})

(deftest writ-v3-transparent-refinements-reuse-structural-base-domains
  (let [seen (atom [])
        types {'Prio prio-refinement 'Proposal proposal-refinement}
        plan (law-plan-v3
              'proposal-law
              [{:name 'proposal :type 'Proposal}
               {:name 'proposals :type '(List Proposal)}]
              :unconditional types
              (fn [values]
                (swap! seen conj values)
                {:result :pass :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 100
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))
        domains (get-in compiled
                        [:provenance :input-generators :laws
                         'proposal-law :domains])
        valid? (fn [proposal]
                 (and (= #{:op :priority} (set (keys proposal)))
                      (keyword? (:op proposal))
                      (bounded-priority? (:priority proposal))))]
    (is (:passed? result))
    (is (seq @seen))
    (is (every? (fn [[proposal proposals]]
                  (and (valid? proposal) (every? valid? proposals)))
                @seen))
    (is (some (comp seq second) @seen))
    (is (= {:kind :writ-refinement
            :type 'Proposal
            :base {:op 'Keyword :priority 'Prio}
            :generate {:kind :base}
            :base-domain
            {:kind :fixed-map
             :fields
             {:op {:kind :keyword :min-size 1 :max-size 20
                   :alphabet :portable-identifier}
              :priority {:kind :writ-refinement
                         :type 'Prio
                         :base 'Double
                         :generate {:kind :range
                                    :min -1000.0 :max 1000.0}}}}}
           (first domains)))
    (is (= (first domains) (get-in domains [1 :item])))))

(deftest writ-v3-transparent-refinement-failures-shrink-through-the-base
  (let [types {'Prio prio-refinement 'Proposal proposal-refinement}
        plan (law-plan-v3
              'planted-proposals
              [{:name 'proposals :type '(List Proposal)}]
              :unconditional types
              (fn [[proposals]]
                (if (seq proposals)
                  {:result :fail :path :unconditional}
                  {:result :pass :path :unconditional})))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 100)
                            (get-in compiled [:properties 0 :property]))
        minimized (get-in (-> result :final first :exception ex-data)
                          [:input 'proposals])]
    (is (= :failed (:status result)))
    (is (seq minimized))
    (is (every? #(and (keyword? (:op %))
                      (bounded-priority? (:priority %)))
                minimized))))

(deftest writ-v3-transparent-refinement-cycles-fail-closed
  (let [types {'First {:kind :refinement :base 'Second
                       :generate {:kind :base}}
               'Second {:kind :refinement :base 'First
                        :generate {:kind :base}}}
        plan (law-plan-v3
              'cyclic-alias [{:name 'value :type 'First}]
              :unconditional types
              (constantly {:result :pass :path :unconditional}))
        error (error-of #(writ/law-properties plan {}))]
    (is (= :unsupported-automatic-generator (:reason (ex-data error))))
    (is (= 'cyclic-alias (:law (ex-data error))))))

(deftest writ-v3-refinement-overrides-retain-precedence
  (let [seen-sparse (atom [])
        seen-whole (atom [])
        sparse-plan (law-plan-v3
                     'sparse-priority
                     [{:name 'n :type 'Int} {:name 'p :type 'Prio}]
                     :unconditional {'Prio prio-refinement}
                     (fn [values]
                       (swap! seen-sparse conj values)
                       {:result :pass :path :unconditional}))
        sparse (writ/law-properties
                sparse-plan
                {:binding-generators
                 {'sparse-priority {'p (g/just 7.25)}}})
        sparse-result (h/run-test! (assoc law-run-options :test-cases 10
                                          :phases [:generate])
                                   (get-in sparse [:properties 0 :property]))
        whole-plan (law-plan-v3
                    'whole-priority [{:name 'p :type 'Prio}]
                    :unconditional {'Prio prio-refinement}
                    (fn [values]
                      (reset! seen-whole values)
                      {:result :pass :path :unconditional}))
        whole (writ/law-properties
               whole-plan
               {:input-generators
                {'whole-priority (g/tuple (g/just 9.5))}})
        whole-result (h/run-test! (assoc law-run-options :test-cases 1)
                                  (get-in whole [:properties 0 :property]))]
    (is (:passed? sparse-result))
    (is (every? (fn [[n p]] (and (integer? n) (= 7.25 p))) @seen-sparse))
    (is (= :mixed (get-in sparse [:provenance :input-generators :laws
                                  'sparse-priority :source])))
    (is (= :caller (get-in sparse [:provenance :input-generators :laws
                                   'sparse-priority :domains 1 :source])))
    (is (:passed? whole-result))
    (is (= [9.5] @seen-whole))
    (is (= {:source :caller}
           (get-in whole [:provenance :input-generators :laws
                          'whole-priority])))))

(deftest writ-v3-sparse-overrides-identify-an-underived-sibling
  (let [plan (law-plan-v3
              'partly-described
              [{:name 'priority :type 'Prio}
               {:name 'opaque :type 'Opaque}]
              :unconditional {'Prio prio-refinement}
              (constantly {:result :pass :path :unconditional}))
        error (error-of
               #(writ/law-properties
                 plan {:binding-generators
                       {'partly-described {'priority (g/just 1.0)}}}))]
    (is (= :missing-binding-generator (:reason (ex-data error))))
    (is (= 'partly-described (:law (ex-data error))))
    (is (= 'opaque (:binding (ex-data error))))
    (is (= 'Opaque (:declared-type (ex-data error))))
    (is (= :supply-binding-generator (:remedy (ex-data error))))))

(deftest writ-v3-refinement-failures-shrink-inside-the-declared-range
  (let [plan (law-plan-v3
              'planted-priority [{:name 'p :type 'Prio}]
              :unconditional {'Prio prio-refinement}
              (fn [[p]]
                (when-not (bounded-priority? p)
                  (throw (ex-info "invalid refined priority" {})))
                {:result :fail :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 10)
                            (get-in compiled [:properties 0 :property]))
        minimized (get-in (-> result :final first :exception ex-data)
                          [:input 'p])]
    (is (= :failed (:status result)))
    (is (bounded-priority? minimized))))

(deftest writ-v3-validates-refinement-descriptors-before-execution
  (let [valid (:generate prio-refinement)
        descriptors
        [{:kind :refinement :base 'Double :generate (dissoc valid :max)}
         {:kind :refinement :base 'Double
          :generate (assoc valid :extra true)}
         {:kind :refinement :base 'Double
          :generate (assoc valid :kind :elements)}
         {:kind :refinement :base 'Int :generate valid}
         {:kind :refinement :base 'Double
          :generate (assoc valid :min ##NaN)}
         {:kind :refinement :base 'Double
          :generate (assoc valid :max ##Inf)}
         {:kind :refinement :base 'Double
          :generate {:kind :range :min 2.0 :max 1.0}}
         {:kind :refinement :base {:priority 'Prio}
          :generate {:kind :base :extra true}}
         (assoc prio-refinement :extra true)]]
    (doseq [descriptor descriptors]
      (let [plan (law-plan-v3
                  'invalid-priority [{:name 'p :type 'Prio}]
                  :unconditional {'Prio descriptor}
                  (constantly {:result :pass :path :unconditional}))
            error (error-of #(writ/law-properties plan {}))]
        (is (= :invalid-refinement-descriptor
               (:reason (ex-data error))))
        (is (= 'Prio (:declared-type (ex-data error))))))
    (let [plan (law-plan-v2
                'old-plan [{:name 'p :type 'Prio}]
                :unconditional {'Prio prio-refinement}
                (constantly {:result :pass :path :unconditional}))]
      (is (= :invalid-type-descriptor
             (-> (error-of #(writ/law-properties plan {}))
                 ex-data :reason))))))

(deftest writ-v2-data-descriptors-derive-constructor-fields-and-type-arguments
  (let [values (atom [])
        types {'Box {:kind :data :parameters ['a]
                     :constructors [{:tag :Box :fields ['a]}]}}
        plan (law-plan-v2
              'boxed-int
              [{:name 'box :type '(Box Int)}]
              :unconditional types
              (fn [[box]]
                (swap! values conj box)
                {:result :pass :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 10
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))]
    (is (:passed? result))
    (is (every? #(and (= :Box (first %)) (integer? (second %))) @values))
    (is (= '(Box Int)
           (get-in compiled [:provenance :input-generators :laws 'boxed-int
                             :domains 0 :type])))))

(deftest law-and-behaviour-plans-share-portable-structural-generators
  (let [seen (atom [])
        plan (law-plan-v2
              'structural-inputs
              [{:name 'numbers :type '(List Nat)}
               {:name 'request :type {:day 'String :ids '(Vec Nat)}}
               {:name 'note :type '(Opt String)}]
              :unconditional {}
              (fn [values]
                (swap! seen conj values)
                {:result :pass :path :unconditional}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 30
                                   :phases [:generate])
                            (get-in compiled [:properties 0 :property]))
        domains (get-in compiled
                        [:provenance :input-generators :laws
                         'structural-inputs :domains])]
    (is (:passed? result))
    (is (seq @seen))
    (is (every? (fn [[numbers request note]]
                  (and (sequential? numbers)
                       (every? #(and (integer? %) (not (neg? %))) numbers)
                       (= #{:day :ids} (set (keys request)))
                       (string? (:day request))
                       (vector? (:ids request))
                       (every? #(and (integer? %) (not (neg? %))) (:ids request))
                       (or (nil? note) (string? note))))
                @seen))
    (is (= [:list :fixed-map :string]
           [(get-in domains [0 :kind])
            (get-in domains [1 :kind])
            (get-in domains [2 :kind])]))
    (is (true? (get-in domains [2 :optional?])))))

(deftest direct-recursive-writ-data-derives-and-shrinks-natively
  (letfn [(tree? [value]
            (case (first value)
              :Leaf (and (= 2 (count value))
                         (integer? (second value)))
              :Node (and (= 3 (count value))
                         (tree? (second value))
                         (tree? (nth value 2)))
              false))]
    (let [seen (atom [])
          types {'Tree {:kind :data :parameters ['a]
                        :constructors
                        [{:tag :Leaf :fields ['a]}
                         {:tag :Node :fields ['(Tree a) '(Tree a)]}]}}
          plan (law-plan-v2
                'tree-law [{:name 'tree :type '(Tree Int)}]
                :unconditional types
                (fn [[tree]]
                  (swap! seen conj tree)
                  {:result :pass :path :unconditional}))
          compiled (writ/law-properties plan {})
          result (h/run-test! (assoc law-run-options :test-cases 100
                                     :phases [:generate])
                              (get-in compiled [:properties 0 :property]))
          domain (get-in compiled
                         [:provenance :input-generators :laws 'tree-law
                          :domains 0])]
      (is (:passed? result))
      (is (every? tree? @seen))
      (is (some #(= :Node (first %)) @seen))
      (is (true? (:recursive? domain)))
      (is (= {:kind :recursive-reference :type '(Tree Int)}
             (get-in domain [:constructors 1 :fields 0]))))))

(deftest parameter-changing-and-mutual-recursion-fail-without-recursing
  (doseq [[type types]
          ['((Grow Int)
             {Grow {:kind :data :parameters [a]
                    :constructors [{:tag :Stop :fields []}
                                   {:tag :More :fields [(Grow (List a))]}]}})
           '(Left
             {Left {:kind :data :parameters []
                    :constructors [{:tag :ToRight :fields [Right]}]}
              Right {:kind :data :parameters []
                     :constructors [{:tag :ToLeft :fields [Left]}]}})]]
    (let [plan (law-plan-v2
                'recursive-law [{:name 'value :type type}]
                :unconditional types
                (constantly {:result :pass :path :unconditional}))
          error (error-of #(writ/law-properties plan {}))]
      (is (= :unsupported-automatic-generator (:reason (ex-data error))))
      (is (= :recursive-record-or-unsupported-type-form
             (:limitation (ex-data error)))))))

(deftest uninhabited-writ-data-is-valid-but-cannot-be-generated
  (let [types {'Never {:kind :data :parameters [] :constructors []}}
        plan (law-plan-v2 'impossible [{:name 'value :type 'Never}]
                          :unconditional types
                          (constantly {:result :pass :path :unconditional}))
        error (error-of #(writ/law-properties plan {}))]
    (is (= :unsupported-automatic-generator (:reason (ex-data error))))
    (is (= :uninhabited-data (:limitation (ex-data error))))
    (is (= :supply-input-generator (:remedy (ex-data error))))))

(deftest derived-data-fields-shrink-inside-a-valid-tagged-constructor
  (let [types {'Counter {:kind :data :parameters []
                         :constructors [{:tag :Count :fields ['Int]}]}}
        plan (law-plan-v2
              'counterexample
              [{:name 'counter :type 'Counter}]
              :unconditional types
              (fn [[counter]]
                ;; The original Writ evaluator independently validates this
                ;; shape before returning its planted failure.
                (when-not (and (= :Count (first counter))
                               (= 2 (count counter))
                               (integer? (second counter)))
                  (throw (ex-info "invalid derived Writ value" {})))
                {:result :fail :path :unconditional
                 :detail [['counter "planted failure"]]}))
        compiled (writ/law-properties plan {})
        result (h/run-test! (assoc law-run-options :test-cases 20)
                            (get-in compiled [:properties 0 :property]))
        error (-> result :final first :exception)]
    (is (= :failed (:status result)))
    (is (= {'counter [:Count 0]} (:input (ex-data error))))))

(deftest implication-coverage-counts-only-generation-phase-semantic-paths
  (let [plan (law-plan-v2
              'positive-is-nonzero
              [{:name 'n :type 'Int}]
              :implication {}
              (fn [[n]]
                (if (pos? n)
                  {:result :pass :path :hypothesis-true}
                  {:result :discard :path :hypothesis-false})))
        compiled (writ/law-properties
                  plan {:input-generators
                        {'positive-is-nonzero
                         (g/tuple (g/integer -10 10))}})
        property (get-in compiled [:properties 0])
        result (h/run-test! (assoc law-run-options :test-cases 30
                                   :phases [:generate] :observations? true)
                            (:property property))
        evidence (writ/law-coverage
                  property result
                  {:min-hypothesis-true 30
                   :min-hypothesis-false 1
                   :min-conclusion-checks 30
                   :max-discard-ratio 0.95})]
    (is (:passed? result))
    (is (:confirmed? evidence))
    (is (:passed? evidence))
    (is (= 30 (get-in evidence [:counts :hypothesis-true])))
    (is (pos? (get-in evidence [:counts :hypothesis-false])))
    (is (= 30 (get-in evidence [:counts :conclusion-passed])))
    (is (zero? (get-in evidence [:counts :conclusion-failed])))))

(deftest law-coverage-rejects-mixed-exploration-and-invalid-path-metadata
  (let [bad-plan (law-plan-v2
                  'bad-path [{:name 'n :type 'Int}] :implication {}
                  (constantly {:result :pass :path :hypothesis-false}))
        bad (writ/law-properties
             bad-plan {:input-generators {'bad-path (g/tuple (g/just 1))}})
        bad-error (error-of #(h/run-test! (assoc law-run-options :test-cases 1)
                                          (get-in bad [:properties 0 :property])))
        good-plan (law-plan-v2
                   'good-path [{:name 'n :type 'Int}] :implication {}
                   (constantly {:result :pass :path :hypothesis-true}))
        good (writ/law-properties
              good-plan {:input-generators {'good-path (g/tuple (g/just 1))}})
        mixed-result (h/run-test! (assoc law-run-options :test-cases 1
                                        :observations? true)
                                  (get-in good [:properties 0 :property]))]
    (is (= :invalid-evaluator-path (-> bad-error ex-data :reason)))
    (is (= :law-coverage-requires-generation-only
           (-> (error-of #(writ/law-coverage
                           (get-in good [:properties 0]) mixed-result
                           {:min-conclusion-checks 1}))
               ex-data :reason)))))

(deftest law-coverage-requires-meaningful-logic-specific-obligations
  (let [plan (law-plan-v2
              'total [{:name 'n :type 'Int}] :unconditional {}
              (constantly {:result :pass :path :unconditional}))
        compiled (writ/law-properties
                  plan {:input-generators {'total (g/tuple (g/just 1))}})
        property (get-in compiled [:properties 0])
        result (h/run-test! (assoc law-run-options :test-cases 2
                                   :phases [:generate] :observations? true)
                            (:property property))]
    (is (= :invalid-law-coverage
           (-> (error-of #(writ/law-coverage property result {}))
               ex-data :reason)))
    (doseq [requirements [{:min-hypothesis-true 1}
                          {:min-hypothesis-false 1}
                          {:max-discard-ratio 0.5}]]
      (is (= :inapplicable-law-coverage
             (-> (error-of #(writ/law-coverage property result requirements))
                 ex-data :reason))))
    (is (:passed? (writ/law-coverage
                   property result {:min-conclusion-checks 1})))
    (let [label (get (::writ/path-labels property) :unconditional)
          forged (assoc-in result
                           [:observations :exploration :events label :overrun]
                           1)]
      (is (= :invalid-law-observations
             (-> (error-of #(writ/law-coverage
                             property forged {:min-conclusion-checks 1}))
                 ex-data :reason))))))

(deftest law-coverage-detects-forged-paths-and-unrelated-results
  (let [labels (atom nil)
        plan (law-plan-v2
              'guarded [{:name 'n :type 'Int}] :implication {}
              (fn [_]
                ;; Simulate an untrusted callback trying to forge the other
                ;; semantic path in the same completed case.
                (when-let [label (:hypothesis-false @labels)]
                  (h/event! label))
                {:result :pass :path :hypothesis-true}))
        compiled (writ/law-properties
                  plan {:input-generators {'guarded (g/tuple (g/just 1))}})
        property (get-in compiled [:properties 0])
        _ (reset! labels (::writ/path-labels property))
        result (h/run-test! (assoc law-run-options :test-cases 2
                                   :phases [:generate] :observations? true)
                            (:property property))
        unrelated-plan (law-plan-v2
                        'other [{:name 'n :type 'Int}] :implication {}
                        (constantly {:result :pass :path :hypothesis-true}))
        unrelated (writ/law-properties
                   unrelated-plan
                   {:input-generators {'other (g/tuple (g/just 1))}})
        unrelated-property (get-in unrelated [:properties 0])
        unrelated-result
        (h/run-test! (assoc law-run-options :test-cases 2
                            :phases [:generate] :observations? true)
                     (:property unrelated-property))]
    (is (not-any? #(and (string? %) (.startsWith ^String % "writ.law.internal/"))
                  (tree-seq coll? seq (:provenance compiled))))
    (is (= :invalid-law-observations
           (-> (error-of #(writ/law-coverage
                           property result {:min-hypothesis-true 1}))
               ex-data :reason)))
    (is (= :invalid-law-observations
           (-> (error-of #(writ/law-coverage
                           property unrelated-result
                           {:min-hypothesis-true 1}))
               ex-data :reason)))))
