# Development

The repository runs the same semantic suites on Jolt, Babashka, and JVM
Clojure. Use the host you are changing for a focused check, then rely on the CI
matrix for the supported cross-platform contract.

## Set up the checkout

Install the checksum-pinned libhegel library with the selected host:

```bash
jolt -M:setup-native
bb setup-native
clojure -M:jvm:setup-native
```

Use `HEGEL_CACHE_DIR` when the checkout is read-only or when several worktrees
should share a verified native cache. Use a separate, writable `JOLT_CACHE_DIR`
when testing changes that affect Jolt compilation or dependency identity.

## Run tests

The default command runs the reviewed aggregate in its stable order:

```bash
bb test
clojure -M:jvm:test
jolt -M:test
```

List the named suites, then select one for a focused edit:

```bash
bb test --list-suites
bb test --suite generators

clojure -M:jvm:test --suite generators
jolt -M:test --suite generators
```

Unknown suite names and malformed runner arguments fail instead of falling
back to the full aggregate. The host-specific harnesses and independent corpus
contracts have separate commands:

```bash
bb harness-test
bb corpus-test
```

## Generated and native boundaries

Changes to `resources/hegel/abi.edn` must be checked against the pinned C
header and regenerated experimental bindings:

```bash
bb abi-test
bb header-audit
bb jank-codegen-check
bb clr-codegen-check
```

Follow the complete binding workflow and ownership checklist in [ABI.md](ABI.md).
The Jolt standalone resource and native package relocation checks live in
`script/check-standalone-resources.sh` and `script/check-native-package.sh`.

## Optional checks

The bounded Typed Clojure experiment is intentionally outside normal consumer
dependencies and the default test path:

```bash
clojure -M:typed-check
```

Read [Typed Clojure](TYPED_CLOJURE.md) before interpreting that result; only
the documented subset is checked. Experimental host setup and limitations are
in [JANK.md](JANK.md) and [CLR.md](CLR.md).

Before a release, follow [RELEASING.md](RELEASING.md). It contains the complete
public CI, tag, source-version, and native-pin gates.
