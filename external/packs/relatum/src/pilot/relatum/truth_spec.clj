(ns pilot.relatum.truth-spec
  "Current-Writ migration of Relatum's pinned `truth` graph."
  (:require [relatum.expr :refer [eq not-of truthy?]]
            [writ.spec :refer [ann graph refine spec]]))

(spec relatum.expr)

(refine Flag Bool)
(refine Value Any)

(ann truthy? [Value -> Flag])
(ann eq [Value Any -> Flag])
(ann not-of [Flag -> Flag])

(graph {:name truth
        :final [Flag]
        :start [Value 1]})
