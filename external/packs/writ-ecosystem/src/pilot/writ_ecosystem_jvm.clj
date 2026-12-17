(ns pilot.writ-ecosystem-jvm
  "Compare Cognitive Hydraulics law semantics under JVM test.check and
  Jolt/Hegel without requiring identical random streams or shrink paths."
  (:require [clojure.edn :as edn]
            [pilot.writ-ecosystem.cognitive :as cognitive]))

(defn -main [hegel-report-path output-path]
  (let [hegel (edn/read-string (slurp hegel-report-path))
        test-check (:summary (cognitive/qualify! :test-check))
        hegel-summary (:cognitive hegel)]
    (when-not (= test-check hegel-summary)
      (throw (ex-info "Cognitive Hydraulics property backends disagree semantically"
                      {:test-check test-check :hegel hegel-summary})))
    (spit output-path
          (str (pr-str {:format :hegel/writ-ecosystem-dual-engine
                        :version 1
                        :test-check test-check
                        :hegel hegel-summary})
               "\n"))
    (println "PASS Cognitive Hydraulics semantics agree under test.check and Hegel")))
