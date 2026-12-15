# Writ integration boundary

The maintained Writ pilot answers two separate questions:

1. Can Hegel evidence be exchanged with Writ? `hegel.writ` projects successful
   histories and confirmed failure journals as Writ v1 paths.
2. Can Hegel explore and shrink Writ state graphs? The pilot demonstrates that
   workflow for one pinned graph, but the general integration needs a stable
   descriptor from Writ before it belongs in jolt-hegel's public API.

## Current qualified experiment

The external pack uses Writ commit `1a6fb040574d9d96b49431d08abfca7feb863403`
and Jolt 0.8.34. It checks the same counter under Writ's graph walker and a
pack-local Hegel explorer. The correct implementation passes. A planted step
from `[:High 95]` to invalid `[:High 96]` fails both; Hegel shrinks it to the
23 commands required to reach the defect, and its projected failure path passes
`writ.trace/valid!`.

The pack reads `writ.spec/registry` and `writ.spec.graph/graph-edges` only behind
that exact source pin. It extracts topology, then uses a manually authored
semantic adapter for the counter's Low/High refinements. It groups all edges
for one operation into one Hegel rule. Low and High therefore remain one `step`
rule; splitting them would let swarm selection remove a mandatory part of the
path.

This internal access is qualification scaffolding, not a supported consumer
recipe.

## Required Writ seam

The smallest supportable upstream addition is a public defensive projection:

```clojure
(writ.spec/graph-descriptors 'shop.core-spec)
(writ.spec/graph-descriptors 'shop.core-spec {:target 'shop.broken})
```

It should return data rather than Writ's registry entry or compiled closures:

```clojure
{:writ/graph-descriptors 1
 :spec 'shop.core-spec
 :target 'shop.core
 :graphs
 [{:id 'counter
   :kind :type-state
   :states [{:id :low :type 'Low}
            {:id :high :type 'High}]
   :start {:state :low :value [:Low 0]}
   :final []
   :rules
   [{:id [:low 'step 0]
     :from :low
     :operation {:name 'step
                 :target 'shop.core
                 :state-position 0
                 :argument-types []}
     :targets [:low :high]
     :guard nil
     :guard-false {:kind :keep}}]
   :invariants []
   :testing {:runs 50 :depth 30}
   :capabilities #{:stepwise}}]}
```

The data descriptor alone is insufficient to reproduce Writ's refinement and
invariant semantics safely. Writ should also expose a versioned in-process
semantic operation—either `state-graph-explorer-plan`, returning ephemeral
`apply!` callbacks, or a `classify-and-check` callback associated with a
descriptor. Writ must own state classification, operation qualification and
structured invalid-landing evidence. A companion adapter can combine that
semantic operation with the defensive topology data. jolt-hegel should own
sequence generation, shrinking, replay, rule coverage, and bounded journals.

Value-state descriptors should expose resolved state and event domains plus an
explicit `:default-transition :keep`. Behavior graphs should initially expose
routing with `:capabilities #{:whole-run}`; joins, environment events, nested
specs, shared variables, effects, liveness and concurrency are not faithfully
representable as independent rules from routing data alone.

## Deliberate limits

The next supported version should not yet include:

- a Writ-type-to-Hegel generator compiler;
- Hegel shrinking of test.check seeds;
- generated extra step arguments, guarded cases, or projection edges;
- a second Writ-like graph DSL in jolt-hegel;
- claims that generated exploration is proof; or
- conversion of generic Hegel paths into Writ `recorded` graph fixtures.

The existing Writ walker, model checker and proof stages remain authoritative.
Hegel exploration supplements them and reports `:evidence :generated`; a pass
must never upgrade an unproved Writ obligation.

## Qualification still required before a public adapter

A public integration should demonstrate:

- unchanged Writ results when no explorer is configured;
- one grouped Hegel rule for one operation spanning several source states;
- explicit rejection of extra generated arguments and unsupported guards;
- structured distinction between bad target behavior and integration errors;
- non-vacuous per-rule coverage;
- exact replay of the minimized counter defect; and
- no Writ dependency or namespace load for ordinary jolt-hegel consumers.
