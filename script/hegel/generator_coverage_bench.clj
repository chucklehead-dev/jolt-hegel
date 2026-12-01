(ns hegel.generator-coverage-bench
  (:require [hegel.core :as h]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.stateful :as hs]))

(def ^:private base-options
  {:seed 1769 :database "" :verbosity :quiet :test-cases 200
   :phases [:generate]})

(defn- measure [f]
  (let [start (host/nano-time)
        result (f)]
    (when-not (and (:passed? result) (= 200 (:valid-test-cases result)))
      (throw (ex-info "benchmark property failed" {:result result})))
    (/ (- (host/nano-time) start) 1000000.0)))

(defn- median [xs]
  (nth (vec (sort xs)) (quot (count xs) 2)))

(defn- comparison [label cases]
  (doseq [[_ f] cases] (f))
  (let [results (reduce (fn [m _]
                          (reduce (fn [m [name f]]
                                    (update m name conj (measure f))) m cases))
                        {} (range 11))]
    (doseq [[name xs] results]
      (println label name "median-ms" (median xs)
               "range-ms" [(apply min xs) (apply max xs)]))))

(defn -main [& _]
  (let [regex (g/regex-str "[a-z]{1,6}")
        opts base-options
        machine {:initial-state 0 :rules [(hs/rule :tick inc)]}
        state-opts (assoc opts :stateful-step-count 20)]
    (comparison "regex generator"
                [[:hoisted #(h/run-test! opts (fn [_] (h/draw! regex)))]
                 [:reconstructed #(h/run-test! opts (fn [_] (h/draw! (g/regex-str "[a-z]{1,6}"))))]])
    (comparison "stateful coverage"
                [[:off #(h/run-test! state-opts (fn [_] (hs/run! machine)))]
                 [:on #(h/run-test! (assoc state-opts :stateful-coverage
                                           {:rules {:tick {:min-applied 1}}})
                                     (fn [_] (hs/run! machine)))]
                 [:census #(h/run-test! (assoc state-opts :stateful-coverage
                                               {:census? true :rules {:tick {:min-applied 1 :min-eligible 1}}})
                                         (fn [_] (hs/run! machine)))]])))
