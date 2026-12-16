(ns pilot.writ.ensemble-behavior-drift
  (:require [pilot.writ.ensemble-behavior :as correct]))

(def start-server correct/start-server)
(def nap correct/nap)
(def stop-server correct/stop-server)

(defn wake [input]
  ;; The real actor wakes, but this adapter reports the stale pre-nap value.
  (let [[_ output] (correct/wake input)]
    [:woke (assoc output :observed (:initial input))]))
