# Documentation

Start with the root [README](../README.md) to install jolt-hegel and write a
first property. The references below are grouped by the task they support.

## Use jolt-hegel

| Task | Guide |
| --- | --- |
| Set up Jolt, Babashka, or JVM Clojure | [Installation and native packaging](INSTALLATION.md) |
| Find a generator, option, or integration entry point | [API reference](../skills/jolt-hegel/references/api.md) |
| Port application-owned test.check-style generators | [test.check-style generators](TEST_CHECK_GENERATORS.md) |
| Express a parser grammar as Clojure data | [Grammars](GRAMMARS.md) |
| Require generated behavior to occur | [Observations and coverage](OBSERVATIONS.md) |
| Test a command model and retain useful evidence | [Stateful evidence](STATEFUL_EVIDENCE.md) |
| Check event traces or concurrent histories | [Trace and history contracts](TRACE_AND_HISTORY.md) |
| Save a minimized native replay | [Replay bundles](REPLAY_BUNDLES.md) |
| Share generated values across runtimes | [Materialized corpora](MATERIALIZED_CORPORA.md) |
| Control counterexample rendering and redaction | [Structured counterexamples](COUNTEREXAMPLES.md) |

The artifact formats serve different consumers. A projected failure fixture is
best for an ordinary regression test; a replay bundle reproduces native engine
choices; a successful history records state-machine commands; and a materialized
corpus carries reviewed generated values across runtimes.

## Understand or extend the implementation

| Topic | Reference |
| --- | --- |
| Source layers, ownership, and lifecycle | [Architecture](ARCHITECTURE.md) |
| Property, replay, and stateful behavior | [Design](DESIGN.md) |
| Canonical native ABI and backend construction | [ABI descriptor](ABI.md) |
| Pinned upstream C-header comparison | [ABI header audit](ABI-HEADER.md) |
| Jolt and Hegel versions and adopted changes | [Upstream adoption](UPSTREAM_ADOPTION.md) |
| FFI implementation tradeoffs | [FFI backend evaluation](FFI_BACKEND_EVALUATION.md) |
| Canonical application event profile | [Event contract](EVENT_CONTRACT.md) |
| Optional compiler-aspect boundary | [Join points](JOINPOINTS.md) |
| Architecture decisions | [ADR index](adr/README.md) |
| hegel.core behaviour pinned for vibe.check, and where vibe.check lives | [vibe.check](VIBE_CHECK_CONTRACT.md) |

Migration records document older compatibility boundaries. They are useful
when upgrading saved artifacts or reading historical code, but are not setup
guides: [libhegel 0.36](LIBHEGEL-036-MIGRATION.md) and
[libhegel 0.51](LIBHEGEL-051-MIGRATION.md).

## Experimental hosts and development

| Topic | Guide |
| --- | --- |
| Set up a checkout and run focused suites | [Development](DEVELOPMENT.md) |
| jank status and verification | [jank](JANK.md) |
| ClojureCLR status and verification | [ClojureCLR](CLR.md) |
| nbb status and verification | [nbb](NBB.md) |
| Bounded dev-only type-checking experiment | [Typed Clojure](TYPED_CLOJURE.md) |
| Release procedure and version pins | [Releasing](RELEASING.md) |
| External consumer and DX studies | [External pilots](../external/README.md) |
| Writ evidence and graph-exploration boundary | [Writ integration](WRIT_INTEGRATION.md) |

The [changelog](../CHANGELOG.md) is the release-by-release record. The
[Agent Skill](../skills/jolt-hegel/SKILL.md) provides a compact workflow for
applying jolt-hegel in another repository.
