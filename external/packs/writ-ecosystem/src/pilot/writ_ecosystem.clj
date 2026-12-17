(ns pilot.writ-ecosystem
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [expr.core]
            [expr.core-spec]
            [pilot.writ-ecosystem.cognitive :as cognitive]
            [stack.core :as stack]
            [stack.core-spec]
            [writ.hegel :as writ-hegel]))

(def run-options {:test-cases 160 :seed 20260831})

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
  (let [cognitive-run (cognitive/qualify! :hegel)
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
        reports (assoc (:reports cognitive-run)
                       :simplify simplify :compiler compiler)
        controls (assoc (:controls cognitive-run)
                        :compiler compiler-control)]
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
     :cognitive (:summary cognitive-run)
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
