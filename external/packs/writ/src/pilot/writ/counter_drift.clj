(ns pilot.writ.counter-drift)

(defn step [[band n]]
  (case band
    :Low (if (< n 4) [:Low (inc n)] [:High 10])
    :High (if (= n 95) [:High 96] [:High (+ n 5)])))
