# Changelog

Notable changes to jolt-hegel are recorded here. Release links compare the
exact public tags in `chucklehead-dev/jolt-hegel`. This file begins at v0.5.0;
for v0.1.0 through v0.4.0, see the tag and release history in that repository.

## Unreleased

- Upgrade primary CI and tooling pins: Jolt `0.8.36` (keeping the `0.8.1`
  minimum lane), Clojure CLI `1.12.8.1691` (Clojure `1.12.8` / `CLJ-2998`),
  `DeLaGuardo/setup-clojure` `13.8.0`, `typed.clj.checker` `1.4.2`, and
  `shadow-cljs` `3.7.1`. Babashka remains on `1.13.230` due to an upstream SCI
  `lazy-seq` regression in `1.13.231` and `1.13.232`.

- Compile with shadow-cljs for Node (experimental), including advanced
  optimizations. Macro namespaces now declare their own macros for
  ClojureScript; `hegel.host/try-catch-all` picks the catch type from the
  compiler; `resources/hegel/abi.edn` is embedded in compiled output; and JVM
  Clojure without babashka.ffi (as when a ClojureScript build expands macros)
  loads jolt-hegel with a stand-in backend that throws when called. See
  [nbb](docs/NBB.md#compiled-clojurescript-shadow-cljs).

- Add `hegel.core/run-test-async!` on ClojureScript: case functions may return
  promises, each case is awaited before the next is pulled, and draws work
  after an await. Cases run in their own `AsyncLocalStorage` context, so
  unrelated callbacks cannot draw from them and runs may overlap or nest. See
  [nbb](docs/NBB.md#asynchronous-properties).

- Run on nbb (experimental). A koffi backend loads libhegel from the npm
  package Hegel publishes for its TypeScript frontend, and the shared
  implementation gains ClojureScript branches. JavaScript numbers limit exact
  64-bit draws to 2^53. See [nbb](docs/NBB.md).

- Move the test-only vibe.check conformance contract to
  [vibe.check](https://github.com/chucklehead-dev/vibe.check), whose Hegel
  engine module depends on jolt-hegel and runs the suite there. jolt-hegel
  does not depend on vibe.check; it keeps the `hegel.core` characterization
  suite.

- Compile Writ law-plan v3 finite inclusive `Double` refinement ranges into
  native Hegel generators, including refinements nested in supported data and
  collection shapes. Writ remains authoritative for predicate conformance.
- Compile Writ's transparent `{:kind :base}` refinement samplers through the
  existing structural type algebra. Literal-`true` aliases over maps, data,
  and collections inherit native generation and shrinking without restating a
  schema or filtering arbitrary predicates.
- Let Writ law adapters override individual named binders while native Hegel
  derivation supplies the remaining bindings in declaration order. Sparse and
  whole-input overrides have distinct provenance and cannot target the same
  law.

## [0.11.0] - 2026-12-17

- Adopt Jolt 0.8.35 as the primary runtime. Its collector fix removes an
  intermittent invalid-memory-reference failure observed in allocation-heavy
  Writ qualification, and a focused pilot now runs with `JOLT_CHECK_HEAP=1`.
- Upgrade to libhegel 0.53.7, retaining the unchanged 0.53.6 C ABI while
  qualifying improved disjoint-range integer shrinking, fewer redundant shrink
  executions, and more efficient, UTC-date-stable observation-file output.
- Let ClojureCLR safely replace an older checksum-verified native cache entry,
  and scope CI fallback caches to one libhegel ABI/version so upgrades do not
  restore an unusable previous engine before downloading the current asset.
- Add `hegel.check.results/Result` with first-failure and minimized
  `:result-data` projections, including exception evidence.
- Qualify Writ's new property-backend seam without rewriting its source. Its
  real rule, ground-term, and model checks run under both JVM test.check and
  Jolt/Hegel, and both engines detect and semantically minimize a planted bad
  count rule to `1` versus `0`.
- Add bounded portable `keyword`, `keyword-ns`, `symbol`, and `symbol-ns`
  generators to the test.check-style façade.
- Qualify EQL's real recursive query generator, query spec, and parameterized
  query/AST normalization law through the façade with explicit portable EDN
  bounds and a parameter-loss control.
- Preserve generated arguments and original causes when test.check-style
  properties throw, and treat returned throwable values as failures rather
  than truthy passes.
- Add `hegel.check.generators`, a documented source-compatible subset of the
  test.check generator vocabulary backed by native Hegel generation and
  shrinking. Common dependent, collection, weighted, filtered, and recursive
  composition is supported without adding test.check as a runtime dependency;
  size-sensitive and engine-internal operations remain explicit boundaries.
- Carry test.check's deprecated positive/negative integer aliases with explicit
  fixed domains, and qualify them with portable generated transducer programs
  compared across sequence, `sequence`, `eduction`, `transduce`, and `into`
  execution (direct sequence semantics, `transduce`, and `into` on jank, whose
  `sequence` remains a stub and which currently lacks `eduction`).
- Extend the façade with test.check's Latin-1 `char` domain and interactive
  `sample`/`generate` helpers. A pinned Regal pilot runs the upstream generator
  source through the façade and qualifies matching, boundary coverage,
  shrinking, and replay against Regal's independent regex compiler.
- Add `hegel.check.properties/for-all*` and `for-all` so application-owned
  test.check-style property definitions can produce native Hegel properties
  with minimized argument evidence, without claiming runner or rose-tree
  compatibility.
- Add a conservative `hegel.check/quick-check` adapter with numeric seeds,
  completed-case counts, original and minimized argument evidence, and the full
  native result. Size, reporter, RNG, and rose-tree semantics remain explicit
  unsupported boundaries.
- Add callable `hegel.check.clojure-test/defspec` integration. Declared specs
  are ordinary clojure.test vars and can be invoked with a bounded case count
  and seed for source-derived ecosystem qualification.
- Add a pinned JVM persistent-sorted-set pilot that mechanically adapts the
  upstream invariant namespace through the three façade requires, prepares its
  Java implementation, runs selected deterministic specs, and qualifies
  original/minimized evidence with a replayed remove-as-add control.
- Qualify `quick-check` against Writ's pinned, unchanged rewrite rule,
  ground-term, and model checks through Writ's own backend selector. A fresh
  Hegel process must reproduce the same-seed semantic report.
- Keep event and stateful ratio coverage usable on jank without depending on
  its currently unimplemented `clojure.core/rationalize` stub.
- Qualify the Writ law seam against pinned Cognitive Hydraulics and writ-vs-tdd
  source specs. The pilots exercise implication non-vacuity, recursive tagged
  expressions, and compiler/evaluator composition, with planted defects and
  fresh-process requalification.
- Derive direct, same-instantiation recursive Writ data constructors as native
  Hegel recursive generators. Parameter-changing, nested, and mutual recursion
  still require an explicit whole-input generator.
- Project successful stateful histories and confirmed failure journals into
  dependency-free Writ v1 path data with `hegel.writ`. The generic projection
  retains caller-projected command evidence but deliberately does not claim
  Writ `recorded` graph replay semantics.
- Compile Writ v1 value-state descriptors into ordinary Hegel state machines
  with `hegel.writ/value-state-machine`. The dependency-free adapter validates
  the envelope before resolving its operation, checks explicit transitions and
  default keeps, records bounded outcome-only journals, and reports exactly
  which exhaustive and structural Writ semantics remain unchecked.
- Explore supported Writ type-state graphs with
  `hegel.writ/type-state-machine` and Writ's ephemeral
  `state-graph-explorer-plan`. Writ retains refinement classification, target
  resolution, edge-local landing checks, and structured target failures;
  jolt-hegel supplies generated sequences, shrinking, replay, coverage, and
  outcome-only journals. The pinned Writ/Jolt 0.8.35 pilot qualifies both graph
  adapters against planted transition defects.

## [0.10.0] - 2026-12-15

- Upgrade the native engine to libhegel 0.53.6 and audit all 243 exported
  functions, including the new observability settings, callbacks, phase masks,
  and per-case data and metadata APIs.
- Add bounded per-run engine observability. Callers can request native JSONL
  files or receive records through `:engine-observability`, with explicit
  phase selection, redaction, record-count, per-record, and total-byte limits.
  Callback records are delivered only after the native run has been freed;
  generated inputs are not serialized automatically.

## [0.9.2] - 2026-12-01

- `journal/entry!` accepts a zero-argument function to construct expensive
  command evidence only when capture is active.
- Qualify the optional Malli adapter against Malli 0.20.4. The release changes
  diagnostics and tooling outside jolt-hegel's supported schema subset; the
  adapter API and generated-value contract are unchanged.

## [0.9.1] - 2026-11-28

- Named-only final-check requirements now report `:final-checks :passed?` for
  the whole set of named checks. An explicit aggregate minimum keeps its
  existing verdict. [Migration example](docs/STATEFUL_EVIDENCE.md#migrating-an-aggregate-coverage-assertion)

## [0.9.0] - 2026-11-28

- Prepare a trusted candidate corpus and proposed consumer pin in two new files
  with the JVM CLI `hegel.corpus.promote`. [Usage](docs/MATERIALIZED_CORPORA.md#prepare-a-candidate-for-review)

- The SQLite example reports how many candidate histories reached each step
  of a scenario on the same row. The matcher is checked against exhaustive
  subsequence enumeration across 4,665 history/scenario pairs.

## [0.8.0] - 2026-11-28

- Terminal comparisons keep the primary machine's journal when they run
  another machine. Named final checks now use their canonical ID in their
  default failure origin. To replay a recording made with the former default,
  set `:hegel/origin` to `"hegel.stateful/final-check"` in the check's exception.

- Coverage requirements accept the canonical string or keyword rule ID.
  Duplicate IDs such as `:insert` and `"insert"` in one requirement map are rejected.
- Count distinct valid cases per rule or named terminal check. Match an
  ordered scenario within one entity and report the matching event indexes.
- Successful histories carry a version and can be validated without native
  dependencies. Materialization accepts an optional round budget recorded
  in schema-v2 corpora. Existing schema-v1 corpora remain readable.

## [0.7.0] - 2026-11-28

- Export successful stateful command histories through seeded materialization,
  select ordered outcomes, and require valid cases with a completed final check.
  Census-based rule coverage can also require a minimum eligible selection ratio.
  [Stateful evidence](docs/STATEFUL_EVIDENCE.md)

- Missed stateful rule minima now show selections, guard and assumption
  rejections, and applications from valid cases. With a census, the report
  includes eligible steps and the number of steps sampled for that rule.

## [0.6.1] - 2026-11-28

- Check the final model and external store with `:final-check` in
  `hegel.stateful.journal/run!`. A failing check can shrink and return the
  confirmed command journal. Correlate journal IDs with coverage keys using
  `hegel.stateful/rule-id`.
- Set valid-case coverage minima for rule selections, guard rejections, and
  eligible steps. Eligibility requires `:census? true`.
- Honor proxy environment variables through curl in the JVM installer. The
  consumer setup example now uses a dedicated alias, and requiring
  `hegel.generator` no longer prints a warning about `let`.

## [0.6.0] - 2026-11-28

- Require aggregate sequential state-machine rule coverage and diagnose guard
  rejection, selection and failure. Export a bounded redacted command journal
  from a confirmed failure. [Examples and semantics](docs/STATEFUL_EVIDENCE.md).

- A replayed failure with status `:not-reproduced` now carries a `:reason`.
  When another failure replaces it, `:observed-origin` identifies that failure.

- Embedded `clojure.test` assertions use the reported source location in their
  failure origin. Separate lines containing the same assertion can now shrink
  independently. Hosts that omit assertion locations retain form-based origins.
  Recorded assertion origins from earlier versions can differ on replay.
- Time and datetime constructors reject a bound containing both fractional
  fields and identify the ambiguous bound.
- Qualify Jolt 0.8.31 and resolve explicit shared-library overrides against
  their own symbols when a packaged libhegel is already loaded. Statically
  linked Linux and macOS executables reject a nonblank override at startup.

- Collection generators treat `:size` as exact. For example, `{:size 3
  :min-size 1 :max-size 5}` generates three entries. If a supplied bound
  excludes that size, construction fails. Omit `:size` to generate a range.
- Trace and history predicates propagate rejected draws and runner errors.
  Event models reject non-map entries, including nil and false, before
  invoking the model.

- Upgrade to libhegel 0.53.2. Stateful sampled invariants now run with at
  least 1% probability even when the step budget is very large. Shrinking
  abandons a mutation after five consecutive continuations run out of data.
- Generate times and datetimes at a requested precision, including milliseconds
  and nanoseconds. Restrict a date to selected weekdays and months. Existing
  generators keep their microsecond default. Draw UTC instants as portable
  epoch-second/nanosecond maps with `g/timestamp`. See the [temporal examples](docs/UPSTREAM_ADOPTION.md#calendar-and-clock-properties).
- Extract confirmed inputs with `hegel.report/failure-fixtures`. Each entry
  records the failure origin and explicit input, including nil and false.

- Add `g/grammar`, a Clojure data DSL for native grammar string generation and
  shrinking, plus pure `hegel.grammar/compile` for inspection. Validate references,
  operators, bounds, Unicode ranges and nonproductive rules with data paths.
  See [grammar examples](docs/GRAMMARS.md); raw `grammar-str` remains available.

- Adopt lazy Jolt native dependencies and static Linux/macOS packaging through
  the optional `packaging/jolt` root, with verified artifacts and relocation
  tests. Check Jolt's stack-argument ABI capability when available.
- Reuse compiled native generators within each test case, combine component
  labels for shrinking, restore consumed pool values after speculative discard,
  and adopt native default sizes and filter retry counts.
- Add named profiles with concrete replay settings, `:unbounded-choices?`,
  `:print-blob?`, `grammar-str`, weighted stateful rules, source-aware Antithesis
  reporting and fault-paused invariants. Preserve observed failures from
  unrecorded Antithesis workloads without claiming they were replayed.
  See the [adoption report](docs/UPSTREAM_ADOPTION.md) for inherited engine fixes
  and remaining platform/API work.

- Migrate through libhegel 0.51.6 from the new `hegeldev/hegel` monorepo:
  audit all 159 C functions, regenerate jank/CLR bindings, use length-delimited
  UTF-8 views and aggregate returns, and adopt the state-machine builder API.
  Saved native blobs and databases are version-specific; regenerate old failures.
- Retain native `:output` and `:diagnostic` on reported failures. Quiet runs
  preserve the original exception and any explicit fixture input.
- Drive native capture/confirmation and blob replay runs. `final?`, `when-final`
  and `fprn` now follow native capture requests, which can occur repeatedly;
  final result diagnostics and clojure.test reports select the retained failure.
  Add `:stop-on-first-failure?`, `:nondeterminism-strictness` and native caveats.
  Regex generators accept embedded NUL alongside Unicode text.
- Raise the JVM minimum to JDK 25 and use released `org.babashka/ffi` 0.1.3.
  Qualify Babashka 1.13.230, update Malli to 0.20.3, Typed Clojure to 1.4.0
  with explicit namespace opt-in and structured error controls, ClojureCLR to
  1.12.6, and refresh the signed-index jank package pin. These changes are for
  the next release; published v0.5.0 is unchanged. See the
  [migration guide](docs/LIBHEGEL-051-MIGRATION.md).

- Qualify the development checkout with official checksum-pinned Jolt 0.8.30 assets on
  Linux x86_64, Windows x86_64, and macOS arm64 while retaining a full Jolt
  0.8.1 Linux compatibility-floor lane. The final release verification uses 0.8.31. The published v0.5.0/Jolt 0.7.23 contract is unchanged, and a
  current-release arena remeasurement continues to reject a fresh arena per
  temporary-allocation wrapper.

- Record labelled draws and `note!` in the native test-case document, with native speculative rollback for rejected filters, duplicate
  vector/set/map candidates, and recursive retries. Final failures now retain
  a bounded structured `:counterexample` snapshot. Redaction precedes custom
  rendering; raw drawn values are not retained, whole entries are bounded
  before native append, and diagnostic failures cannot change the property
  verdict. See [structured counterexample diagnostics](docs/COUNTEREXAMPLES.md).

- Documented the Jolt and babashka.ffi backend tradeoffs, retained the two
  explicit adapters and Jolt's explicit temporary-pointer ownership, and added
  a cross-runtime contract that checks every canonical ABI signature and
  intentional carrier-policy difference. See
  [the FFI backend evaluation](docs/FFI_BACKEND_EVALUATION.md).

- Add a dev-only, bounded Typed Clojure pilot (`clojure -M:typed-check`) that
  externally annotates the unchanged `hegel.internal.portable-data`. Only
  `text-size`'s body is actually checked; `validate!`'s iterative loop over
  unannotated private helpers cannot be checked without editing `src`, so its
  external annotation is `^:no-check` — its polymorphic
  Limits/InvalidFn/input-result contract is still enforced at a valid driver
  and four named intentionally invalid control namespaces whose exact
  structured errors are checked, but its production body is trusted, not
  checked; runtime validation and existing behavioral tests remain
  authoritative. The optional `:typed-check` alias and its checker dependency
  are invisible to normal consumers. See
  [the Typed Clojure pilot](docs/TYPED_CLOJURE.md) for the exact
  checked/trusted boundary, the two errors an actual run reported, and
  expand/constrain/reject criteria.

- Make compiler join-point acceptance checks independent of assertion settings,
  with assertion-elision and rejected-report/event-journal controls. Clarify
  that the existing manifest version is an opaque compatibility token, not
  declaration source provenance; its value is unchanged.

- Stabilize the optional compiler join-point declaration contract without
  changing its existing identifiers or opaque manifest compatibility token. Exact
  source/provider pins remain independent. Pure cross-host manifest tests and
  a pinned-source Linux compiler gate cover actual matching, runtime advice,
  exception preservation, stale-provider rejection and plain builds. See
  [join-point contracts](docs/JOINPOINTS.md); ordinary property use still needs
  no aspect-capable compiler or instrumentation provider.

- Add `g/big-integer` with explicit arbitrary-width inclusive integer bounds
  and caller-owned canonical ABI buffers, and `g/float32` with exact bound
  validation, native width-32 generation, subnormals and widened-double results.
  Existing int64 `g/integer` and width-64 `g/double` behavior is unchanged.
  New numeric contracts are tested on BB/JVM/Jolt; experimental-host numeric
  qualification remains separate.

- Add the explicit `hegel.operation-events` revision 1 profile through
  `hegel.event-contract/check!` and `check-envelope!`. Generic trace/history
  callers retain their existing event domains; profile validation is separate
  from transport, domain models and bounded linearizability search. See
  [event contracts](docs/EVENT_CONTRACT.md) and ADR0007 for the supported
  trace/history compatibility boundaries and cross-repository evidence.

- Add categorical `event!`, numeric `observe!`, native `:show-statistics?`,
  bounded frontend `:observations?` and explicit `:coverage` requirements.
  Coverage failures are run-level results, not fabricated counterexamples;
  final replay is excluded and unavailable native subphases are not inferred.
  See [observation contracts](docs/OBSERVATIONS.md) for scope and counting rules.

- Add seeded materialization and bounded corpus envelopes with exact UTF-8
  SHA-256 integrity relative to independent consumer pins. Generation requires
  one successful native valid-case run per position; consumption needs neither
  libhegel nor a model dependency. Cross-platform/offline and coordinated db
  pilot evidence landed in Hegel PR86 and aspect-packs PR93; this is not a
  release declaration.
- Add bounded, versioned EDN counterexample bundles and direct native replay
  with explicit provenance compatibility checks. Results capture present
  replay settings; exports omit host exceptions and opt out of traces by
  default. Replay is for trusted artifacts, not a sandbox for hostile blobs.
- Add `g/permutations`, `g/subsequences`, and `g/samples`. They realize finite
  inputs once and return vectors while retaining duplicate source positions;
  replacement samples keep an unbounded default maximum size for nonempty
  inputs. Full permutations intentionally use `O(n²)` positional removal to
  preserve native choice shrinking.
- Make Jolt resource lookup prefer classpath and standalone embedded resources,
  while retaining the source-root fallback. Standalone consumers must embed
  the staged resources directory (with names rooted at `hegel/abi.edn`) and
  deploy and verify the native library separately.
- Preserve the original generator exception when owned span, collection,
  recursion, string, or context cleanup also fails. A cleanup-only failure
  still surfaces; native-discarded recursive retry spans are not closed during
  host unwinding, and no secondary throwable is mutated or attached.
- Upgrade libhegel to 0.36.3 with its complete 103-function canonical ABI and
  regenerated experimental backends. Native time fields now use nanoseconds;
  public `time`/`datetime` retain microsecond bounds and six-digit precision
  through an explicit full-bucket, round-down adapter. Seed/choice streams
  and reproduction blobs are not promised compatible across engine versions.
- Remove the obsolete `:mode` run option with an actionable pre-native usage
  error. `:test-cases 1` is a valid-case budget, not the former no-shrink
  single-test-case mode. Every-step stateful invariant checking remains the
  default; new native sampling, printer and observation APIs are not silently
  enabled by the upgrade.
- Record native stateful-rule spans around complete rounds so the native
  shrinker can attempt whole-step deletion, while retaining existing invariant
  timing and preserving property errors during span cleanup.
- Add `hegel.history/analyze` with decisive linearizability results and an
  explicit global `:max-search-steps` bound (default 100000). Exhaustion is an
  inconclusive marked abort, never a shrinkable false linearizability verdict.
- Audit the canonical ABI against the byte-pinned C header, compiler-measured
  layouts and constants, source option/status/span values, and explicit
  temporal units. Add offline development commands and three-platform CI.
- Give native installers invocation-owned staging files and publish verified
  bytes without deleting the previous cache entry first. Concurrent installers
  accept only checksum-matching winners; unsupported atomic replacement fails
  without removing the existing target.
- Tighten public option validation: documented option maps now reject unknown
 keys, documented booleans must be booleans, and invalid public configuration
 is classified as a usage error before native execution where feasible.
- Add bounded direct self-recursion to the optional Malli adapter, including
  engine-owned depth, leaf-budget, retry, and subtree-hoisting shrink behavior.
- Publish experimental compiler-derived Jolt aspect join points on
  `hegel.core/run-test!` and `hegel.stateful/run!` for property and
  state-machine runs.

## [0.5.0] - 2026-08-31

- Replace the development Babashka fork and private JVM adapter with the
  upstream `babashka.ffi` implementation shared by Babashka and JVM Clojure.
- Preserve the canonical libhegel ABI descriptor and common property API
  across Jolt, Babashka, and JVM Clojure.
- Require FFI-capable Babashka 1.13.220 or later and JDK 22 or later for the
  supported JVM host.

[0.11.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.9.2...v0.10.0
[0.9.2]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.9.1...v0.9.2
[0.9.1]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.8.0...v0.9.0
[0.8.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.6.1...v0.7.0
[0.6.1]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.6.0...v0.6.1
[0.6.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/chucklehead-dev/jolt-hegel/compare/v0.4.0...v0.5.0
