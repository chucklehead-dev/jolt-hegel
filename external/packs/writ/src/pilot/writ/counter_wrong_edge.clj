(ns pilot.writ.counter-wrong-edge)

(defn step [[band n]]
  (case band
    :Low (if (< n 4) [:Low (inc n)] [:High 10])
    ;; :Low is valid, but the declared High edge may only land in High.
    :High (if (= n 95) [:Low 0] [:High (+ n 5)])))
