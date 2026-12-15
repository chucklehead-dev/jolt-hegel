(ns pilot.writ.counter)

(defn step [[band n]]
  (case band
    :Low (if (< n 4) [:Low (inc n)] [:High 10])
    :High [:High (+ n 5)]))
