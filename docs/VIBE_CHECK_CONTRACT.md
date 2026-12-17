# vibe.check conformance contract

This is the acceptance test for extracting `vibe.check`, an engine-independent
property-testing API, out of jolt-hegel. It moves no code. It pins today's
`hegel.core` behaviour and defines the contract that both Hegel and test.check
must meet, so the extraction can be judged by tests rather than by review.

Everything here is test-only and lives on the `test` path:

| Piece | Location |
| --- | --- |
| Result schema and predicates | `test/vibe/check/conformance/result.clj` |
| Generator descriptions | `test/vibe/check/conformance/gen.clj` |
| Properties, `for-all`, trial context, control signals | `test/vibe/check/conformance/property.clj` |
| Engine contract, preflight, replay | `test/vibe/check/conformance/engine.clj` |
| Replay identity | `test/vibe/check/conformance/identity.clj` |
| Reference adapters | `test/vibe/check/conformance/engine/{hegel,test_check}.clj` |
| Shared corpus | `test/vibe/check/conformance/corpus.clj` |
| Hegel characterization | `test/hegel/characterization_test.clj` |

Run the whole contract with `bb test --suite conformance` (or `jolt -M:test
--suite conformance`, `clojure -M:jvm:test --suite conformance`). It is also part
of the default aggregate, so existing consumers and the contract are checked
together.

## Properties

A property is a plain map. Its body receives one argument: a map from keyword
binding names to generated values.

```clojure
(require '[vibe.check.conformance.gen :as gen]
         '[vibe.check.conformance.property :as p :refer [for-all]])

(def roundtrip
  (for-all {:id "codec/roundtrip"}
    [user (gen/hash-map {:id (gen/integer 1 99)
                         :roles (gen/set (gen/elements [:reader :admin]))})]
    (= user (decode (encode user)))))
;; => {:vibe.check/property 1 :id "codec/roundtrip"
;;     :bindings [[:user [:hash-map ...]]] :requires #{} :fn ...}
```

`for-all` binds symbols, and the binding map keys are the matching keywords.
`:id` is required: it is the stable property origin used for replay. A falsy
return value is a failure (`:falsified`); a thrown exception is a failure
(`:thrown`). Property definitions are validated when they are built: unknown
capabilities in `:requires`, non-keyword or duplicate binding names, and values
that are not generator descriptions are usage errors.

### Generators

A generator is a structural description such as `[:integer 0 10]`. The v0.1
set is `integer`, `boolean`, `elements`, `just`, `tuple`, `vector`, `set`,
`hash-map` (fixed keys), `fmap`, `bind`, `such-that`, and `native`. Each engine
compiles descriptions itself and may refuse one it cannot implement faithfully;
`native` wraps an engine-specific generator that only that engine compiles.

`for-all` checks only that each binding is a description (its head is known).
The whole tree is validated before any engine compiler runs: arity, integer
bounds, size options (`:min-size`/`:max-size` only, non-negative, ordered),
non-empty `elements`, function arguments, and every nested description. A
`bind` result and a description passed to `draw!` are only known while
generating, so they are validated then. Every validation failure is an
`:error` result at `:phase :compile` naming the description and a `:reason`
(with `:during :generation` for the late ones). If an engine's compiler still
throws, the run is `:error` at `:compile` with `:reason :compiler-exception`.

The common guarantee is domain validity and property semantics. Generated
values, frequencies, size schedules, shrink paths and exact minima are not
promised to match across engines.

### Trial context and capabilities

Operations that run inside a property body go through the engine running the
trial, and each needs a capability:

| Operation | Capability | Hegel | test.check |
| --- | --- | --- | --- |
| `assume!` | `:assume` | yes | yes |
| `draw!` | `:draw-during-trial` | yes | no |
| `target!` | `:target` | yes | no |
| `event!` | `:events` | yes | no |
| `observe!` | `:observations` | yes | no |

Run and replay capabilities are `:shrinking` (both), `:portable-replay` (both;
it needs no engine) and `:native-replay` (Hegel only).

A property that uses any operation other than `assume!` declares it:

```clojure
(for-all {:id "cache/keys" :requires #{:draw-during-trial}} [n (gen/integer 0 5)]
  (let [ks (vec (repeatedly n #(p/draw! (gen/integer 0 9) "key")))]
    ...))
```

The declared set is checked before anything else. An engine that lacks a
declared capability returns `:unsupported` with `:phase :preflight` and never
calls the body. If an undeclared operation reaches an incapable engine, the
operation throws a control signal (`::p/unsupported`), and the runner turns it
into `:unsupported` with `:phase :trial`. It is never a `:fail`, and the run
carries no failure evidence. A capable engine runs an undeclared operation but
reports it under `:warnings` as `:undeclared-capabilities`.

## Results

Results are plain versioned maps. Nothing extends a protocol to `Object`; use
the predicates in `result.clj` (`explain-run`, `run?`, `trial?`, `pass?`,
`fail?`, `verdict?`, `semantic-outcome`).

### Trial outcome

```clojure
{:outcome  :pass | :fail | :discard
 :bindings {:x 500}                 ; keyword keys: this is the portable example
 :cause    {:kind :falsified}       ; :fail only
           ;; or {:kind :thrown :type "class ..." :message "..." :data {...}}
 :discard  :assumption | :generator} ; :discard only
```

### Run result (version 1)

```clojure
{:vibe.check/result 1
 :status            :pass | :fail | :exhausted | :unsupported | :error
 :engine            {:id :hegel :version "jolt-hegel/0.11.0 libhegel/0.53.7"}
 :property          {:origin "codec/roundtrip" :fingerprint "<sha256>" :revision "2"?}
 :requires          #{...}          ; declared
 :capabilities-used #{...}          ; actually exercised
 :counts            {:requested n   ; valid trials asked for (:trials option, default 100)
                     :trials n :passed n :discarded n} ; engine-specific, never compared
 :discards          :none | :some | :all
 ;; exactly one of these, matching :status
 :completion  :trials | :search-space                                 ; :pass
 :failure     {:original trial :minimal trial}                       ; :fail
 :exhausted   {:discard :assumption | :generator}                     ; :exhausted
 :unsupported {:phase :preflight | :trial | :compile
               :capabilities #{...} :operation draw!?                 ; :preflight/:trial
               :generator [...] :reason ...}                          ; :compile
 :error       {:phase :compile | :run :message "..." :data {...}} ; :error
 ;; optional
 :replay      {:native reference}   ; when the engine has native replay
 :warnings    [{:kind :undeclared-capabilities :capabilities #{...}}]
 :engine-data {...}}                ; engine-specific, never compared
```

Only `:pass`, `:fail` and `:exhausted` are verdicts about the property.
`:unsupported` means the property asked for something the engine cannot do, and
`:error` means the property definition or the engine is broken. An invalid
generator description is `:error` at `:compile`; a valid description an engine
cannot honour (another engine's `native` generator) is `:unsupported` at
`:compile`.

## Trial and attempt budgets

`:trials` requests a number of **valid** trials: trials that were neither
discarded by `assume!` nor rejected by a filtering generator. A run is `:pass`
only when

* `:completion :trials`: at least `:requested` valid trials passed; or
* `:completion :search-space`: the engine proved it had tried every distinct
  input first. Hegel does this for a property with no inputs; test.check never
  does.

Discards do not count toward the request. Each engine has a separate attempt
budget, and when it runs out before the request is met, the run is
`:exhausted`, never a thin `:pass`:

* Hegel's budget is its own: its `:test-cases` already counts valid cases, and
  its `FilterTooMuch` health check ends a run that rejects too much.
* The test.check adapter allows `:max-discard-ratio` discarded attempts per
  requested trial (default 10). It asks test.check for that many attempts and
  stops evaluating once the request is met.

Budgets are engine-defined, so a property near the boundary can be `:pass` on
one engine and `:exhausted` on the other. The corpus uses discard rates that sit
clearly on one side (about 50% and about 1%).

## Discards

Engines count discards differently: Hegel counts invalid cases against a health
check (`FilterTooMuch` after 50 rejections with no valid case), while
test.check's `such-that` retries inside generation and fails after 10 tries.
The contract therefore compares discard behaviour, not counts or budgets:

* `:none`: no trial was discarded;
* `:some`: some trials were discarded and the run reached a verdict;
* `:all`: the run was `:exhausted`, with the class of the discard that caused
  it: `:assumption` (`assume!`) or `:generator` (`such-that`).

## Replay

There are two replay paths.

A **portable example** is a failing run's minimal bindings, the expected cause,
and the property identity. `replay-portable` re-runs it against the property
with no engine, so an example found by either engine can be kept as a
regression whichever engine the suite uses.
`assume!` is honoured; `target!`, `event!` and `observe!` are accepted and
ignored because they cannot change a verdict. `draw!` is `:unsupported`, since
a concrete example records no mid-trial choices.

A **native replay reference** asks the originating engine to reproduce its own
search. For Hegel it wraps a `hegel.replay-bundle`. It makes no cross-engine
promise.

```clojure
{:vibe.check/native-reference 1
 :engine   {:id :hegel :version "jolt-hegel/0.11.0 libhegel/0.53.7"}
 :property {:origin "..." :fingerprint "..." :revision "..."?}
 :bundle   {:format :hegel/replay-bundle ...}}
```

### Identity

A replay reference is accepted only by the property it came from:

* `:origin` is the property's `:id`, chosen by its author and stable across
  edits and file moves;
* `:fingerprint` is the SHA-256 of a canonical text of the binding structure
  and `:requires`. Map keys and set members are sorted, so every host computes
  the same digest (the test pins one);
* `:revision` is optional and author-maintained.

Functions inside `fmap`, `bind` and `such-that`, and `native` generators, are
opaque to the fingerprint. When one changes meaning, bump `:revision`.

Native replay also checks the engine id and version. Any mismatch returns
`{:status :incompatible :mismatches [...]}` before the property runs. The Hegel
adapter maps identity onto bundle provenance (`:property-id` from `:origin`,
`:generator-revision` from `:fingerprint`, `:model-revision` from `:revision`),
so Hegel's own provenance check is a second guard.

## Engine contract

The reference adapters are plain maps, not protocols:

```clojure
{:id :hegel
 :version "..."
 :capabilities #{...}
 :compile (fn [description] engine-generator)
 :run (fn [property compiled-bindings opts] run-result)
 :replay-native (fn [property reference opts] replay-result)} ; optional
```

`engine/check` owns preflight: it refuses missing capabilities and compiles
every binding before it calls `:run`. Seeds and trial counts pass through `opts`
and keep engine-specific meanings.

## What the suites prove

**Hegel characterization** (`hegel.characterization-test`) pins current
`hegel.core` behaviour: ordinary draws, the fact that `run-test!` ignores the
property's return value, partial and total assumptions (total rejection throws a
`FilterTooMuch` run error), thrown failures and their origins, nondeterminism as
a flaky `:error`, dependent mid-test draws, `final?`, `target!` (a non-finite
score is a native error that escapes the run), opt-in events and observations,
boundary shrinking, the Hegel-only `[5 5]` bind/filter minimum, and replay
bundles with provenance refusal.

**Shared corpus** (`vibe.check.conformance.corpus-test`) runs each property
unchanged on Hegel and test.check and checks:

* every result conforms to the schema and matches its semantic outcome;
* every `:pass` reached the requested number of valid trials, and a smaller
  attempt budget turns a half-discarding pass into `:exhausted`;
* domain validity and correlated inputs (`bind`, dependent bounds);
* falsified, thrown, correlated and collection failures, where both the original
  and minimal examples must be real counterexamples in the domain (minima may
  differ);
* partial and total discards by class;
* capability refusals at preflight (the body is never called), at trial time
  (never `:fail`), and at compile time;
* malformed descriptions (nested, size options, `bind` results, `draw!`
  arguments) are `:error` at `:compile` on both engines;
* the original and minimal examples from either engine still falsify the
  property when re-run with the engine-independent example evaluator. This
  shows the evidence is portable data. It does not yet show that the other
  engine's runner accepts and executes the example: no engine exposes an
  "execute this example" entry point in this contract yet.

**Replay identity** (`vibe.check.conformance.replay-test`) checks Hegel native
replay and every refusal path: another origin, changed inputs, a new
requirement, a bumped revision, another engine version or engine.

**Result schema** (`vibe.check.conformance.result-test`) covers the five
statuses, exclusive status payloads, malformed results, and property definition
validation.

## Deliberately out of scope

The portable engine, stateful portability, Malli and Writ adapters, the
test.check compatibility façade, test.check native (seed) replay and test.check
support for events and observations are deferred until the two engines have
settled this contract. Per-engine options such as seed and size have no shared
meaning yet.
