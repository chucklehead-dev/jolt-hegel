# Testing a SQLite store with jolt-hegel

These examples run against the enclosing checkout on JDK 25. Each generated
case opens its own database, including during shrinking and replay.

| Example | What it checks |
| --- | --- |
| [probe.clj](probe.clj) | The writer sees its update. After an omitted commit, a reopened connection finds the old revision. The failing comparison shrinks to an insert and a revise, then replays with the same redacted journal. |
| [history.clj](history.clj) | Two rows are inserted. An accepted revision and a stale retry target the first row. The terminal query checks revisions one and zero. A passing case becomes a portable fixture. |
| [consume_history.clj](consume_history.clj) | Plain Clojure applies the saved commands to a map and checks their outcomes. |
| [validate_history.clj](validate_history.clj) | The engine-free validator checks the generated history and upgrades the checked-in v0.7.0 fixture in memory. |

From the repository root in a POSIX shell with the Clojure CLI installed:

```bash
cd test/sqlite-consumer
export REFERENCE_HEGEL_SHA=$(git rev-parse HEAD)
work=$(mktemp -d)
clojure -J--enable-native-access=ALL-UNNAMED -M -m hegel.install setup
clojure -J--enable-native-access=ALL-UNNAMED -M -m probe
clojure -J--enable-native-access=ALL-UNNAMED -M -m history "$work/history.edn"
```

The producer reports how many completed candidate histories reached insert, then
revise, then stale retry for one row. These cumulative counts include histories
rejected by the scenario filter. Only rule names and counts are printed.

Run the consumers in a fresh project directory so they cannot inherit the
producer’s SQLite or FFI dependencies:

```bash
consumer=$PWD
source_dir=$(git rev-parse --show-toplevel)/src
cd "$work"
clojure -Srepro -Sdeps "{:paths [\"$consumer\"] :deps {org.clojure/clojure {:mvn/version \"1.12.7\"}}}" -M -m consume-history history.edn
clojure -Srepro -Sdeps "{:paths [\"$consumer\" \"$source_dir\"] :deps {org.clojure/clojure {:mvn/version \"1.12.7\"}}}" -M -m validate-history "$consumer/stale-retry.edn" history.edn
```

To prepare the generated history for review, run this from the same temporary
directory using the source checkout on the classpath:

```bash
clojure -Srepro -Sdeps "{:paths [\"$source_dir\"] :deps {org.clojure/clojure {:mvn/version \"1.12.7\"}}}" -M -m hegel.corpus.promote history.edn review-history.edn proposed-pin.edn
```

These commands use trusted local fixtures. The plain Clojure example checks
the embedded digest for corruption. For fixtures promoted into another
project, review and pin the expected digest and provenance independently,
then pass that pin to `corpus/consume!` before applying commands.
[Corpus consumption contract](../../docs/MATERIALIZED_CORPORA.md)
