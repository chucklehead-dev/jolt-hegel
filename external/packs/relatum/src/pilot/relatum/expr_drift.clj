(ns pilot.relatum.expr-drift)

(defn truthy? [value]
  ((requiring-resolve 'relatum.expr/truthy?) value))

(defn not-of [_]
  :not-a-boolean)
