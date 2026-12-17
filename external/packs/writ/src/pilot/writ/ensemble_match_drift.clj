(ns pilot.writ.ensemble-match-drift
  "A controlled matcher defect: a repeated name silently accepts a new value."
  (:require [ensemble.match :as correct]))

(def ^:private twice
  [:Cons [:Bind 'x] [:Cons [:Bind 'x] [:Nil]]])

(defn capture [pattern message]
  (if (and (= twice pattern)
           (sequential? message)
           (= 2 (count message)))
    {'x (second message)}
    (correct/capture pattern message)))
