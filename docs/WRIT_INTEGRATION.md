# Writ integration boundary

The maintained Writ pilot answers two separate questions:

1. Can Hegel evidence be exchanged with Writ? `hegel.writ` projects successful
   histories and confirmed failure journals as Writ v1 paths.
2. Can Hegel explore Writ state graphs? The pilot demonstrates that
   workflow through Writ's versioned descriptor. Value-state graphs use a
   dependency-free public adapter; generic type-state execution still needs a
   Writ-owned runtime classification seam.

## Current qualified experiment

The external pack uses the seam prototype from the `casselc/writ` fork at
commit `4f9b20f383f4cb98facaebee45f41547d7d2c0a5` and Jolt 0.8.34. It checks the
same counter under Writ's graph walker and a pack-local Hegel explorer. The
correct implementation passes. A planted step from `[:High 95]` to invalid
`[:High 96]` fails both; the deterministic run records the 23-command failing
prefix required to reach the defect, and its projected failure path passes
`writ.trace/valid!`. A second control lands from High in `[:Low 0]`, which is a
valid state but an invalid target for that edge; Hegel must reject that too.

The pack also qualifies a value-state turnstile whose state and event domains
are inferred from Writ data declarations. `hegel.writ/value-state-machine`
compiles its descriptor into one Hegel rule per event. The correct target
passes; a planted `Kick` then `Coin` history fails because an unlisted event
must keep Broken but the target returns Unlocked. Writ independently checks all
12 state/event pairs, while Hegel supplies generated-history and replay
evidence. Neither result is mislabeled as the other.

The pack reads topology only through `writ.spec/graph-descriptors`; it no longer
reads Writ's registry or graph internals. It rejects descriptor features the
counter adapter does not support, then uses a manually authored semantic
adapter for the Low/High refinements. All declared edges for one operation are
one Hegel rule. Low and High therefore remain one `step` rule; splitting them
would let swarm selection remove a mandatory part of the path.

## Implemented descriptor seam

The fork prototype adds the smallest supportable public defensive projection:

```clojure
(writ.spec/graph-descriptors 'shop.core-spec)
(writ.spec/graph-descriptors 'shop.core-spec {:target 'shop.broken})
```

It returns data rather than Writ's registry entry or compiled closures:

```clojure
{:writ/graph-descriptors 1
 :spec 'shop.core-spec
 :target 'shop.core
 :graphs
 [{:id 'counter
   :kind :type-state
   :states [{:id :low :type 'Low}
            {:id :high :type 'High}]
   :start [:low [:Low 0]]
   :final []
   :rules
   [{:id [:low 'step 0 [] 0]
     :from :low
     :operation {:name 'step
                 :target 'shop.core
                 :kind :target
                 :arity 1
                 :state-position 0
                 :arguments []}
     :targets [:low :high]}]
   :invariants []
   :testing {:runs 50 :depth 30}
   :features #{}
   :execution :adapter-required
   :capabilities #{:declarative}}]}
```

The data descriptor deliberately retains source forms only as display and
provenance metadata; consumers must not evaluate them as Writ semantics. It
distinguishes guards, guarded cases, frames, actor roles, model operations,
projections, and fixed or generated arguments so adapters can reject unsupported
features explicitly.

The descriptor alone is insufficient to reproduce Writ's refinement and
invariant semantics safely. A later Writ API should expose a versioned in-process
semantic operation—either `state-graph-explorer-plan`, returning ephemeral
`apply!` callbacks, or a `classify-and-check` callback associated with a
descriptor. Writ must own state classification, operation qualification and
structured invalid-landing evidence. A companion adapter can combine that
semantic operation with the defensive topology data. jolt-hegel should own
sequence generation, shrinking, replay, rule coverage, and bounded journals.

Value-state descriptors expose resolved state and event domains plus an
explicit `:default-transition :keep`. `hegel.writ/value-state-machine` validates
the complete v1 envelope, resolves the declared operation once, and returns an
ordinary `hegel.stateful` machine plus rule/event provenance. It checks explicit
transitions and default keeps along generated histories. Its provenance states
that it does not establish exhaustive state/event coverage, final reachability,
or path constraints; Writ remains authoritative for those checks.

Behavior graphs expose routing with `:capabilities #{:whole-run}`; joins,
environment events, nested specs, shared variables, effects, liveness and
concurrency are not faithfully representable as independent rules from routing
data alone.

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

## Qualification still required before a type-state adapter

A public integration should demonstrate:

- unchanged Writ results when no explorer is configured;
- one grouped Hegel rule for one operation spanning several source states;
- explicit rejection of extra generated arguments and unsupported guards;
- structured distinction between bad target behavior and integration errors;
- non-vacuous per-rule coverage;
- exact replay of the minimized counter defect; and
- no Writ dependency or namespace load for ordinary jolt-hegel consumers.
