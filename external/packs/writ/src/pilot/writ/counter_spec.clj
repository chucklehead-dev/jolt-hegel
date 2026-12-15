(ns pilot.writ.counter-spec
  (:require [pilot.writ.counter :refer [step]]
            [writ.spec :refer [ann graph law refine spec]]))

(spec pilot.writ.counter)

(ann step [Low -> (Or High Low)])
(ann step [High -> High])

(refine LowBand [counter (Tuple Keyword Int)]
  (and (= :Low (first counter))
       (<= 0 (second counter) 4)))
(refine HighBand [counter (Tuple Keyword Int)]
  (and (= :High (first counter))
       (<= 10 (second counter))
       (zero? (rem (second counter) 5))))
(refine High HighBand)
(refine Low LowBand)

(graph {:depth 30
        :runs 50
        :start [Low [:Low 0]]
        :tested {High "the long climb is exercised by complete runs"}})

(law low-counts-climb
  (forall [counter LowBand]
    (< (second counter) (second (step counter)))))
(law high-counts-climb
  (forall [counter HighBand]
    (< (second counter) (second (step counter)))))
