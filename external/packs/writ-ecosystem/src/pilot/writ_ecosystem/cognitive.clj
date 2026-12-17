(ns pilot.writ-ecosystem.cognitive
  "Run the same Cognitive Hydraulics laws and controls through either
  generated-law backend. The comparison is semantic, not stream-for-stream."
  (:require [hyd.impasse :as impasse]
            [hyd.impasse-spec]
            [hyd.memory :as memory]
            [hyd.memory-spec]
            [writ.generated :as generated]))

(def run-options {:test-cases 160 :seed 20260831})

(def priority-domains {:from :writ})

(def priority-refinement-domain
  {:kind :writ-refinement
   :type 'Prio
   :base 'Double
   :generate {:kind :range :min -1000.0 :max 1000.0}})

(def keyword-domain
  {:kind :keyword
   :min-size 1
   :max-size 20
   :alphabet :portable-identifier})

(def state-schema
  [:map-of {:max 1}
   [:enum :agent :room]
   [:map-of {:max 1}
    [:enum :slot :status]
    [:enum :empty :full]]])

(def op-schema
  [:map {:closed true}
   [:op [:enum :move :wait]]
   [:args
    [:map-of {:max 1}
     [:enum :from :to]
     [:enum :agent :room]]]])

(def memory-domains
  {'other-state-other-chunk
   {:malli
    [:map {:closed true}
     ['s state-schema]
     ['t state-schema]
     ['o op-schema]
     ['g [:enum :learn :recover]]
     ['u [:double {:min -2.0 :max 2.0}]]]}})

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Cognitive Hydraulics qualification failed: "
                         (name label))
                    {:label label :evidence evidence}))))

(defn- check-law [backend spec law domains coverage test-cases]
  (generated/check-laws
   spec
   (cond-> {:backend backend
            :target-mode :runtime
            :laws [law]
            :domains domains
            :law-coverage {law coverage}
            :run-options (assoc run-options :test-cases test-cases)}
     (= :hegel backend)
     (assoc :backend-options {:database "" :verbosity :quiet}))))

(defn- check-control [backend spec law domains test-cases]
  (generated/check-laws
   spec
   (cond-> {:backend backend
            :target-mode :runtime
            :laws [law]
            :domains domains
            :run-options (assoc run-options :test-cases test-cases)}
     (= :hegel backend)
     (assoc :backend-options {:database "" :verbosity :quiet}))))

(defn- coverage-summary [report]
  (let [coverage (get-in report [:runs 0 :law-coverage])
        counts (:counts coverage)]
    {:coverage-passed? (true? (:passed? coverage))
     :paths-reached?
     (every? pos? (map counts
                       [:hypothesis-true :hypothesis-false
                        :conclusion-checks]))}))

(defn- priority-domain-summary [report]
  {:writ-provenance?
   (= {:shape :bindings
       :source :writ
       :profile :portable-structural-v1
       :bindings [{:binding 'a :declared-type 'Keyword}
                  {:binding 'b :declared-type 'Keyword}
                  {:binding 'pa :declared-type 'Prio}
                  {:binding 'pb :declared-type 'Prio}]}
      (get-in report [:provenance :domains 'max-priority-wins]))})

(defn- memory-domain-summary [report]
  {:binding-map-provenance?
   (= {:shape :binding-map :kind :malli
       :bindings ['s 't 'o 'g 'u]}
      (get-in report
              [:provenance :domains 'other-state-other-chunk]))})

(defn- control-summary [report bindings premise?]
  (let [failure (get-in report [:runs 0 :failure])
        input (:input failure)
        validation (or (:domain failure) (:schema failure))]
    {:detected? (not (:ok report))
     :failed-status? (= :failed (:status report))
     :domain-valid? (true? (:valid? validation))
     :binding-keys-exact? (= (set bindings) (set (keys input)))
     :premise-retained? (boolean (and input (premise? input)))}))

(defn- writ-control-summary [report]
  (let [domain (get-in report [:runs 0 :failure :domain])
        bindings (:bindings domain)]
    {:derived-evidence?
     (= {:source :writ :basis :writ-evaluator :valid? true}
        (select-keys domain [:source :basis :valid?]))
     :binding-evidence?
     (= {'a {:valid? true :declared-type 'Keyword}
         'b {:valid? true :declared-type 'Keyword}
         'pa {:valid? true :declared-type 'Prio}
         'pb {:valid? true :declared-type 'Prio}}
        bindings)}))

(defn- require-native-priority-domains! [report]
  (let [domains (get-in report
                        [:backend-report :provenance :input-generators
                         :laws 'max-priority-wins :domains])
        expected [keyword-domain keyword-domain
                  priority-refinement-domain priority-refinement-domain]]
    (require! :priority-native-refinement-domains
              (= expected domains)
              {:expected expected :actual domains})))

(defn- semantic-summary [priority memory-run priority-control memory-control]
  {:priority
   {:law (merge {:passed? (true? (:ok priority))}
                (coverage-summary priority)
                (priority-domain-summary priority))
    :control
    (merge
     (control-summary priority-control ['a 'b 'pa 'pb]
                      (fn [input]
                        (and (not= (get input 'a) (get input 'b))
                             (> (get input 'pa) (get input 'pb)))))
     (writ-control-summary priority-control))}
   :memory
   {:law (merge {:passed? (true? (:ok memory-run))}
                (coverage-summary memory-run)
                (memory-domain-summary memory-run))
    :control
    (control-summary memory-control ['s 't 'o 'g 'u]
                     #(not= (get % 's) (get % 't)))}})

(defn qualify!
  "Qualify Writ-derived refinement and whole-binding domains under either backend.
  Returns raw reports for diagnostics and an engine-neutral summary for parity."
  [backend]
  (let [priority
        (check-law backend 'hyd.impasse-spec 'max-priority-wins
                   priority-domains
                   {:min-hypothesis-true 20
                    :min-hypothesis-false 5
                    :min-conclusion-checks 20}
                   160)
        memory-run
        (check-law backend 'hyd.memory-spec 'other-state-other-chunk
                   memory-domains
                   {:min-hypothesis-true 50
                    :min-hypothesis-false 5
                    :min-conclusion-checks 50
                    :max-discard-ratio 0.5}
                   200)
        priority-control
        (let [original impasse/decide]
          (with-redefs
           [impasse/decide
            (fn [preferences]
              (if-let [proposal (first preferences)]
                {:type :select :op (:op proposal)
                 :candidates [(:op proposal)]}
                (original preferences)))]
           (check-control backend 'hyd.impasse-spec 'max-priority-wins
                          priority-domains 160)))
        memory-control
        (with-redefs
         [memory/remember
          (fn [store chunk]
            (if (some #(and (= (:op %) (:op chunk))
                            (= (:goal %) (:goal chunk)))
                      (:chunks store))
              store
              (update store :chunks (fnil conj []) chunk)))]
         (check-control backend 'hyd.memory-spec 'other-state-other-chunk
                        memory-domains 200))
        summary (semantic-summary priority memory-run
                                  priority-control memory-control)]
    (doseq [[label passed?]
            (for [[subject results] summary
                  [kind checks] results
                  [check passed?] checks]
              [(keyword (str (name subject) "-" (name kind) "-"
                             (name check)))
               passed?])]
      (require! label passed? summary))
    (when (= :hegel backend)
      (require-native-priority-domains! priority)
      (require! :priority-control-replayed
                (true? (get-in priority-control
                               [:runs 0 :failure :reproduced?]))
                priority-control)
      (require! :memory-control-replayed
                (true? (get-in memory-control
                               [:runs 0 :failure :reproduced?]))
                memory-control))
    {:summary summary
     :reports {:priority priority :memory memory-run}
     :controls {:priority priority-control :memory memory-control}}))
