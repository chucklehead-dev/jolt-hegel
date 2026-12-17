(ns pilot.writ.ensemble-behavior-drift-spec
  "Routing copy used only to execute the planted alternate implementation."
  (:require [writ.spec :refer [at graph spec]]))

(spec pilot.writ.ensemble-behavior-drift
  {:in {:initial Int}
   :out {:done {:initial Int :observed Int}}})

(graph
  start-server {:started nap}
  nap          {:slept wake}
  wake         {:woke stop-server}
  stop-server  {:stopped :done})

(at stop-server
    (fn [state]
      (= (:observed state) (inc (:initial state)))))
