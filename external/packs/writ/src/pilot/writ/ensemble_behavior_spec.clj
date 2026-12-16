(ns pilot.writ.ensemble-behavior-spec
  (:require [writ.spec :refer [at graph spec]]))

(spec pilot.writ.ensemble-behavior
  {:in {:initial Int}
   :out {:done {:initial Int :observed Int}}})

(graph
  start-server {:started nap}
  nap          {:slept wake}
  wake         {:woke stop-server}
  stop-server  {:stopped :done})

;; The behavior graph alone would accept any integer observation. This value
;; law is what makes the real hibernate/wake interaction semantically useful.
(at stop-server
    (fn [state]
      (= (:observed state) (inc (:initial state)))))
