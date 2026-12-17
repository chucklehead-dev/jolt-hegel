(ns pilot.writ-facade
  (:require [clojure.edn :as edn]
            [pilot.runner :as runner]
            [writ.prove.rewrite :as rewrite]
            [writ.prove.rewrite.rules :as rules]
            [writ.prove.term :as term]))

(def correct-rule
  (first (filter #(= 'count-cons (first %)) rules/pattern-rules)))

(def broken-rule
  (assoc correct-rule 0 'bad-count-cons 2 [:lit 0]))

(defn qualify! []
  (let [correct (rules/check-rule correct-rule 80 20260930)
        ;; One generated case starts away from the minimum for this seed, so
        ;; the report proves first-failure and confirmed-minimum evidence differ.
        broken (rules/check-rule broken-rule 1 2)
        ground (rewrite/ground-check 80 20260932)
        model (rewrite/model-check 80 20260933)
        original-data (:result-data broken)
        smallest-data (:smallest-result-data broken)]
    (runner/require! :writ-facade
                     (and (:ok correct)
                          (false? (:ok broken))
                          (vector? (:original broken))
                          (vector? (:counterexample broken))
                          (= 'bad-count-cons (:rule original-data)
                             (:rule smallest-data))
                          (not (term/same (:left original-data)
                                          (:right original-data)))
                          (> (:left original-data) (:left smallest-data))
                          (= 0 (:right smallest-data))
                          (pos? (:left smallest-data))
                          (:ok ground)
                          (:ok model))
                     {:correct correct :broken broken
                      :ground ground :model model})
    {:correct correct :broken broken :ground ground :model model}))

(defn -main [mode output]
  (runner/check-pins! :writ-facade)
  (let [path (str output "/writ-facade.edn")
        report (assoc (qualify!)
                      :source-sha256
                      (System/getenv "PILOT_WRIT_FACADE_SOURCE_SHA256"))
        encoded (pr-str report)]
    (case mode
      "run" (spit path encoded)
      "replay"
      (runner/require! :writ-facade (= (edn/read-string (slurp path)) report)
                       {:kind :same-seed-requalification-mismatch
                        :expected (edn/read-string (slurp path))
                        :actual report})
      (throw (ex-info "Expected run or replay" {:mode mode})))
    (println "PASS Writ rewrite checks through test.check façade" mode)))
