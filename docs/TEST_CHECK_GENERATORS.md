# test.check-style generators

`hegel.check.generators` is a source-compatible subset of
`clojure.test.check.generators`. It is for application-owned generator code
that should run on Hegel without being rewritten into a second vocabulary.

```clojure
(ns my-app.generators
  (:require [hegel.check.generators :as gen]))

(def user-gen
  (gen/let [id    (gen/choose 1 100000)
            name  gen/string-alphanumeric
            roles (gen/vector (gen/elements [:admin :member]) 1 3)]
    {:id id :name name :roles roles}))
```

`user-gen` is an ordinary native Hegel generator. It can be passed to
`hegel.core/draw!`, Hegel properties, state-machine commands, and Writ's
explicit generator seams. It is not a test.check `Generator` record and cannot
be passed to `test.check/quick-check`.

## Compatibility contract

| API | Compatibility | Important difference |
| --- | --- | --- |
| `return`, `choose`, `elements`, `fmap`, `bind`, `one-of`, `tuple` | Source and domain | Native Hegel shrinking and distribution |
| `let` | Source and domain | Produces a native Hegel generator |
| `vector`, `list`, `set`, `map`, `hash-map`, `vector-distinct` | Source and domain for supported arities/options | Hegel owns collection retries and shrinking |
| `frequency` | Source and weighted domain for integer weights | Native choice shrinking, not rose-tree order |
| `recursive-gen` | Source and recursive shape | Hegel depth/leaf budgeting replaces size recursion |
| `such-that`, `not-empty` | Domain | Hegel rejects a case after its native retry budget |
| `boolean`, strings, keywords, symbols, `small-integer`, `nat`, `large-integer` | Familiar value generators | No test.check size ramp; lexical values use an explicit bound; see below |
| `pos-int`, `neg-int`, `s-pos-int`, `s-neg-int` | Deprecated test.check aliases | Fixed domains derived from this façade's `nat` |
| `char` | Source and Latin-1 domain | Hegel generates a native character through its string engine |
| `sample`, one-argument `generate` | Source, count, and value domain | Eager native Hegel values; no size ramp and random streams do not match test.check |

The façade currently excludes engine-specific operations such as `make-gen`,
`call-gen`, `no-shrink`, `sized`, `resize`, and `scale`. It also rejects custom
`:max-tries` and `:ex-fn` options instead of pretending Hegel has test.check's
retry behavior.

`small-integer` and `nat` use fixed `[-100,100]` and `[0,100]` domains.
Consequently, the deprecated integer aliases use `[0,100]`, `[-100,0]`,
`[1,101]`, and `[-101,-1]`, respectively. They exist because Clojure's own
generative tests and established libraries still use those names.
Unconstrained collection and string lengths use Hegel's own exploration model.
Code whose correctness depends on test.check's current size parameter is not
source-portable yet; use explicit bounds in shared generator libraries.
The two- and three-argument `generate` overloads exist so adapted namespaces
load, but reject test.check size and seed arguments with an actionable error.

Shrunk values, random sequences, and branch preferences are not promised to
match test.check. The useful promise is that generated values satisfy the same
stated domain while Hegel retains native shrinking, replay, targeting, and
composition.

## Cross-runtime qualification

The maintained generator suite adapts Clojure's generative transducer test into
portable data: integer inputs plus vectors of tagged operations. Each program
is interpreted independently as a sequence pipeline and as `sequence`,
`eduction`, `transduce`, and `into` execution. jank currently lacks `eduction`
and its `sequence` implementation is still a stub, so its shared smoke compares
direct sequence semantics with `transduce` and `into`; the JVM, Jolt, Babashka,
and ClojureCLR qualify all five. Coverage requires every
operation plus high-risk partition/index/termination orderings to occur. A
planted indexed-transform defect must fail, shrink, and reproduce.

A pinned Regal pilot takes the library's actual generator source, replaces
only its `clojure.test.check.generators` require with this façade, and checks
that generated strings match Regal's independently compiled regular
expressions. Coverage includes alternation arms, optional/repeated boundaries,
anchors, classes, captures, negation, and line breaks. A narrowed alternation
matcher is the planted defect and must fail, shrink, and replay.

## Shared property definitions

`hegel.check.properties` provides `for-all*` and the `for-all` macro for
application-owned properties that should keep familiar test.check binding
syntax:

```clojure
(require '[hegel.check.properties :as prop])

(def addition-law
  (prop/for-all [x (gen/choose -100 100)
                 y (gen/choose -100 100)]
    (= (+ x y) (+ y x))))

(hegel.core/run-test! {:test-cases 200} addition-law)
```

The generated bindings are independent, as they are in test.check. A false or
nil result becomes a shrinkable Hegel failure whose `:input` is the argument
vector; a thrown exception retains the original throwable as cause and result.
The returned value is a Hegel property function, not a test.check rose tree.
False, nil, returned throwable values, and thrown predicate exceptions all
retain the generated argument vector for shrinking and replay. Thrown
exceptions remain available as the compatibility result and as the cause of
the native Hegel failure.

Implement `hegel.check.results/Result` when a property needs to return a
verdict plus structured diagnostic data. `quick-check` reports the first
failure's data at `:result-data` and the confirmed minimum's data at
`[:shrunk :result-data]`. Protocol methods are evaluated once per trial. Keep
the data bounded and portable if it will enter logs or application artifacts;
throwables are in-memory evidence and are not automatically redacted.

`hegel.check/quick-check` runs such a property with test.check's argument order
and the portable result keys used by existing libraries: `:pass?`, `:result`,
numeric `:seed`, `:num-tests`, original arguments at `:fail`, and confirmed
minimal arguments at `[:shrunk :smallest]`. The complete Hegel result remains
available at `:hegel/result`. Only `:seed` is supported. `:max-size`,
`:reporter-fn`, unknown options, test.check RNG state, and rose-tree statistics
are rejected or omitted rather than approximated. `defspec` is provided as a
separate clojure.test integration surface.

`hegel.check.clojure-test/defspec` defines a clojure.test test var and retains
test.check's useful callable-spec workflow:

```clojure
(defspec addition-spec 200 addition-law)

(addition-spec)                 ; declared 200 cases
(addition-spec 25 :seed 42)     ; bounded local or corpus qualification
```

The declaration accepts the usual omitted, numeric, or map options, but runner
options still obey `hegel.check/quick-check` boundaries. In particular, a
declared `:max-size` or `:reporter-fn` fails clearly rather than silently
changing semantics.

## Source-derived ecosystem qualification

The JVM persistent-sorted-set pilot pins an upstream revision, prepares its
Java implementation, and copies its actual invariant namespace while replacing
exactly the generator, property, and `defspec` requires. Selected deterministic
specs exercise structural invariants, subtree counts, structural sharing,
transient isolation, compaction, and navigation through the façade. The
upstream heavy-rebalancing spec is intentionally excluded because it calls
host `shuffle` inside the property and therefore cannot reproduce from Hegel's
generated inputs alone.

A local remove-as-add mutant must fail, minimize to empty setup/operation
vectors and the integer boundary, and reproduce its original and smallest
arguments from the same seed. This qualifies the runner projection separately
from the upstream implementation laws.

The pinned Writ pilot uses Writ's own process-scoped property-backend seam, so
its real structural-rule and normalizer source is unchanged. Correct rewrite
rules, `ground-check`, and `model-check` must pass under both JVM test.check and
Jolt/Hegel; a deliberately unsound count rule must shrink to the same semantic
minimum (`1` versus `0`) under both. The comparison deliberately ignores random
streams and shrink paths, which the engines do not promise to share. A fresh
Hegel process repeats the fixed-seed report.

The pinned EQL pilot adapts its real recursive query generator to the façade,
then checks EQL's query-spec validity and query/AST normalization laws on
Jolt. Its broader printable values use a pack-local, explicitly bounded EDN
profile; they are not presented as implementations of test.check's
size-sensitive `simple-type-printable` or `any-printable` APIs.

This is based on the upstream
[JVM property](https://github.com/clojure/clojure/blob/master/test/clojure/test_clojure/transducers.clj)
and its
[ClojureCLR port](https://github.com/clojure/clojure-clr/blob/master/Clojure/Clojure.Tests/clojure/test_clojure/transducers.clj).
The CLR property remains disabled upstream with a note about a rare indexing
exception, making the portable program corpus useful for both compatibility
qualification and focused bug finding.

## Sharing a generator library

Keep the generator definitions in a namespace whose only engine-specific
dependency is its `gen` require. A test.check build can require
`clojure.test.check.generators`; a Hegel build can require
`hegel.check.generators`. Third-party values that were already constructed as
test.check `Generator` records cannot be converted by changing a downstream
require.

Malli remains a separate integration. `hegel.malli` derives native generators
directly from supported schemas; this façade is for hand-authored
test.check-style composition. Both routes produce the same kind of Hegel
generator and can be combined.
