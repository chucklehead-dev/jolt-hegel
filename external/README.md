# External Hegel pilot packs

These isolated consumers exercise Hegel against real libraries using their
public APIs. The packs cover EQL, Regal, Instaparse and yyjson-jolt, Relatum operation and
law checks, and Writ integrations over Ensemble, Newsroom,
cognitive-hydraulics, and writ-vs-tdd, all at the exact
commits in [targets.edn](targets.edn). Normal Hegel consumers do not resolve
these dependencies. The current pilot uses official Jolt 0.8.35 and libhegel
0.53.10; Linux amd64 and macOS arm64 have dedicated CI jobs. yyjson builds its
vendored C library with `cc`; Windows is outside this pilot's target contract.

From the repository root, with Jolt on PATH and Python 3 installed:

```sh
jolt -m hegel.install setup
python3 script/check-external-pilots.py
# Or: python3 script/check-external-pilots.py --pack yyjson --output /tmp/hegel-pilot
```

Each pack is a separate dependency root under `packs/`. The Hegel dependency is
the current local checkout. The runner records its exact HEAD and refuses dirty
`src`, `resources` or root `deps.edn` files. Target pins are checked against the
manifest. A SHA-256 over both packs' source/dependency files, shared runner and
manifest identifies the generator/model revision; it does not depend on notes
or study prompts. A changed HEAD/revision requires a new artifact, rather than
relabeling an old replay blob.

## Contracts and independent oracles

| Property | Domain/oracle | Broken control |
| --- | --- | --- |
| EQL generated queries | Pinned recursive EQL generator adapted to bounded portable EDN values; EQL's own query spec | Append an invalid nil expression |
| EQL parameterized AST normalization | Nonempty parameterized query expressions; repeated `query->ast`/`ast->query` normalization | Recursively discard parameter maps from the AST |
| Instaparse acceptance | Native grammar strings; separately handwritten parser grammar; recursive/nonrecursive, compact/spaced forms | A parser that excludes zero and compound expressions |
| Instaparse optimization | Fixed `S = A*; A = 'ab'` grammar; normal versus memory-optimized hiccup and enlive trees; confirm optimization is actually used for nonempty input | Lose the optimized tree's child structure |
| Instaparse meaning | Bounded integer/addition AST; independent evaluator versus fully parenthesized print/parse/transform | Transform addition into subtraction |
| JSON roundtrip | Recursive vectors/maps with string keys, nil, booleans, integers -1000..1000 and scalar-valid Unicode strings | Decode top-level null as false |
| JSON Unicode | Independent minimal/raw and fully escaped encoders, including surrogate pairs; compare both decodings with original input | Replace supplementary characters with U+FFFD |
| JSON error offset | Raw NUL after a safe ASCII/multibyte prefix; independent UTF-8 byte count, plus successful subsequent parse | Use character count as a byte offset |
| Relatum truth graph | Pinned real target through a migrated Writ graph; fully explore argument-bearing `eq`, then separately qualify partial selection of unary `truthy?` and `not-of` | Make `not-of` return a keyword, a valid `Any` value but an invalid Boolean landing |
| Relatum query laws | All seven mechanically migrated application-owned relational laws; Writ's declared `Int × Int` domain independently drives Hegel/Jolt and test.check/JVM, complemented by correlated ordering/equality swarms and an explicit int64→BigInt boundary | Make union return only its left input; the original commutativity law shrinks the binders to `{a 0, b 1}` |
| Relatum incremental join | Stateful insert/delete/materialize/dematerialize/watch/unwatch swarm; compare the maintained join after every command with a fresh `what-if` rebuild and a pure join oracle | Update the logical model on `delete-a` but skip the SUT delete, leaving a stale joined row |
| Writ state graph | Deterministic Low/High counter graph; compare valid and invalid states, verdicts, minimized Hegel path, and Writ trace validation | At the rare state `[:High 95]`, advance to invalid `[:High 96]` |
| Writ value-state graph | Inferred turnstile state/event domains; Writ checks all pairs while Hegel explores histories and default keeps | After `Kick` reaches Broken, let unlisted `Coin` incorrectly unlock it |
| Writ rewrite backend | Unchanged pinned Writ rewrite rules, ground terms, and runtime model; compare semantic outcomes under JVM test.check and Jolt/Hegel | Replace `count-cons` with the constant zero and require both engines to shrink it to `1` versus `0` |
| Ensemble life machine | Pinned real target behind a mechanical migration of the application-owned retired `machine`; exercise five events, default keeps, and facade-supplied coverage | Let `Mail` incorrectly revive a dead process |
| Ensemble life laws | Mechanically migrated application-owned laws over finite `Life × Event` ADTs; automatically derive both constructor generators, exhaust all 20 pairs independently, and require both implication paths | The same revival mutation violates the original wake law and shrinks to `Dead + Mail` |
| Ensemble repeated-name matching | Pinned application-owned Writ law over one shared Malli domain, run under JVM test.check and Jolt/Hegel; explicit runtime-target evidence covers equal and unequal binder pairs without claiming a static proof of the recursive matcher | Overwrite the earlier binding instead of rejecting two different values for the same name |
| Ensemble actor behaviour | Writ routes a real gen-server through start → hibernate → wake → stop; Hegel derives initial states and brackets every candidate with fixture cleanup; Writ validates the observed trace and wake-state law | Wake the real actor but report its stale pre-nap value |
| Newsroom application laws | Three unchanged application-owned laws cover URL normalization, implication non-vacuity, and ordered deduplication over derived list binders; real assumed helpers execute while their contracts remain the ordinary Writ check's responsibility | Replace `canonical-url` with identity; also preserve Hegel's discovery that the unbounded calendar law exceeds its four-digit-year implementation domain |
| Cognitive Hydraulics decision and memory laws | Pinned `max-priority-wins`, `numeric-stage`, and `other-state-other-chunk` laws; guarded author-style annotations derive bounded priorities and transparent proposal lists, while a closed Malli map supplies the separate memory law under Hegel/Jolt and test.check/JVM | Select the first proposal, report state-no-change for a nonempty proposal list, or deduplicate chunks without considering their state |
| writ-vs-tdd recursive expression laws | Pinned simplify idempotence and compiler/evaluator agreement; Writ's recursive `Expr` constructors and map binder lower automatically to native Hegel generators | Omit variable-load instructions from compiled programs |

The Writ fork is exact-SHA-pinned. The pack enters through `writ.hegel/explore`;
requiring that namespace loads no Hegel code, while the first exploration
performs the optional backend and native-engine load. Type-state execution uses
Writ's versioned, ephemeral explorer plan so refinement classification and edge
semantics remain Writ-owned; value-state execution uses the portable descriptor
directly. The boundary is documented in
[Writ integration](../docs/WRIT_INTEGRATION.md).

The rewrite-backend pack is a separate qualification of Writ as a consumer of
the test.check-shaped API. Writ selects `:test-check` by default or `:hegel`
before its rewrite namespaces load. CI runs the exact same Writ source once in
each process and compares only pass/fail and minimized semantic meaning—not
engine-specific random streams, trial counts, or shrink paths. Hegel run/replay
also verifies fixed-seed requalification in a fresh process.

Ensemble's repeated-name matcher is the runtime-target qualification case. The
pack mechanically copies the pinned `ensemble.match-spec` and runs its original
`a-repeated-name-rejects-different-elements` law; it does not restate the law in
Hegel. Writ cannot statically qualify the recursive matcher today, so both
generated backends use explicit `:target-mode :runtime`, and their provenance
must say that target source was not checked. Writ still owns the proposition,
binder validation, semantic-path coverage, and verdict. Equal inputs make the
implication false, unequal inputs exercise its conclusion, and the planted
merge-overwrite defect must shrink to a schema-valid, replayable unequal pair.

The JSON identity contract deliberately excludes floats, BigDecimal, ratios,
sets and keyword keys. Their normalization and numeric semantics need separate
properties. The encoders do not use yyjson's writer or data.json as their oracle.
No target library was modified. Broken controls are explicit pack-local
mutations, not claims that the pinned targets have those defects.

Relatum itself pins Writ v0.1.14 and uses the retired named-graph syntax. Its
pack therefore contains the narrowly migrated `truth` declarations and
overrides the Writ test dependency with the exact facade branch. A version-3 run supplies
a bounded generator for `eq` and requires coverage of the full graph. A separate
partial version-2 run covers only `truthy?` and `not-of`, with provenance naming
`eq` as omitted. This graph portion proves operation selection, landing
classification, and packaging rather than Boolean algebra.

The law portion locates the application-owned `relatum.query-spec` at the exact
pinned revision, records its SHA-256, and mechanically migrates its one retired
graph. `writ.hegel/check-laws` then evaluates the original registered
relational propositions against `relatum.query`; they are not copied or
translated into Hegel properties. All seven relational-identity laws run.
Four use automatic `Int` generation; filter idempotence explicitly reaches
`Long/MAX_VALUE`, making its `(inc a)` cross into BigInt; filter-order covers
ascending, equal, and descending bounds; and union commutativity covers equal
and distinct rows. The four unconditional derived-input laws additionally
require confirmed conclusion checks, exercising the non-implication coverage
path without inventing premise counts. A pack-local left-union mutation fails that same original
Writ law and minimizes to `{a 0, b 1}`. The replay process repeats the fixed
seed in a fresh process and compares the stable minimized law evidence; this is
requalification, not yet a replay-bundle claim for the law façade.

The corpus also exposed useful spec-adequacy limits. Relatum's filter-order law
inserts only its two strict endpoints, so its result is always empty; it can
catch replacement rather than composition of filters, but does not demonstrate
non-empty commutation. Self-intersection cannot distinguish intersection from
union, and subtract-empty cannot distinguish difference from always returning
the left operand. These are findings about the source laws, not runner errors.

The same run also qualifies one application-owned namespace without maintaining
a second handwritten copy. The runner locates `relatum.type-spec` in the exact
pinned Git dependency, records its source SHA-256, applies Writ's mechanical
migrator, and explores its real `reading` graph. This proves the source →
migration → Writ facade → Hegel path. Its broad descriptor landing type is not
a useful semantic oracle; semantic law qualification is instead demonstrated
by the query namespace. Relatum's
multi-graph `expr-spec` cannot yet use this route unchanged because current Writ
requires one type-state graph per namespace; that migration boundary is
reported rather than hidden by the pilot.

The Writ pack now applies the same application-owned route to pinned
`ensemble.life-spec`: its retired machine is mechanically migrated and its
source digest recorded. Both original laws run against `ensemble.life` with
Hegel generators derived from Writ's `Life` and `Event` descriptors. A separate
20-pair enumeration checks the source propositions exhaustively: the wake law's
premise is true/false for 7/13 pairs and the passivation law's for 4/16.
Generation-only coverage independently requires both semantic paths and a real
conclusion check, without counting shrink attempts. The existing `Dead + Mail
-> Running` mutation fails the original wake law and minimizes to exactly those
two ADT values without an application generator. A fresh process requalifies
the target, coverage, exhaustive evidence, and control.

The Newsroom pack reads `newsroom.news-spec` from the manifest pin and produces
a law-only source projection by omitting its top-level legacy `graph`, `flow`,
and graph-owned `calls` forms; all selected refinements, helpers, and law forms remain unchanged. This
is necessary because current Writ accepts one type-state graph per namespace
and its mechanical migrator correctly refuses to invent a split for Newsroom's
`day` and `calendar` graphs. The pilot therefore qualifies the existing laws,
not whole-spec graph compatibility.
It is the first facade qualification whose namespace contains Writ assumptions
and whose binders include `(List Nat)` and `(List String)`. The generated run
calls the real assumed Clojure helpers but does not claim their contracts were
qualified; Newsroom's ordinary Writ check owns that evidence. Law and behaviour
plans share one native Hegel lowering for portable collection shapes. The
canonical-URL control redefines only the real target Var during the run, so the
original proposition, helper vocabulary, and Writ evaluator remain unchanged.
The calendar law remains unchanged too, but is qualified as a replayable known
discovery rather than a passing release gate: it quantifies the year as
unbounded `Nat`, while `day-of` adds 2000 and `valid-day?` accepts exactly four
year digits. This keeps the specification-domain mismatch visible instead of
silently narrowing the application's law in the pilot.

The Writ ecosystem pack mechanically migrates four pinned source specs without
copying their laws into Hegel. Cognitive Hydraulics supplies an implication
whose premise combines distinct names and ordered priorities; explicit law
coverage proves that both premise paths and real conclusions ran. writ-vs-tdd
supplies recursive `Expr` values and a compiler/evaluator composition law.
Cognitive Hydraulics derives every binder in its two decision laws from Writ,
including bounded `Prio` refinements and `(List Proposal)`. Its pinned source
predates generator descriptors, so preparation adds the exact full priority
bounds and marks the literal-`true` proposal refinement as a transparent base;
both transformations fail on source drift and leave the upstream checkout
unchanged. Both engines reach empty and nonempty lists and `:select`; native
Hegel's biased doubles also reach `:tie`, without requiring JVM test.check to
randomly duplicate continuous priorities. Its separate memory law continues to use a portable whole-binding
Malli schema. writ-vs-tdd derives its recursive `Expr`, scalar fields, and
bounded map directly from Writ's v2 descriptors. The same pack therefore
qualifies cross-engine generated-law semantics, whole-input seams, native
recursive shrinking, refinement ranges and aliases, and automatic constructor
lowering. Cross-binding relationships remain explicit rather than being
silently approximated.

The incremental Relatum property is a native replay-bundle qualification. Its
model owns bounded logical table sets independently of the accumulated Relatum
database. After every command it compares the incremental join with both a
fresh `what-if` rebuild and a small pure-Clojure join. While a source table is
watched, it also compares `track-transact` additions and deletions with model
deltas. It separately checks the public explicit-materialization predicate,
while watches retain Relatum's distinct ephemeral materialization semantics.
Rule/case minima, eligibility census, a named final check, and a correlated
materialize → result-adding insert → result-removing delete witness prevent
vacuous passes. The skipped-delete control minimizes to the same-row
two-command history `insert-pair → delete-a`; the journal retains only bounded
integer rows/counts and the fresh process replays its native failure blob.

The pinned Relatum revision also has a characterized interaction: watching the
join, explicitly materializing and dematerializing it, then inserting a joined
row leaves the query result correct but returns an empty `track-transact`
change set. The pack records that reduced sequence separately rather than
weakening the positive watch oracle or silently treating it as supported.

## Evidence and bounds

Each Instaparse and yyjson positive run requests 200 valid cases, seed 424242,
no database, and `:phases [:generate]`. The deterministic Writ/Hegel comparison
uses one 30-step case, with coverage requiring the grouped `step` rule to apply.
The facade reads graph topology through Writ's versioned `graph-descriptors`
API and receives type-state execution callbacks through Writ's
`state-graph-explorer-plan` API. No pack-local refinement classifier remains.
The Ensemble control omits an explicit coverage map so the pack also qualifies
the facade's default per-rule application and distinct-case obligations.
The Relatum law run requests 100 cases. Its correlated union input generator
must report at least one equal and one distinct valid case; generator provenance
distinguishes that caller override from the automatically derived scalar law.
Its filter-order and integer-width runs likewise require every named category.
The Ensemble law runs request 250 premise-satisfying cases from the finite
20-pair domain, suppress the generic filtering heuristic in favor of explicit
semantic-path obligations, and require at least one premise-false case in each
original law's separate generation-only evidence run. The exhaustive
source-proposition enumeration checks all 20 pairs independently of those
random counts.
The actor-behaviour run requests 30 cases with normal shrinking. Every case
starts a fresh Ensemble server and teardown stops any process left by success,
failure, or replay. Effectful step replay is reported as `:unchecked`; the
independently observed graph and retained wake-state law remain authoritative.
Named coverage requirements ensure important input categories or commands
occurred; reports retain actual hit counts. This is presence evidence, not
exhaustive coverage or a distribution-quality guarantee.
The property-pack control runs enable normal shrinking and confirmation. The
deterministic Writ control uses generation only and checks the complete failing
prefix. Every control must fail at the intended assertion without flakiness; an
unexpected crash does not satisfy it.

The script then launches a **new process** for replay. The property packs reject
a deliberately mismatched generator revision without executing the body and
check minimized ordinary values against correct and broken behavior. The Writ
pack reads its separately written report, validates the projected Hegel path as
a version-1 `writ.trace`, then reruns the pinned type-state target and confirms
the same 23-command defect. This is deterministic fresh-process reproduction,
not a replay-bundle claim. Every process has a configurable wall-clock timeout
(240 seconds by default).

`target/external-pilot/` holds:

- `execution.json`: process exit statuses and wall time including startup/build.
- Per-pack run/replay EDN reports and logs.
- Each minimized `.value.edn` fixture and version-specific `.replay.edn` bundle.

Execution timings are not application benchmarks. Replay provenance is an
assertion about this controlled checkout; the script does not authenticate
untrusted artifacts. The fixed per-process limit also bounds replay execution.
CI uploads the evidence even when a property or setup step fails.

## Learning agenda

The [study protocol](study/README.md) separates automated conformance evidence
from agent authoring probes and questions requiring human observation. Initial
recommendations and observations live in the study notes. A pack-local helper is
preferred until repeated or correctness-critical needs justify changing Hegel.
