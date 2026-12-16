(ns pilot.relatum.query-drift
  (:require [relatum.engine.dataflow :as dataflow]))

(defn- union-clause? [clause]
  (and (vector? clause) (= :union (first clause))))

(defn rows [db query-form]
  ;; Planted relational bug: a union returns only its left input. Reversing the
  ;; operands therefore changes the result whenever the selected rows differ.
  (dataflow/q db (vec (remove union-clause? query-form))))

(defn insert [db command]
  (dataflow/transact db [command]))
