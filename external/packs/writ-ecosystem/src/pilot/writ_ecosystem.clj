(ns pilot.writ-ecosystem
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [expr.core]
            [expr.core-spec]
            [hyd.impasse :as impasse]
            [hyd.impasse-spec]
            [hyd.memory :as memory]
            [hyd.memory-spec]
            [stack.core :as stack]
            [stack.core-spec]
            [writ.generated :as generated]
            [writ.hegel :as writ-hegel]))

(def run-options {:test-cases 160 :seed 20260831})

(def backend-options {:database "" :verbosity :quiet})

(def priority-domains
  {'max-priority-wins
   {:malli
    [:map {:closed true}
     ['a [:enum :a :b :c :x]]
     ['b [:enum :a :b :c :x]]
     ['pa [:double {:min -20.0 :max 20.0}]]
     ['pb [:double {:min -20.0 :max 20.0}]]]}})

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
    (throw (ex-info (str "Writ ecosystem pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- source-digests []
  {:cognitive-hydraulics (System/getenv "PILOT_COGNITIVE_SPEC_SHA256")
   :cognitive-hydraulics-memory
   (System/getenv "PILOT_COGNITIVE_MEMORY_SPEC_SHA256")
   :writ-vs-tdd-expr (System/getenv "PILOT_WRIT_VS_TDD_EXPR_SPEC_SHA256")
   :writ-vs-tdd-stack (System/getenv "PILOT_WRIT_VS_TDD_STACK_SPEC_SHA256")})

(defn- stable-run [run]
  (cond-> (select-keys run [:law :ok :status :law-coverage])
    (:law-coverage run) (update :law-coverage dissoc :result)))

(defn- qualify []
  (let [priority
        (generated/check-laws
         'hyd.impasse-spec
         {:backend :hegel
          :target-mode :runtime
          :laws ['max-priority-wins]
          :domains priority-domains
          :law-coverage
          {'max-priority-wins {:min-hypothesis-true 20
                               :min-hypothesis-false 5
                               :min-conclusion-checks 20}}
          :run-options run-options
          :backend-options backend-options})
        memory-run
        (generated/check-laws
         'hyd.memory-spec
         {:backend :hegel
          :target-mode :runtime
          :laws ['other-state-other-chunk]
          :domains memory-domains
          :law-coverage
          {'other-state-other-chunk {:min-hypothesis-true 50
                                     :min-hypothesis-false 5
                                     :min-conclusion-checks 50
                                     :max-discard-ratio 0.5}}
          :run-options (assoc run-options :test-cases 200)
          :backend-options backend-options})
        simplify
        (writ-hegel/check-laws
         'expr.core-spec
         {:laws ['simplifying-twice-is-simplifying-once]
          :law-coverage
          {'simplifying-twice-is-simplifying-once
           {:min-conclusion-checks 100}}
          :run-options run-options})
        compiler
        (writ-hegel/check-laws
         'stack.core-spec
         {:laws ['running-a-compiled-expression-gives-its-value]
          :law-coverage
          {'running-a-compiled-expression-gives-its-value
           {:min-conclusion-checks 100}}
          :run-options run-options})
        priority-control
        (let [original impasse/decide]
          (with-redefs
           [impasse/decide
            (fn [preferences]
              (if-let [proposal (first preferences)]
                {:type :select :op (:op proposal)
                 :candidates [(:op proposal)]}
                (original preferences)))]
           (generated/check-laws
            'hyd.impasse-spec
            {:backend :hegel
             :target-mode :runtime
             :laws ['max-priority-wins]
             :domains priority-domains
             :run-options run-options
             :backend-options backend-options})))
        memory-control
        (with-redefs
         [memory/remember
          (fn [store chunk]
            (if (some #(and (= (:op %) (:op chunk))
                            (= (:goal %) (:goal chunk)))
                      (:chunks store))
              store
              (update store :chunks (fnil conj []) chunk)))]
         (generated/check-laws
          'hyd.memory-spec
          {:backend :hegel
           :target-mode :runtime
           :laws ['other-state-other-chunk]
           :domains memory-domains
           :run-options (assoc run-options :test-cases 200)
           :backend-options backend-options}))
        compiler-control
        (let [original stack/compile-expr]
          (with-redefs
           [stack/compile-expr
            (fn [tree]
              (if (= :var (first tree)) [] (original tree)))]
           (writ-hegel/check-laws
            'stack.core-spec
            {:laws ['running-a-compiled-expression-gives-its-value]
             :run-options run-options})))
        reports {:priority priority :memory memory-run
                 :simplify simplify :compiler compiler}
        controls {:priority priority-control :memory memory-control
                  :compiler compiler-control}]
    (require! :priority-whole-binding-domain
              (= {:shape :binding-map
                  :kind :malli
                  :bindings ['a 'b 'pa 'pb]}
                 (get-in priority
                         [:provenance :domains 'max-priority-wins]))
              (:provenance priority))
    (require! :priority-control-binding-map
              (let [failure (get-in priority-control [:runs 0 :failure])]
                (and (true? (get-in failure [:schema :valid?]))
                     (= :binding-map (get-in failure [:schema :shape]))
                     (= #{'a 'b 'pa 'pb} (set (keys (:input failure))))))
              priority-control)
    (require! :memory-whole-binding-domain
              (= {:shape :binding-map
                  :kind :malli
                  :bindings ['s 't 'o 'g 'u]}
                 (get-in memory-run
                         [:provenance :domains 'other-state-other-chunk]))
              (:provenance memory-run))
    (require! :memory-control-binding-map
              (let [failure (get-in memory-control [:runs 0 :failure])
                    input (:input failure)]
                (and (true? (get-in failure [:schema :valid?]))
                     (= :binding-map (get-in failure [:schema :shape]))
                     (= #{'s 't 'o 'g 'u} (set (keys input)))
                     (not= (get input 's) (get input 't))
                     (true? (:reproduced? failure))))
              memory-control)
    (require! :recursive-expression-derived
              (and (= :derived
                      (get-in simplify
                              [:provenance :input-generators :laws
                               'simplifying-twice-is-simplifying-once :source]))
                   (true?
                    (get-in simplify
                            [:provenance :input-generators :laws
                             'simplifying-twice-is-simplifying-once
                             :domains 0 :recursive?])))
              (:provenance simplify))
    (require! :compiler-inputs-derived
              (= [:writ-data :map]
                 (mapv :kind
                       (get-in compiler
                               [:provenance :input-generators :laws
                                'running-a-compiled-expression-gives-its-value
                                :domains])))
              (:provenance compiler))
    (doseq [[label report] reports]
      (require! label (:ok report) report))
    (doseq [[label report] controls]
      (require! (keyword (str (name label) "-control"))
                (and (not (:ok report))
                     (= :failed (:status report)))
                report))
    {:format :hegel/writ-ecosystem-pilot
     :version 1
     :targets (source-digests)
     :reports
     (into {}
           (map (fn [[label report]]
                  [label (mapv stable-run (:runs report))]))
           reports)
     :controls
     (into {}
           (map (fn [[label report]]
                  [label (mapv stable-run (:runs report))]))
           controls)}))

(defn- output-file [directory]
  (io/file directory "writ-ecosystem.edn"))

(defn pilot-run! [directory]
  (let [report (qualify)]
    (spit (output-file directory) (str (pr-str report) "\n"))
    (println "PASS Writ ecosystem qualification")))

(defn replay! [directory]
  (let [saved (edn/read-string (slurp (output-file directory)))
        fresh (qualify)]
    (require! :fresh-process-requalification (= saved fresh)
              {:saved saved :fresh fresh})
    (println "PASS Writ ecosystem fresh-process requalification")))

(defn -main [mode directory]
  (case mode
    "run" (pilot-run! directory)
    "replay" (replay! directory)
    (throw (ex-info "expected run or replay" {:mode mode}))))
