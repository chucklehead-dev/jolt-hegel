(ns pilot.writ.ensemble-life-drift)

(defn step
  "Pack-local mutation: a message incorrectly revives a dead process."
  [life event]
  (case (first life)
    :Running (case (first event)
               :Hibernate [:Hibernated]
               :Exit [:Dead]
               life)
    :Hibernated (case (first event)
                  (:Mail :Signal) [:Running]
                  :Passivate [:Passivated]
                  life)
    :Passivated (case (first event)
                  (:Mail :Signal) [:Running]
                  life)
    :Dead (if (= [:Mail] event) [:Running] life)))
