# vibe.check

[vibe.check](https://github.com/chucklehead-dev/vibe.check) is the
engine-independent property-testing API extracted from this repository. Its
contract and conformance suite moved there; see `docs/CONTRACT.md` in that
repository.

The dependency runs one way. vibe.check's Hegel engine
(`vibe.check.engine.hegel`, in its `modules/engine-hegel`) depends on
jolt-hegel and on vibe.check. jolt-hegel does not depend on vibe.check and
remains usable on its own; nothing under `hegel.*` knows about it.

## What stays here

`hegel.characterization-test` pins the `hegel.core` behaviour the Hegel engine
relies on: ordinary draws, the fact that `run-test!` ignores the property's
return value, partial and total assumptions (total rejection throws a
`FilterTooMuch` run error), thrown failures and their origins, nondeterminism
as a flaky `:error`, dependent mid-test draws, `final?`, `target!` (a
non-finite score is a native error that escapes the run), opt-in events and
observations, boundary shrinking, the Hegel-only `[5 5]` bind/filter minimum,
and replay bundles with provenance refusal.

Run it with `bb test --suite conformance` (or `jolt -M:test --suite
conformance`, `clojure -M:jvm:test --suite conformance`). A change that alters
any of this behaviour should be checked against vibe.check's Hegel engine
module before vibe.check moves its jolt-hegel pin.
