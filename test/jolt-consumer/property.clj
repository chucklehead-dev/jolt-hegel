(ns property
  (:require [clojure.test :as t]
            [hegel.clojure-test :as ht]
            [hegel.generator :as g]))

(defn check []
  (ht/with {:seed 42 :test-cases 100 :database "" :verbosity :quiet}
    [n (g/integer 0 10)]
    (t/is (thrown? ArithmeticException (/ 1 0)))
    (when (>= n 11)
      (throw (ex-info "threshold" {:hegel/origin "reload/threshold" :input n})))))
