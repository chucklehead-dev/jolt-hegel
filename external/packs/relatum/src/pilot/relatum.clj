(ns pilot.relatum
  (:require [clojure.edn :as edn]
            [pilot.relatum.incremental :as incremental]
            [pilot.relatum.truth-spec]
            [pilot.runner :as runner]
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

(defn- error-of [f]
  (try (f) nil (catch Throwable error error)))

(defn- explore [target]
  (writ-hegel/explore
   'pilot.relatum.truth-spec
   {:graph 'truth
    :kind :type-state
    :target target
    :operations selected-operations
    :run-options run-options}))

(defn- run-pilot []
  (let [full-error
        (error-of #(writ-hegel/explore
                    'pilot.relatum.truth-spec
                    {:graph 'truth :kind :type-state
                     :target 'relatum.expr :run-options run-options}))
        correct (explore 'relatum.expr)
        control (explore 'pilot.relatum.expr-drift)
        failure (first (get-in control [:result :failures]))
        data (ex-data (:exception failure))]
    (require! :full-mixed-graph-is-not-silently-partial
              (= :unsupported-features (:reason (ex-data full-error)))
              {:error full-error})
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
    (require! :wrong-landing-control
              (and (= :failed (get-in control [:result :status]))
                   (= "hegel.writ/type-state-mismatch" (:origin failure))
                   (= :disallowed-state (:reason data))
                   (= [:value] (:matching-states data))
                   (= :not-a-boolean (:actual data))
                   (:reproduced? failure)
                   (not (:caveat failure)))
              (:result control))
    {:target {:status (get-in correct [:result :status])
              :coverage (get-in correct [:result :stateful-coverage])}
     :selection (get-in correct [:provenance :selection])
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
              stable-keys [:selection :control :migration :scope]]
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
