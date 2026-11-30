(require '[clojure.string :as str] '[clojure.test :as t] '[jolt.reload :as reload] '[hegel.report :as report])
(reload/init {:dirs ["src"]})
(require 'property)

;; Inspect the returned Hegel result without publishing the planted failure.
(defn check [] (with-redefs [t/report (fn [_])] ((requiring-resolve 'property/check))))
(assert (:passed? (check)))
(spit "src/property.clj"
      (str/replace (slurp "src/property.clj") "(>= n 11)" "(>= n 5)"))
(reload/reload)
(assert (= [{:origin "reload/threshold" :input 5}] (report/failure-fixtures (check))))
(println "PASS reloaded consumer shrank and confirmed input 5")
