# Did the state machine exercise the behavior you care about?

| If your dependency is pinned to… | Available behavior |
| --- | --- |
| v0.7.0 | Rule and aggregate final-check coverage, confirmed failure journals, passing histories, ordered string rule/outcome patterns, schema-v1 materialization. |
| v0.8.0 | Canonical coverage IDs, distinct-case minima, named final-check minima and failure origins, versioned histories, same-entity matching, engine-free validation, a configurable corpus round budget, and separation of final-check commands from the primary journal. |
| v0.9.1 | Named-only final-check coverage retains an aggregate verdict. |
| v0.9.2 | Lazy journal entry functions avoid constructing expensive evidence when capture is inactive. |

## Rule coverage

Pass this option to `h/run-test!`. Each application counts, including
repeated applications in the same valid case.

```clojure
{:stateful-coverage
 {:rules {:insert {:min-applied 10} :revise {:min-applied 5}
          :cycle {:min-applied 1} :not-found {:min-applied 1}}}}
```

Each rule may require any combination of `:min-applied`, `:min-selected`,
`:min-guard-rejected`, and `:min-eligible`. The last requires `:census? true`.
For example, `{:min-eligible 10 :min-selected 1}` requires ten eligible
steps and one selection. A selection can occur when the guard is false. The counts under `:checks` use
valid cases, even when other outcomes appear under `:rules`.

For each missed rule minimum the default reporter shows the valid-case
selection, guard rejection, assumption rejection, and application counts.
With a census it also shows how many sampled steps saw an eligible guard.
A rule eligible at seven steps and selected at zero calls for investigating
selection. A rule eligible at zero of seven calls for inspecting the guard
and the model states generated. Zero sampled steps means there was no
valid-case census evidence for that rule.

An empty configuration reports counts without imposing minima. Under
`:stateful-coverage :rules` each declared rule has counts for `:selected`,
`:guard-passed`, `:guard-rejected`, `:assumption-rejected`, `:applied` and
`:failed`. An invariant failure after a rule returns still counts as an
application and increments its separate `:invariant-failed` counter. A rule exception counts as failed. The summary includes attempts
through the first failing exploration case. It stops there so shrinking and
confirmation cannot inflate totals. Only completed valid cases contribute to
`:checks`. A missed minimum changes an otherwise passing run to
`:coverage-failed`. For multiple machines within one property use distinct
rule names unless you intend to aggregate them. To require a particular
outcome within a rule, emit an `h/event!` for it and set a categorical
coverage requirement on that label.

### Outcome coverage within a rule

Rule coverage tells you that `:insert` ran. To require that a particular
result occurred, label that result inside the rule after the SUT operation:

```clojure
(let [outcome (insert! sut input)]
  (h/event! (str "insert/" (name outcome)))
  (journal/entry! {:input input :outcome outcome})
  ;; Continue with the model update and assertions.
  ...)
```

Combine the rule and outcome requirements in the same `h/run-test!` options:

```clojure
{:stateful-coverage {:rules {:insert {:min-applied-cases 10}}}
 :coverage {:scope :exploration
            :requirements {"insert/created" {:min-count 5}
                           "insert/duplicate" {:min-count 2}}}}
```

Each event counts at most once per completed valid case, even if the rule
produces that outcome several times. Emit events after the operation whose
outcome matters; keep labels fixed and low-cardinality. The event requirement
and the rule requirement have separate verdicts in the run result. See
[Observations and coverage](OBSERVATIONS.md) for phase and failure semantics.

By default eligibility of unselected rules is unknown. If **all** guards
are pure functions of model state, set `:census? true` inside
`:stateful-coverage`. At each native selection the census checks every model
guard once and reuses the selected answer. A positive `:eligible` count with
zero selections identifies a possible weighting or swarm-selection issue.
Zero means that no sampled selection saw an eligible model state. Keep SUT
reads, draws, assumptions and side effects out of census guards.

### Terminal comparisons and weighting

`{:stateful-coverage {:min-final-checks 10}}` requires ten distinct valid
exploration cases that completed a journal final check. Running two machines
in one case counts once. Under `:final-checks`, `:capture` and `:other` report
invocations, ordinary completions and property failures when observed. Capture
is the engine's diagnostic flag and can occur repeatedly. These counts do
not identify a shrink phase. A failing final comparison retains the native
failure verdict even if the coverage minimum was missed.

With a census, a rule may request
`{:min-eligible 20 :min-selection-ratio 0.1}`. The denominator counts valid
steps where its guard was true. The numerator counts selections that passed
the guard, including steps subsequently rejected by an assumption. The
minimum sample count and ratio are both obligations. With zero eligible
steps the ratio is unmeasured. Adaptive or swarm selection makes this an
opt-in check rather than a default fairness guarantee.

### Distinct cases and named checks

```clojure
{:stateful-coverage
 {:rules {:store/insert {:min-applied-cases 10 :min-selected-cases 12}}
  :final-checks {:ingest 8 :sharing 4}}}
```

Case minima count distinct valid exploration cases. A case can run several
machines and still contributes at most once per canonical rule or check ID.
Declare a check with `{:final-check-id :sharing :final-check check-sharing!}`
in the journal options. The verdict for each required ID is under
`[:stateful-coverage :final-checks :by-id]`. The existing `:min-final-checks`
continues to count cases with any completed check. Keywords, symbols and
strings denoting the same name match. Duplicate canonical requirements are
rejected before the run.

### Migrating an aggregate coverage assertion

With named minima alone, read `[:stateful-coverage :final-checks :passed?]` to
ask whether every required ID met its minimum. Read `:by-id` to see which ID
fell short. In v0.8.0 and v0.9.0 the summary field was absent for named-only
requirements. On those versions use `(every? :passed? (vals (:by-id final-checks)))`
when your configuration declares named minima.

When both forms are configured, the summary field keeps its existing meaning:
it reports the explicit `:min-final-checks` verdict. A named check can still
fail. Use `[:stateful-coverage :passed?]` for the verdict across all configured
rule and final-check requirements. With no final-check requirements, the
final-check summary has counts only.

## Save one confirmed command sequence

Require `[hegel.stateful.journal :as journal]` and use
`(journal/run! opts machine-config)` in the property. The machine has the same
rules and invariants as `hegel.stateful/run!`. Inside a rule, call
`(journal/entry! {:input {:id id} :outcome :inserted})` after the operation
and before an assertion that might throw. Optional `:model-before` and
`:model-after` fields are caller-supplied portable summaries. The journal
adds the normalized rule name. Use `(hs/rule-id :store/insert)` to obtain
`"store/insert"` when joining a coverage key to a journal entry. Rejected attempts roll back their entries.

```clojure
{:max-entries 64 :max-bytes 16384
 :redact (fn [entry] (update entry :input select-keys [:id]))}
```

For expensive summaries, pass a zero-argument function. It runs only while
capturing a failure or successful history.

```clojure
(journal/entry! #(hash-map :input {:id id}
                           :model-after (model-digest model)))
```

A map remains suitable when constructing the entry is cheap.

Keep the command, model update, and assertions outside this guard so every
candidate exercises the same property.

For a durability scan after the last step, supply `:final-check` to
`journal/run!`. It receives the final model on each successfully completed
machine run, including replay. Throw to signal failure.
On v0.7.0 and main through #137, the default failure origin is
`"hegel.stateful/final-check"`. In v0.8.0, a check named `:store/ingest`
defaults to `"hegel.stateful/final-check/store/ingest"`, and unnamed checks
keep the original default. You can set `:hegel/origin` in exception data
to identify an assertion yourself. In v0.8.0, commands run by the final
comparison are excluded from the primary machine's journal.

A normal return preserves the machine's final state. A confirmed check failure
carries the machine's redacted journal.

`journal/run!` records entries during native diagnostic capture. A redactor runs before
validation and retention. Its exception aborts the run without echoing its
input. The default redactor is identity. The limits above are the defaults.
The byte limit measures the restricted EDN encoding of the events vector
in UTF-8, including delimiters. Truncation retains a bounded prefix and
marks `:truncated? true` in the failure exception's
`:hegel.stateful.journal/journal` data. `journal/fixture` accepts one
confirmed failure and returns a complete event vector. It rejects a truncated
journal or a caveated failure. `(journal/to-bundle provenance result origin)`
exports only the selected failure and its events using the ordinary replay
bundle schema. Redaction covers these journal entries. Handle native blobs,
exception messages and other diagnostics according to their own contracts.

The [JDK 25 SQLite consumer](../test/sqlite-consumer/probe.clj) opens a
fresh SQLite file per candidate. The writer sees the updated row, but a
second connection loses the revision if the writer closed without committing.
The probe checks both transaction paths and deletes the file after each run.

## Export a passing history

Use `journal/history!` in a generator passed to `hegel.materialize/materialize!`.
Each applied rule emits exactly one explicitly projected entry. A lazy
`journal/entry!` function also works for successful histories.
Rejected attempts discard their entries. A missing entry,
multiple entries for one command, or a truncated history prevents export.

```clojure
(materialize/materialize!
 {:seed "7" :count 1 :provenance provenance}
 (fn [_]
   (let [history (journal/history! {:redact redact-command
                                    :final-check check-store!} machine)]
     (h/assume! (journal/covers? history [{:rule "insert"}
                                          {:rule "revise" :outcome :updated}
                                          {:outcome :stale}]))
     history)))
```

Construct the store and machine inside each candidate. The result uses the
existing [corpus format](MATERIALIZED_CORPORA.md) with seed and provenance.
Each history contains redacted events, declared rule IDs and weights,
invariant IDs, the round budget, and journal bounds. Keep model, guard and
redactor revisions in provenance. A selected history becomes exportable only
after the entire candidate completes and the native run passes. The consumer
decides which projected fields it needs to execute a command. A rare or
impossible scenario may trip an engine health check during generation.

`covers?` matches an ordered subsequence of redacted entries within one
history. Patterns match the supplied rule or outcome fields exactly. To count
matching valid cases in an ordinary run, emit an `h/event!` on a match and
use a categorical coverage minimum.

## Validate a history and correlate its commands

Require `[hegel.stateful.history :as history]` in a consumer without libhegel.
After checking the corpus against the independent pin, call
`(history/validate-history! value)` on the individual value. It checks the
history version, declarations, event membership, portable data, and bounds.
For an unversioned v0.7.0 history use `history/upgrade-v0-history` after
verifying the original corpus. It returns a validated v1 value in memory.

```clojure
(history/match-scenario
  value
  [{:rule :insert} {:rule :revise :outcome :updated} {:outcome :stale}]
  (fn [event] ((juxt :project :observation) (:input event))))
```

On success, `:indexes` identifies the events in order for one key. On a miss,
it identifies the longest prefix and `:next-pattern` names the next expected
step. A nil key or a tuple with a nil component is skipped. For a boolean
verdict use `journal/covers-by?` with the same arguments. The SQLite consumer
interleaves two inserts, then revises and retries the first record and
verifies the second record stayed at revision zero.
