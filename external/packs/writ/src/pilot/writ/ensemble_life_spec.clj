(ns pilot.writ.ensemble-life-spec
  "Current-Writ migration of Ensemble's pinned life machine.

  The transition data and target remain Ensemble-owned. The pinned consumer
  still uses Writ's retired `machine` form, so this pack-local graph isolates
  migration compatibility from the generated-exploration qualification."
  (:require [ensemble.life :refer [step]]
            [writ.spec :refer [ann before data graph never spec]]))

(spec ensemble.life)

(data Life Running Hibernated Passivated Dead)
(data Event Hibernate Passivate Mail Signal Exit)

(ann step [Life Event -> Life])

(graph {:name life :step step :final [[:Dead]]}
  [:Running]    {[:Hibernate] [:Hibernated], [:Exit] [:Dead]}
  [:Hibernated] {[:Mail] [:Running], [:Signal] [:Running],
                  [:Passivate] [:Passivated]}
  [:Passivated] {[:Mail] [:Running], [:Signal] [:Running]})

(never [:Dead] [:Running])
(never [:Dead] [:Hibernated])
(never [:Dead] [:Passivated])
(before [:Running] [:Dead])
(before [:Hibernated] [:Passivated])
