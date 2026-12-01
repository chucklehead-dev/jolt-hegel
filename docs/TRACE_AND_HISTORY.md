# Trace and history contracts

jolt-hegel can check event sequences produced by explicit journals, application
logs, protocol harnesses, or compiler instrumentation. These APIs are portable
library code on Jolt, Babashka, and JVM Clojure. They do not require a modified
compiler.

The optional Jolt compiler-aspect producer does require an aspect-enabled fork.
Its manifest and advice boundary are documented separately in
[join points](JOINPOINTS.md). The canonical operation-event envelope is defined
in [the event contract](EVENT_CONTRACT.md).

## Semantic trace rules

`hegel.trace/check!` checks a complete, bounded event trace after a generated
action or state-machine checkpoint. A failed trace rule becomes a normal Hegel
failure, so the generated input or command sequence that produced it can shrink.

```clojure
(require '[hegel.trace :as trace])

(trace/check!
 (journal/snapshot observations)
 [(trace/ordered-sequence
   :partition-cursors-increase
   {:value :cursor :scope :partition :order :strictly-increasing})
  (trace/closed-lifecycles :requests-close)
  (trace/causal-parentage :parents-start-first)
  (trace/every-eventually
   :model-call-terminates
   #(and (= :agent/model (:role %)) (= :enter (:phase %)))
   #(contains? #{:return :throw} (:phase %)))])
```

Run checks outside instrumentation advice. Jolt aspects fail open when advice
throws, so an assertion inside advice may be swallowed while the application
continues correctly. Snapshot only bounded, complete journals. A ring journal
whose beginning has already been overwritten cannot establish continuity.

Sequence ordering is explicit:

| Order | Meaning |
| --- | --- |
| `:nondecreasing` | Duplicates and gaps are allowed. |
| `:strictly-increasing` | Gaps are allowed; duplicates are not. |
| `:contiguous` | Each value is exactly one greater than the previous value. |

Use `:scope` to check independent cursors, handles, requests, or partitions
without requiring a global order across their interleaving.

### Lifecycle and causal checks

For canonical async histories, combine:

- `contiguous-sequence` for unbroken event numbering;
- `closed-lifecycles` for one terminal event per invocation;
- `causal-parentage` for parent invocation before child invocation;
- `causal-links` for additional fan-in dependencies; and
- `context-coherence` for invocation metadata.

`causal-parentage` permits a parent to finish before its child. Use
`synchronous-parentage` only when the child's entire lifecycle must be nested in
the parent's dynamic extent. For a filtered view that legitimately contains
sequence gaps, use `ordered-sequence` with `:strictly-increasing`.

Canonical operation IDs are portable scalars: integers, strings, keywords, or
symbols. `causal-links` expects a sorted, unique vector of IDs, each naming one
earlier invocation. Terminal events do not repeat invocation carrier metadata.

### Small event models

`event-model` folds each event through a pure transition function, checks an
invariant after every transition, and may check a final predicate. Its optional
`:scope` runs the same model independently for resources such as file
descriptors, buffer loans, requests, DB handles, or queue partitions.

Use this when correctness depends on more than ordering, for example:

- a handle cannot be released before acquisition;
- a request cannot complete twice;
- borrowed capacity never becomes negative; or
- a transaction cannot commit after rollback.

The [API reference](../skills/jolt-hegel/references/api.md#semantic-trace-rules)
lists the constructors and option shapes.

## Bounded linearizability

`hegel.history` checks a completed concurrent operation history against a pure
sequential model. It preserves real-time precedence while exploring alternate
orders for operations that overlap.

```clojure
(require '[hegel.history :as history])

(defn register-step [state operation]
  (case (:operation operation)
    :write (when (= :ok (:value operation))
             {:state (:input operation)})
    :read  (when (= state (:value operation))
             {:state state})
    nil))

(history/check!
 0
 register-step
 [{:seq 0 :operation-id :write :phase :invoke
   :operation :write :input 1}
  {:seq 1 :operation-id :read :phase :invoke :operation :read}
  {:seq 2 :operation-id :write :phase :return :value :ok}
  {:seq 3 :operation-id :read :phase :return :value 0}])
;; => {:order [:read :write], :final-state 1, ...}
```

The sequential step returns `nil` for an illegal observation and
`{:state next-state}` for a legal one. Each operation must have exactly one
`:invoke` and one `:return` or `:throw`. Sequence numbers must be unique,
contiguous integers in vector order.

Choose the result API that matches the caller:

| Function | Result |
| --- | --- |
| `analyze` | `:linearizable`, `:not-linearizable`, or `:inconclusive` with evidence |
| `linearization` | A witness, or nil for a decisive negative result |
| `linearizable?` | Boolean for a decisive result |
| `check!` | Witness, or a stable Hegel failure with bounded history evidence |

The default maximum is ten total operations because exhaustive search is
exponential. `:max-search-steps` defaults to 100000 and counts every candidate
operation considered, including candidates blocked by real-time precedence.
When the budget is exhausted, `analyze` returns `:inconclusive`; the legacy
convenience functions throw an exception marked `:hegel/inconclusive? true`.
Exhaustion is never converted into a false property verdict that could shrink.

Use `:partition-by` when keys are independent and each partition should have
its own model instance. This intentionally excludes precedence between
different partitions. `:sequence-start` can require a particular first
sequence number.

The checker deliberately does not memoize arbitrary model states: safe
memoization would require an equality and purity contract that the API does not
impose. Snapshot histories only after all generated operations terminate;
incomplete histories are rejected.

`hegel.history/rule` adapts a bounded linearizability check for inclusion beside
other `hegel.trace/check!` rules.

## What these checks establish

A valid canonical event envelope establishes that the data is well-formed. A
trace rule establishes its declared ordering, lifecycle, causal, or model
property. A linearizability witness establishes that one legal sequential order
exists within the configured bounds. None of these alone proves the
application's domain model is correct, and an inconclusive bounded search is
not a negative result.
