(ns pilot.writ-facade
  (:require [clojure.edn :as edn]
            [pilot.writ-facade.qualify :as qualify]
            [pilot.runner :as runner]))

(defn -main [mode output]
  (runner/check-pins! :writ-facade)
  (let [path (str output "/writ-facade.edn")
        report (assoc (qualify/qualify!)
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
    (println "PASS unchanged Writ rewrite checks through" (:backend report) mode)))
