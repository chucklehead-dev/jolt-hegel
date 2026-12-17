(ns pilot.writ.turnstile-spec
  (:require [pilot.writ.turnstile :refer [step]]
            [writ.spec :refer [ann before data graph spec]]))

(spec pilot.writ.turnstile)

(data State Locked Unlocked Broken)
(data Event Coin Push Kick Repair)

(ann step [State Event -> State])

(graph {:name turnstile :step step :final [[:Locked]]}
  [:Locked]   {[:Coin] [:Unlocked], [:Kick] [:Broken]}
  [:Unlocked] {[:Push] [:Locked],   [:Kick] [:Broken]}
  [:Broken]   {[:Repair] [:Locked]})

(before [:Locked] [:Unlocked])
