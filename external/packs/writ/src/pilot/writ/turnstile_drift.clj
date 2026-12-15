(ns pilot.writ.turnstile-drift)

(defn step [state event]
  (if (= [[:Broken] [:Coin]] [state event])
    [:Unlocked]
    (get {[[:Locked] [:Coin]] [:Unlocked]
          [[:Locked] [:Kick]] [:Broken]
          [[:Unlocked] [:Push]] [:Locked]
          [[:Unlocked] [:Kick]] [:Broken]
          [[:Broken] [:Repair]] [:Locked]}
         [state event] state)))
