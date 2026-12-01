(ns consumer.marked
  (:require [clojure.java.io :as io]
            [consumer.resources :as resources]))

(defmacro compile-marker [] (slurp (io/resource "consumer-marker.txt")))
(def marker (compile-marker))

(defn -main [expected]
  (assert (= expected marker))
  (resources/-main))
