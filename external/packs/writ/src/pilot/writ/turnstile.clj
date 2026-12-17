(ns pilot.writ.turnstile)

(defn step [state event]
  (get {[[:Locked] [:Coin]] [:Unlocked]
        [[:Locked] [:Kick]] [:Broken]
        [[:Unlocked] [:Push]] [:Locked]
        [[:Unlocked] [:Kick]] [:Broken]
        [[:Broken] [:Repair]] [:Locked]}
       [state event] state))
