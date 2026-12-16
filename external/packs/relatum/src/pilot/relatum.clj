(ns pilot.relatum
  (:require [clojure.edn :as edn]
            [hegel.generator :as g]
            [pilot.relatum.incremental :as incremental]
            [pilot.relatum.truth-spec]
            [pilot.runner :as runner]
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
     :migration :retired-named-graph-to-type-graph
     :scope :selected-operation-landing-evidence}))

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
                           :control :migration :scope]]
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
