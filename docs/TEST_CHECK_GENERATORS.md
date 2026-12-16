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
| `boolean`, strings, `small-integer`, `nat`, `large-integer` | Familiar value generators | No test.check size ramp; see below |

The façade currently excludes engine-specific operations such as `make-gen`,
`call-gen`, `no-shrink`, `sized`, `resize`, and `scale`. It also rejects custom
`:max-tries` and `:ex-fn` options instead of pretending Hegel has test.check's
retry behavior.

`small-integer` and `nat` use fixed `[-100,100]` and `[0,100]` domains.
Unconstrained collection and string lengths use Hegel's own exploration model.
Code whose correctness depends on test.check's current size parameter is not
source-portable yet; use explicit bounds in shared generator libraries.

Shrunk values, random sequences, and branch preferences are not promised to
match test.check. The useful promise is that generated values satisfy the same
stated domain while Hegel retains native shrinking, replay, targeting, and
composition.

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
