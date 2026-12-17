(ns pilot.relatum
  (:require [clojure.edn :as edn]
            [hegel.core :as h]
            [hegel.generator :as g]
            [pilot.relatum.generated-backends :as generated-backends]
            [pilot.relatum.incremental :as incremental]
            [pilot.relatum.query-drift]
            [pilot.relatum.truth-spec]
            [pilot.runner :as runner]
            [relatum.query-spec]
            [relatum.type-spec]
            [writ.hegel :as writ-hegel]))

(def run-options
  {:test-cases 20
   :seed 20261216
   :database ""
   :verbosity :quiet
   :phases [:generate]
   :stateful-step-count 4})

(def selected-operations ['truthy? 'not-of])

(def law-run-options
  {:test-cases 100
   :seed 20261217
   :database ""
   :verbosity :quiet})

(def filter-order-law 'filtering-is-order-independent)
(def filter-twice-law 'filtering-twice-changes-nothing)
(def union-law 'a-union-is-commutative)

(def derived-laws
  ['a-union-with-the-empty-relation-is-the-identity
   'intersecting-a-relation-with-itself-changes-nothing
   'subtracting-the-empty-relation-changes-nothing
   'a-selection-keeps-exactly-the-columns-it-names])

(def derived-law-coverage
  (into {}
        (map (fn [law] [law {:min-conclusion-checks 1}]))
        derived-laws))

(defn- observed [label generator]
  (g/fmap (fn [value] (h/event! label) value) generator))

(def union-inputs
  (let [small (g/integer -1000 1000)]
    (g/one-of
     [(observed "bindings/equal"
                (g/fmap (fn [x] [x x]) small))
      (observed "bindings/distinct"
                (g/fmap (fn [x] [x (inc x)]) (g/integer -999 999)))
      (observed "bindings/distinct" (g/tuple small small))])))

(def filter-order-inputs
  (let [small (g/integer -1000 1000)]
    (g/one-of
     [(observed "bounds/equal"
                (g/fmap (fn [x] [x x]) small))
      (observed "bounds/ascending"
                (g/fmap (fn [x] [x (inc x)]) (g/integer -999 999)))
      (observed "bounds/descending"
                (g/fmap (fn [x] [(inc x) x]) (g/integer -999 999)))])))

(def filter-twice-inputs
  (g/one-of
   [(observed "integer/ordinary"
              (g/fmap vector (g/integer -1000 1000)))
    (observed "integer/max"
              (g/just [9223372036854775807]))]))

(defn- check-query-law [target law generator run-options]
  (writ-hegel/check-laws
   'relatum.query-spec
   {:target target
    :laws [law]
    :input-generators {law generator}
    :run-options run-options}))

(defn- final-law-failure [report]
  (let [result (get-in report [:runs 0 :result])]
    (or (first (:final result)) (first (:failures result)))))

(defn- require! [label predicate evidence]
  (when-not predicate
    (throw (ex-info (str "Relatum pilot failed: " (name label))
                    {:label label :evidence evidence}))))

(defn- explore [target]
  (writ-hegel/explore
   'pilot.relatum.truth-spec
   {:graph 'truth
    :kind :type-state
    :target target
    :operations selected-operations
    :run-options run-options}))

(defn- explore-application-spec []
  (writ-hegel/explore
   'relatum.type-spec
   {:graph 'reading
    :kind :type-state
    :run-options run-options}))

(defn- run-pilot []
  (let [full
        (writ-hegel/explore
         'pilot.relatum.truth-spec
         {:graph 'truth :kind :type-state
          :target 'relatum.expr
          :argument-generators
          {'eq [(g/sampled-from [nil false true 0 "value" :keyword])]}
          :run-options run-options})
        correct (explore 'relatum.expr)
        application-spec (explore-application-spec)
        control (explore 'pilot.relatum.expr-drift)
        derived-family
        (writ-hegel/check-laws
         'relatum.query-spec
         {:laws derived-laws
          :law-coverage derived-law-coverage
          :run-options law-run-options})
        filter-order
        (check-query-law
         'relatum.query filter-order-law filter-order-inputs
         (assoc law-run-options
                :coverage
                {:scope :exploration
                 :requirements
                 {"bounds/equal" {:min-count 1}
                  "bounds/ascending" {:min-count 1}
                  "bounds/descending" {:min-count 1}}}))
        filter-twice
        (check-query-law
         'relatum.query filter-twice-law filter-twice-inputs
         (assoc law-run-options
                :coverage
                {:scope :exploration
                 :requirements
                 {"integer/ordinary" {:min-count 1}
                  "integer/max" {:min-count 1}}}))
        correlated-law
        (check-query-law
         'relatum.query union-law union-inputs
         (assoc law-run-options
                :coverage
                {:scope :exploration
                 :requirements
                 {"bindings/equal" {:min-count 1}
                  "bindings/distinct" {:min-count 1}}}))
        law-control (check-query-law 'pilot.relatum.query-drift
                                     union-law union-inputs law-run-options)
        law-failure (final-law-failure law-control)
        law-data (ex-data (:exception law-failure))
        generated-report (generated-backends/qualify)
        failure (first (get-in control [:result :failures]))
        data (ex-data (:exception failure))]
    (require! :full-generated-graph
              (and (:ok full)
                   (= 3 (get-in full [:provenance :plan-version]))
                   (= {:source :caller :operations {'eq 1}}
                      (get-in full [:provenance :argument-generators]))
                   (= #{"eq" "not-of" "truthy?"}
                      (set (keys (get-in full
                                        [:result :stateful-coverage :rules])))))
              full)
    (require! :selected-target
              (and (:ok correct)
                   (= :generated (:evidence correct))
                   (= {:scope :partial
                       :operations selected-operations
                       :omitted ['eq]}
                      (get-in correct [:provenance :selection]))
                   (contains? (get-in correct [:provenance :not-checked])
                              :omitted-operations)
                   (= #{"truthy?" "not-of"}
                      (set (keys (get-in correct
                                        [:result :stateful-coverage :rules])))))
              correct)
    (require! :application-owned-spec
              (and (:ok application-spec)
                   (= 'relatum.type-spec (:spec application-spec))
                   (= 'reading (:graph application-spec))
                   (boolean
                    (re-matches #"[0-9a-f]{64}"
                                (or (System/getenv "PILOT_RELATUM_SPEC_SHA256")
                                    "")))
                   (= :writ/type-state
                      (get-in application-spec [:provenance :source])))
              application-spec)
    (require! :wrong-landing-control
              (and (= :failed (get-in control [:result :status]))
                   (= "hegel.writ/type-state-mismatch" (:origin failure))
                   (= :disallowed-state (:reason data))
                   (= [:value] (:matching-states data))
                   (= :not-a-boolean (:actual data))
                   (:reproduced? failure)
                   (not (:caveat failure)))
              (:result control))
    (require! :derived-law-generators
              (and (:ok derived-family)
                   (= :generated (:evidence derived-family))
                   (boolean
                    (re-matches #"[0-9a-f]{64}"
                                (or (System/getenv
                                     "PILOT_RELATUM_QUERY_SPEC_SHA256")
                                    "")))
                   (= (set derived-laws)
                      (set (map :law (:runs derived-family))))
                   (every?
                    #(= :derived
                        (get-in derived-family
                                [:provenance :input-generators :laws %
                                 :source]))
                    derived-laws)
                   (every?
                    #(and (get-in % [:law-coverage :passed?])
                          (pos? (get-in % [:law-coverage :counts
                                           :conclusion-checks])))
                    (:runs derived-family)))
              derived-family)
    (require! :filter-order-categories
              (and (:ok filter-order)
                   (= :caller
                      (get-in filter-order
                              [:provenance :input-generators :laws
                               filter-order-law :source]))
                   (= #{"bounds/equal" "bounds/ascending"
                        "bounds/descending"}
                      (set (map :label
                                (get-in filter-order
                                        [:runs 0 :result :coverage
                                         :checks]))))
                   (every? #(true? (:passed? %))
                           (get-in filter-order
                                   [:runs 0 :result :coverage :checks])))
              filter-order)
    (require! :int64-to-bigint-boundary
              (and (:ok filter-twice)
                   (= :caller
                      (get-in filter-twice
                              [:provenance :input-generators :laws
                               filter-twice-law :source]))
                   (= #{"integer/ordinary" "integer/max"}
                      (set (map :label
                                (get-in filter-twice
                                        [:runs 0 :result :coverage
                                         :checks]))))
                   (every? #(true? (:passed? %))
                           (get-in filter-twice
                                   [:runs 0 :result :coverage :checks])))
              filter-twice)
    (require! :correlated-law-generator
              (and (:ok correlated-law)
                   (= :caller
                      (get-in correlated-law
                              [:provenance :input-generators :laws
                               union-law :source]))
                   (seq (get-in correlated-law
                                [:runs 0 :result :coverage :checks]))
                   (every? #(true? (:passed? %))
                           (get-in correlated-law
                                   [:runs 0 :result :coverage :checks])))
              correlated-law)
    (require! :original-law-planted-control
              (and (not (:ok law-control))
                   (= :failed (get-in law-control [:runs 0 :status]))
                   (= union-law (:writ/law law-data))
                   (= "hegel.writ/law-failed/relatum.query-spec/a-union-is-commutative"
                      (:hegel/origin law-data))
                   (= #{'a 'b} (set (keys (:input law-data))))
                   (not= (get-in law-data [:input 'a])
                         (get-in law-data [:input 'b])))
              law-control)
    {:full-generated
     {:status (get-in full [:result :status])
      :coverage (get-in full [:result :stateful-coverage])}
     :target {:status (get-in correct [:result :status])
              :coverage (get-in correct [:result :stateful-coverage])}
     :selection (get-in correct [:provenance :selection])
     :application-spec
     {:status (:status application-spec)
      :namespace (:spec application-spec)
      :graph (:graph application-spec)
      :source-sha256 (System/getenv "PILOT_RELATUM_SPEC_SHA256")
      :migration :writ-mechanical}
     :control {:status (get-in control [:result :status])
               :origin (:origin failure)
               :actual (:actual data)}
     :laws
     {:derived {:status (:status derived-family)
                :laws (mapv #(select-keys % [:law :status])
                            (:runs derived-family))
                :coverage
                (into {}
                      (map (fn [{:keys [law law-coverage]}]
                             [law (select-keys
                                   law-coverage
                                   [:logic :scope :confirmed? :counts
                                    :requirements :checks :passed?])]))
                      (:runs derived-family))}
      :filter-order {:status (:status filter-order)
                     :law filter-order-law
                     :coverage (get-in filter-order
                                       [:runs 0 :result :coverage])}
      :int-boundary {:status (:status filter-twice)
                     :law filter-twice-law
                     :coverage (get-in filter-twice
                                       [:runs 0 :result :coverage])}
      :correlated {:status (:status correlated-law)
                   :law union-law
                   :coverage (get-in correlated-law
                                     [:runs 0 :result :coverage])}
      :control {:status (:status law-control)
                :law (:writ/law law-data)
                :origin (:hegel/origin law-data)
                :input (:input law-data)}}
     :query-spec
     {:source-sha256 (System/getenv "PILOT_RELATUM_QUERY_SPEC_SHA256")
      :migration :writ-mechanical}
     :generated-backends generated-report
     :migration :retired-named-graph-to-type-graph
     :scope :graph-and-original-law-generated-evidence}))

(defn -main [mode output]
  (try
    (runner/check-pins! :relatum)
    (when-not (contains? #{"run" "replay"} mode)
      (throw (ex-info "expected run or replay" {:mode mode})))
    (let [path (str output "/truth-report.edn")]
      (if (= "run" mode)
        (let [report (run-pilot)]
          (spit path (str (pr-str report) "\n"))
          (println "PASS Relatum selected truth graph and planted control:" path)
          (let [incremental-report (incremental/run! output)]
            (spit (str output "/incremental-report.edn")
                  (str (pr-str incremental-report) "\n"))
            (println "PASS Relatum incremental differential and control")))
        (let [saved (edn/read-string (slurp path))
              fresh (run-pilot)
              stable-keys [:full-generated :selection :application-spec
                           :control :laws :query-spec :generated-backends
                           :migration :scope]]
          (require! :fresh-process-requalification
                    (and (= (select-keys saved stable-keys)
                            (select-keys fresh stable-keys))
                         (= :passed (get-in saved [:target :status]))
                         (= :passed (get-in fresh [:target :status])))
                    {:saved saved :fresh fresh})
          (spit (str output "/replay-report.edn")
                (str (pr-str {:status :requalified
                              :selection (:selection fresh)
                              :control (:control fresh)}) "\n"))
          (println "PASS fresh-process Relatum requalification:" path)
          (let [incremental-report (incremental/replay! output)]
            (spit (str output "/incremental-replay-report.edn")
                  (str (pr-str incremental-report) "\n"))
            (println "PASS native Relatum incremental replay")))))
    (finally
      (shutdown-agents))))
