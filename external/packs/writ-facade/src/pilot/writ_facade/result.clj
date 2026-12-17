(ns pilot.writ-facade.result
  (:require [hegel.check.results :as results]
            [writ.prove.term :as term]))

(defrecord RuleResult [passed data]
  results/Result
  (pass? [_] passed)
  (result-data [_] data))

(defn rule-result [rule left right]
  (->RuleResult
   (and right (term/same (second left) (second right)))
   {:rule rule
    :left (second left)
    :right (when right (second right))}))
