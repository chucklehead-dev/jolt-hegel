# Writ integration boundary

The maintained Writ pilot answers two separate questions:

1. Can Hegel evidence be exchanged with Writ? `hegel.writ` projects successful
   histories and confirmed failure journals as Writ v1 paths.
2. Can Hegel explore Writ state graphs? The pilot demonstrates that workflow
   through the Writ-owned `writ.hegel/explore` facade, versioned descriptor,
   and ephemeral execution plan.
   Value-state graphs use a dependency-free descriptor adapter; supported
   type-state graphs use Writ-owned callbacks for runtime semantics.

## Current qualified experiment

The external pack uses the seam prototype from the `casselc/writ` fork at
commit `591ca3877e9297df42bc6dda2e8ad7f6b4e57556` and Jolt 0.8.35. It checks the
same counter under Writ's graph walker and jolt-hegel's type-state adapter. The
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

A second value-state qualification runs the pinned `ensemble.life/step` target.
Ensemble's pinned spec still uses Writ's retired `machine` form, so the pack
copies the application-owned source from its pinned dependency, records its
digest, and applies Writ's mechanical migration to the current `graph` form.
This tests the real target without claiming unchanged source compatibility. A
pack-local mutation revives `[:Dead]` on `[:Mail]` and must be rejected. Its
successful run also qualifies facade-supplied default coverage for all five
event rules. Writ's `never` and `before` constraints remain authoritative and
are reported as not checked by generated exploration. The same migrated
namespace supplies its two original laws to the law runner qualification.

The pack reads topology through `writ.spec/graph-descriptors` and obtains
executable semantics through `writ.spec/state-graph-explorer-plan`; it never
reads Writ's registry, evaluates source forms, or reimplements refinements.
All declared edges for one operation become one Hegel rule. Low and High
therefore remain one `step` rule; splitting them would let swarm selection
remove a mandatory part of the path.

`writ.hegel` has no compile-time Hegel dependency. The pilot begins with no
`hegel.*` namespace loaded, calls the facade, and then verifies that the optional
backend loaded and returned a Writ-owned generated-evidence envelope. `:kind`
explicitly selects a projection when one graph name has both type-state and
value-state descriptors; ambiguity is never resolved by a hidden preference.

## Implemented Writ seams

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

The descriptor alone is insufficient to reproduce Writ's refinement semantics
safely. The fork's `state-graph-explorer-plan` therefore returns a versioned
ephemeral plan with `apply!` callbacks bound to the descriptor, target, graph,
and operation. Writ evaluates the start, resolves target Vars, classifies values
with its real type environment, applies edge-local allowed targets in Writ
order, and distinguishes unclassified values, valid-but-disallowed states, and
target exceptions. `hegel.writ/type-state-machine` validates the plan against
its descriptor before constructing Hegel rules. jolt-hegel owns sequence
generation, shrinking, replay, rule coverage, and bounded outcome-only journals.

Version 1 rejects guards, cases, frames, actors, models, projections, extra or
generated arguments, nonzero state positions, and invariants before executing
the start or a target operation. This is a deliberate semantic boundary, not a
claim that those Writ features are unsupported in principle.

Version 2 adds explicit operation selection for mixed type-state graphs. Writ
selects complete operation groups by symbol, rejects unknown, duplicate,
unsupported, or unreachable selections before executing user code, and records
both selected and omitted operations. Hegel validates that partition against
the full descriptor and applies coverage only to selected rules. Partial
provenance includes `:omitted-operations`; a caller cannot silently obtain a
whole-graph claim by omitting an unsupported edge.

Version 3 supports generated non-state operation arguments and arbitrary valid
state positions. The Writ facade accepts an explicit map from operation symbols
to vectors of Hegel generators. Hegel validates and draws those generators;
Writ inserts the current state value at the declared position, invokes the real
target, and classifies the landing. Generator objects and generated values are
not added to provenance or outcome-only journals. Explicit generators are
required because a declaration such as `Any` does not identify a useful command
domain. Fixed Writ arguments remain unsupported.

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

The graph explorer should not yet include:

- Hegel shrinking of test.check seeds;
- fixed step arguments, guarded cases, or projection edges;
- a second Writ-like graph DSL in jolt-hegel;
- claims that generated exploration is proof; or
- conversion of generic Hegel paths into Writ `recorded` graph fixtures.

The existing Writ walker, model checker and proof stages remain authoritative.
Hegel exploration supplements them and reports `:evidence :generated`; a pass
must never upgrade an unproved Writ obligation.

## Qualified type-state boundary

The maintained pilot demonstrates:

- unchanged Writ results when no explorer is configured;
- one grouped Hegel rule for one operation spanning several source states;
- generated arguments before or after state with Writ-owned invocation;
- explicit rejection of unsupported graph features;
- structured distinction between bad target behavior and integration errors;
- non-vacuous per-rule coverage;
- deterministic fresh-process reproduction of the minimized counter defect;
- no Writ dependency or namespace load for ordinary jolt-hegel consumers; and
- no Hegel namespace load merely from requiring Writ's optional facade.

The separate Relatum pilot qualifies both a full version-3 plan and a genuinely
partial version-2 plan against the pinned `relatum.expr` target. The full run
supplies a bounded generator for argument-bearing `eq`; the partial run selects
unary `truthy?` and `not-of` and names `eq` as omitted. A planted non-Boolean
landing is rejected.

That pilot uses a pack-local migration because the pinned Relatum application
still uses retired Writ graph syntax. Corpus testing found a further migration
boundary: `relatum.expr-spec` contains three legacy type-state graphs, while
current Writ permits one per namespace. The migration command now refuses that
shape with a split-namespace diagnostic instead of producing a partial rewrite.
Consequently, the pilot validates the target and migrated graph semantics, not
unchanged application-spec loading. A consumer-owned Relatum migration/split is
required before the real multi-graph `expr-spec` can become the qualification
fixture. The single-graph, application-owned `relatum.type-spec/reading`
baseline is separately qualified after applying the pinned Writ migrator and
recording the original source digest.

Graph exploration does not execute Writ `(law ...)` forms. The separate
`writ.hegel/check-laws` workflow now supplements it: Writ exposes an ephemeral
version-2 or version-3 evaluator plan for explicitly selected universal laws, and
`hegel.writ/law-properties` supplies native generation, shrinking, and replay.
The original registered Writ proposition remains the oracle and invokes the
real target implementation; there is no hand-translated Hegel property.

The backend derives binding generators for Writ's portable scalars, literals,
options, unions, tuples, lists, vectors, sets, maps, and fixed maps. Law and
whole-behaviour plans share this structural lowering rather than maintaining
two subtly different generator paths. Version 2 plans also carry portable Writ
data descriptors. Constructor fields and instantiated type parameters are
lowered to native Hegel generators and recorded in callback-free provenance.
Direct recursion at the same type instantiation uses Hegel's native recursive
generator; nested, parameter-changing, and mutual recursion remain explicit
boundaries. Version 3 additionally carries portable refinement sampling
descriptors. Finite inclusive `Double` ranges compile directly or through
supported nested data and collection shapes. A literal-`true` refinement may
instead declare `{:kind :base}` and reuse its structural base generator and
shrinker; this is a transparent alias, not predicate filtering. Writ rejects
`:base` sampling for nontrivial predicates and remains the conformance oracle
for every generated value. Refinements without a supported descriptor still
require an explicit generator and fail with an actionable setup error rather
than silently approximating their predicates. A
caller may sparsely provide `:binding-generators` for those bindings while
Hegel derives their portable siblings in declaration order. A caller may also
override a law with one whole-binding-vector generator for correlated values;
the two forms cannot target the same law. Writ
validates the vector and declared types before target invocation. Each law runs
separately and a failure carries the minimized binding map; callbacks,
generators, and proposition ASTs do not enter portable provenance.

Specs may contain Writ assumptions. Generated evaluation calls the real
assumed functions, but this integration does not independently test or prove
their assumed contracts. The ordinary Writ check remains responsible for that
qualification; a generated pass is not evidence that the assumptions hold.

Version 2 also labels Writ's semantic path for every evaluation:
`:hypothesis-true`, `:hypothesis-false`, or `:unconditional`.
`hegel.writ/law-coverage` converts a run's structured observations into
run-level non-vacuity evidence with optional minimum true, false, and conclusion
counts plus a maximum discard ratio. It accepts only an explicit
generation-only run with observations enabled. This prevents targeting,
shrinking, and confirmation attempts from inflating the evidence. A normal
shrinking run and this evidence run therefore have separate purposes; coverage
failure is never presented as a shrinkable counterexample. Deterministic
per-spec, target, and law labels keep the underlying observation report stable;
the summarizer also requires exactly one matching semantic path for every
completed valid, invalid, or interesting case. The labels prevent accidental
application-event collisions and detect conflicting paths, but are not a
security boundary against a deliberately forging target.

The law runner deliberately rejects closed and existential laws, nested
quantifiers, deferred termination obligations, and behaviour variables. It
also does not reproduce Writ's fitted/related
test.check generators or adequacy phase. A successful run is
`:evidence :generated`, never proof or a replacement for `writ.spec/check`.

Applications that already own Malli schemas can instead use
`writ.generated/check-laws`. Its `:domains` map assigns either one
`{:malli schema}` descriptor to every selected law binding or one closed,
symbol-keyed Malli map schema to the complete binding set. `:backend` selects
`:test-check` or `:hegel` without changing that domain. Writ validates exact
law and binding coverage before resolving either optional adapter, retains the
original proposition as the oracle, and returns a common Writ verdict envelope
with backend-specific details under `:backend-report`. The test.check path uses
Malli's stock generator on the JVM. The Hegel path calls
`hegel.malli/generator` directly and therefore works on Jolt without loading
Malli's test.check generator stack.

Portable `:law-coverage` requirements expose the same Writ semantic-path
counts with either backend: true and false implication hypotheses, conclusion
checks and outcomes, and discard ratio. test.check collects these in a second
always-completing generation pass; Hegel uses its confirmed generation-only
observation pass. Shrinks and replays therefore cannot inflate non-vacuity
evidence. A coverage failure is a run verdict, not a fabricated shrinkable
counterexample.

The maintained pilot uses one closed user schema against both backends. Both
pass the conforming target and shrink the same planted roundtrip drift to a
schema-valid user. An implication law additionally requires both semantic
paths, and a schema constrained to the true path fails the false-path
obligation under both engines despite satisfying every generated conclusion.
The Hegel backend also qualifies Ensemble's real
`waking-is-only-from-hibernation` law from finite Malli schemas for `Life` and
`Event`; it covers both implication paths, and the existing
dead-process mutation minimizes to `Dead + Mail`. This checks portable
semantics, not identical enumeration or shrink paths.

That original Ensemble spec is not a JVM cross-backend fixture: the same
namespace also specifies actor calls, loads `ensemble.actor`, and therefore
requires `jolt.fibers`. The JVM qualification deliberately does not project or
copy the law into a synthetic namespace. This is a useful Writ authoring gap:
applications wanting multi-runtime law runners should be able to keep portable
laws separate from host-specific executable/call specifications.

The maintained Relatum qualification runs all seven original query laws. It
combines automatically derived `Int` binders with whole-input swarms for
equal/distinct union rows and ascending/equal/descending filter bounds, plus an
explicit `Long/MAX_VALUE` case whose derived value becomes BigInt. The planted
left-only union fails the original commutativity proposition and minimizes to
`{a 0, b 1}`. Writ's portable structural profile now compiles that law's
declared `Int × Int` domain independently through Hegel/Jolt and
test.check/JVM, without a parallel Malli schema; both backends find the same
minimal values. Independent binders do not deliberately construct
relationships such as equal versus distinct or ascending versus descending
inputs, so the manual Hegel swarm remains useful when every category must be
generated deliberately.

Pinned Ensemble is the second application corpus. Its mechanically migrated
`life-spec` retains two universal laws over the finite `Life` and `Event` data
types. Hegel now derives both inputs directly from Writ's constructor
descriptors. An independent exhaustive pass checks all 20 constructor pairs and
finds the expected 7/13 and 4/16 true/false premise splits. Confirmed
generation-only coverage requires both paths and a real conclusion check. The
existing dead-process revival mutation still fails the original wake law and
shrinks to `Dead + Mail` without a caller generator.

## Whole-behaviour execution

`writ.hegel/check-behavior` closes the gap between graph exploration and a real
application workflow. Writ emits an ephemeral version-1 plan containing the
input shape and authoritative trace checker. `hegel.writ/behavior-property`
derives common input shapes (or accepts one caller generator), starts a fresh
fixture for every generated and shrink-replayed candidate, invokes the caller's
real executor, and tears the fixture down after execution.
When execution and cleanup both fail, the semantic execution failure remains
primary and cleanup is retained as a suppressed throwable.

The executor returns a complete Writ trace whose input must equal the generated
input. Writ checks routing, outcomes, temporal patterns, and retained value
laws. It may decline to replay source functions that perform host, state, I/O,
or time effects; those limitations remain in `:unchecked` but do not negate an
independently observed conforming trace.

The maintained Ensemble qualification uses this seam against a real
gen-server: start, request hibernation, wake by call, observe the incremented
state, and stop. A planted alternate still wakes the actor but reports the stale
pre-hibernation value; Writ's value law rejects it and Hegel shrinks and
reproduces the failure. This exercises actor behavior, not merely the pure
`ensemble.life/step` model.

## Cognitive-hydraulics qualification

`yogthos/cognitive-hydraulics` is the strongest next DX candidate found in the
current Writ ecosystem. Its five application specs contain 118 laws, including
22 implications, and the implementation is pure and JVM-loadable. It adds
pressure absent from the present corpora: bounded `Double` refinements, deeply
nested maps, structured preference lists, and correlated premises such as
distinct operators with ordered priorities.

The maintained decision slices are `max-priority-wins` and `numeric-stage`.
The pinned
upstream `Prio` predicate already defines the finite interval but predates
Writ's generator descriptors. Preparation makes one guarded transformation to
the copied spec, adding `{:generate {:kind :range :min -1000.0 :max 1000.0}}`
to exactly that declaration. This models the one-time annotation a spec author
would make; it neither changes upstream nor weakens the predicate. Preparation
fails if the reviewed source form drifts, and provenance retains the digest of
the unmodified upstream source.

With that annotation, `{:domains {:from :writ}}` derives all four binders.
Hegel on Jolt must expose two full `[-1000.0, 1000.0]` native
`:writ-refinement` domains, while test.check independently compiles the same
plan on the JVM. Coverage requires both the `a != b && pa > pb` path and its
complement; a planted first-proposal implementation still fails with a
domain-valid, symbol-keyed minimized input. The engines agree on those
semantics and Writ-owned source evidence, not on random streams, case counts,
minimized values, or shrink paths. This preserves the original Writ law and
refinement predicate as the oracles.

The same guarded preparation marks the literal-`true` `Proposal` refinement as
transparent with `{:generate {:kind :base}}`. Writ can then derive
`(List Proposal)` through its existing list, fixed-map, keyword, and nested
`Prio` generators. The unchanged `numeric-stage` law reaches empty and
nonempty lists plus real selections under both engines; native Hegel's biased
double generation additionally reaches ties. Equality of two independently
sampled continuous priorities is not required from JVM test.check. A planted
state-no-change implementation fails, shrinks to a nonempty valid proposal
list, and replays. Native provenance retains the complete
`Proposal → fixed map → Prio range` derivation without embedding predicates or
backend generators.

`hyd.memory-spec` is the follow-up for nested schema authoring and shrink
quality. Its maintained `other-state-other-chunk` slice generates two bounded
nested states, an operator map, goal and utility from one binding schema.
Coverage confirms equal and unequal state pairs. A planted deduplicator that
ignores state fails with distinct minimized states and a reproduced,
schema-valid input. The same schema, law, coverage obligations, and defect now
run under JVM test.check as an independent check of the adapter and domain.
The pinned spec predates Writ reserving `Unit`; preparation applies the reviewed
domain-specific `SimilarityUnit` rename. Writ's migrator reports the collision
and candidate review locations without attempting an unsafe global rename.

Transparent base sampling deliberately requires the literal predicate `true`.
Nontrivial structured predicates still need a sound portable sampler or an
explicit caller-owned generator; neither runner filters arbitrary predicates.
