(ns pilot.writ.ensemble-life-drift)

(defn step
  "Pack-local mutation: a message incorrectly revives a dead process."
  [life event]
  (if (and (= [:Dead] life) (= [:Mail] event))
    [:Running]
    ((requiring-resolve 'ensemble.life/step) life event)))
