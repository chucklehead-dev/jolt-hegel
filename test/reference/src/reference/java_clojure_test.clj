(ns reference.java-clojure-test
  (:require [clojure.test :as t]
            [hegel-clj.clojure-test :as ht]
            [hegel-clj.generator :as g])
  (:import (dev.hegel Database)))

(t/deftest generator-exception-is-not-silent
  (ht/with {:test-cases 10
            :seed 1
            :database (Database/disabled)
            :verbosity :quiet}
    [generated (g/composite
                (throw (ex-info "reference generator exploded"
                                {:hegel/origin "reference/clojure-test-generator"})))]
    (t/is (= :unreachable generated))))

(defn -main [& _]
  (let [events (atom [])]
    (with-redefs [t/report #(swap! events conj %)]
      (t/test-var #'generator-exception-is-not-silent))
    (let [nonpassing (filterv #(#{:fail :error} (:type %)) @events)
          event (first nonpassing)]
      (assert (= 1 (count nonpassing)) (pr-str nonpassing))
      (assert (= :error (:type event)) (pr-str event))
      (assert (= "reference generator exploded" (ex-message (:actual event)))
              (pr-str event)))
    (println "PASS hegel-clj reports a generator exception exactly once")))
