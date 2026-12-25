# jolt-hegel

Property-based and stateful testing for Jolt, Babashka, and JVM Clojure,
powered by [Hegel](https://hegel.dev/).

jolt-hegel generates inputs, finds failures, and asks libhegel to shrink each
failure to a small counterexample. The same Clojure API runs on all three
supported hosts. There is no service to start and no subprocess protocol.

Use it for contracts such as:

- encoding and decoding round-trip;
- normalization is idempotent;
- optimized code agrees with a simpler model;
- arbitrary valid input does not crash a parser; and
- generated command sequences leave a system and its model in the same state.

Keep ordinary example tests for named edge cases and exact output. Properties
are most useful when the input space or sequence of interactions is too large
to enumerate.

## Supported hosts

| Host | Status |
| --- | --- |
| Jolt 0.8.1+ | Supported. Jolt 0.8.36 is the primary CI target on Linux x86_64, Windows x86_64, and macOS arm64. |
| FFI-capable Babashka 1.13.220+ (excluding 1.13.231–1.13.232) | Supported on the same platform matrix (1.13.230 is pinned in CI; 1.13.231 and 1.13.232 hit an upstream SCI `lazy-seq` regression). Linux `-static` builds do not include the required FFI support. |
| JVM Clojure on JDK 25+ | Supported on the same platform matrix. |
| jank | Experimental on Linux x86_64 and macOS arm64. |
| ClojureCLR 1.12.6 on .NET 8 | Experimental on Linux, Windows, and macOS. |
| nbb 1.6.215 on Node 22 | Experimental on Linux, Windows, and macOS. See [nbb](docs/NBB.md). |
| shadow-cljs on Node 22 | Experimental on Linux, Windows, and macOS. See [compiled ClojureScript](docs/NBB.md#compiled-clojurescript-shadow-cljs). |

Current source and the published v0.11.0 pin below call the libhegel 0.53.7 C
ABI through `jolt.ffi` or `babashka.ffi`. Use the matching installer from
whichever source revision you select. The experimental ports reuse the shared
implementation, but their focused CI suites are not yet the supported release
contract.

## Install

Use the published v0.11.0 commit in a dedicated alias. Keeping `:main-opts` out
of this alias lets it run both the installer and your own test runner.

```clojure
{:aliases
 {:hegel
  {:extra-paths ["test"]
   :jvm-opts ["--enable-native-access=ALL-UNNAMED"]
   :extra-deps
   {io.github.chucklehead-dev/jolt-hegel
    {:git/url "https://github.com/chucklehead-dev/jolt-hegel.git"
     :git/sha "651926cd9d62cfd098064b4a31c8f17593fd4ee1"}

    ;; JVM Clojure only. Omit this dependency for Jolt and Babashka.
    org.babashka/ffi {:mvn/version "0.1.3"}}}}}
```

Install the checksum-verified native library with the command for your host:

```bash
jolt -A:hegel -m hegel.install       # Jolt
bb -m hegel.install                  # Babashka; dependency must be in bb.edn
clojure -M:hegel -m hegel.install    # JVM Clojure
```

For Babashka, put the same Git dependency in the top-level `:deps` of
`bb.edn`. JVM consumers need JDK 25+ and the native-access option shown above.
See the [installation and packaging guide](docs/INSTALLATION.md) for complete
host setup, cache and mirror configuration, proxies, native library overrides,
and standalone Jolt packaging.

## Write a property

This property explores Unicode names, optional nicknames, role combinations,
and UUIDs. Hegel shrinks a failing record before the assertion is reported to
`clojure.test`.

```clojure
(ns example.codec-test
  (:require [clojure.test :refer [deftest is]]
            [example.codec :as codec]
            [hegel.clojure-test :refer [with]]
            [hegel.generator :as g]))

(def user-record
  (g/hmap
   {:id (g/uuid)
    :display-name (g/string {:max-size 80})
    :nickname (g/optional (g/string {:max-size 40}))
    :roles (g/set {:max-size 6}
                  (g/sampled-from [:reader :author :admin]))}))

(deftest user-codec-round-trips
  (with {:test-cases 500 :database "" :verbosity :quiet}
    [user user-record]
    (is (= user (codec/decode (codec/encode user))))))
```

Run that namespace with your normal `clojure.test` runner. A passing property
reports one pass. On failure, exploration output is held back while Hegel
shrinks the input, then the minimized assertion is reported.

Build input-independent generators once, as above. Use `g/let` when later
draws depend on earlier values:

```clojure
(g/let [size (g/integer 1 256)
        payload (g/vector {:size size} (g/octet))
        chunks (g/chunkings payload)]
  {:payload payload :chunks chunks})
```

Here the chunks always concatenate to the payload, and both the bytes and the
delivery boundaries can shrink. See the [API reference](skills/jolt-hegel/references/api.md)
for generators, options, custom runners, Malli integration, and run settings.

Existing application-owned generator libraries can instead use the
[`hegel.check.generators`](docs/TEST_CHECK_GENERATORS.md) compatibility subset.
Common test.check composition syntax then produces native Hegel generators;
the same guide covers shared `for-all` property definitions and states the
size, retry, distribution, runner, and shrinking differences.

## Keep useful failure evidence

Every result includes its seed. Rerunning with the same seed, engine, property,
and settings repeats generation. For a durable regression, attach a plain
`:input` to the exception data and extract the confirmed minimized input with
`hegel.report/failure-fixtures`.

Use a stable assertion-site origin rather than putting generated values in the
origin:

```clojure
(throw (ex-info "packet round-trip failed"
                {:hegel/origin "packet-codec/round-trip"
                 :input packet}))
```

Choose an artifact based on what will consume it:

| Goal | Artifact |
| --- | --- |
| Add an ordinary regression test | Projected failure fixture |
| Reproduce the engine choices and failure origin | Replay bundle |
| Inspect or replay commands from a state machine | Successful history |
| Share generated values across runtimes | Materialized corpus with an independently reviewed digest |

See [replay bundles](docs/REPLAY_BUNDLES.md), [stateful evidence](docs/STATEFUL_EVIDENCE.md),
and [materialized corpora](docs/MATERIALIZED_CORPORA.md) for their different
portability and trust boundaries.

## Stateful testing

`hegel.stateful/run!` generates and shrinks command sequences while comparing
a real system with a simpler model. Rules may have guards, weights, generated
arguments, and invariants. Swarm selection varies the active rule subset from
case to case so interactions are explored without hand-authoring every feature
combination.

Stateful coverage can require evidence that important rules and terminal checks
actually ran. The journal API can retain a bounded, redacted command sequence
from a confirmed failure or export a successful history. A SQLite example is
available in [test/sqlite-consumer](test/sqlite-consumer/README.md).

Start with [stateful evidence](docs/STATEFUL_EVIDENCE.md) for rule coverage,
distinct-case minima, named final checks, journals, and scenario matching.
State machines execute sequentially; concurrent execution has a separate design
and is not silently enabled by this API.

## Beyond basic properties

- [Grammars as Clojure data](docs/GRAMMARS.md) generate parser inputs while
  retaining native shrinking. Existing Lark source can use `g/grammar-str`.
- [Observations and coverage](docs/OBSERVATIONS.md) record application events
  and measurements, enforce coverage, and optionally capture bounded native
  engine diagnostics without retaining generated inputs.
- [Trace rules](docs/TRACE_AND_HISTORY.md) check lifecycle, ordering, causal,
  event-model, and bounded linearizability contracts over application events.
- [Malli integration](skills/jolt-hegel/references/api.md#optional-malli-adapter)
  derives Hegel generators for a bounded schema subset when the consumer
  already depends on Malli.
- [Writ integration](skills/jolt-hegel/references/api.md#writ-integration)
  turns stateful evidence into portable Writ paths and explores value-state or
  type-state graphs through versioned, Writ-owned semantics.
- [Structured counterexamples](docs/COUNTEREXAMPLES.md) control retained labels,
  rendering, redaction, and evidence bounds.

## Documentation

The [documentation index](docs/README.md) groups guides by task. Common entry
points are:

- [API reference](skills/jolt-hegel/references/api.md)
- [installation and native packaging](docs/INSTALLATION.md)
- [behavior and replay design](docs/DESIGN.md)
- [architecture and ownership](docs/ARCHITECTURE.md)
- [upstream Jolt and Hegel adoption](docs/UPSTREAM_ADOPTION.md)
- [changelog](CHANGELOG.md)

Maintainers should start with [development](docs/DEVELOPMENT.md),
[architecture](docs/ARCHITECTURE.md), [ABI development](docs/ABI.md), and
[releasing](docs/RELEASING.md). The repository
also ships an [Agent Skill](skills/jolt-hegel/SKILL.md) for adding
evidence-backed property and stateful tests to another project.

## Acknowledgments

The original design drew in part from Kyle Kingsbury (Aphyr)'s
[hegel-clj](https://github.com/aphyr/hegel-clj), including its imperative
generator style, test runner integration, and final replay diagnostics. The
project also builds on the upstream Hegel and libhegel engine.

## License

jolt-hegel is licensed under the [Eclipse Public License 2.0](LICENSE).
libhegel remains under its upstream MIT license; see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
