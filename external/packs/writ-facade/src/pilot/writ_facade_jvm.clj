(ns pilot.writ-facade-jvm
  "Compare JVM test.check and Jolt/Hegel outcomes, not random streams."
  (:require [clojure.edn :as edn]
            [pilot.writ-facade.qualify :as qualify]))

(defn -main [hegel-report-path output-path]
  (let [test-check (qualify/qualify!)
        hegel (edn/read-string (slurp hegel-report-path))
        semantic #(dissoc % :backend :source-sha256)]
    (when-not (and (= :test-check (:backend test-check))
                   (= :hegel (:backend hegel))
                   (= (semantic test-check) (semantic hegel)))
      (throw (ex-info "Writ property backends disagree semantically"
                      {:test-check test-check :hegel hegel})))
    (spit output-path (pr-str {:test-check test-check :hegel hegel}))
    (println "PASS Writ rewrite semantics agree under test.check and Hegel")))
