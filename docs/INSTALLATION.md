# Installation and native packaging

jolt-hegel current source uses libhegel 0.53.7. The installer selects the upstream asset for
the current platform, verifies its pinned SHA-256 digest, and caches it. The
supported CI matrix covers Linux x86_64, Windows x86_64, and macOS arm64.
Upstream also publishes Linux arm64 and Windows arm64 libraries, but those are
outside the supported matrix.

## Add the dependency

Use a full Git commit rather than a moving branch. This example pins the
published v0.10.0 release, which installs its own libhegel 0.53.6 dependency;
current development source installs 0.53.7:

```clojure
{:aliases
 {:hegel
  {:extra-paths ["test"]
   :jvm-opts ["--enable-native-access=ALL-UNNAMED"]
   :extra-deps
   {io.github.chucklehead-dev/jolt-hegel
    {:git/url "https://github.com/chucklehead-dev/jolt-hegel.git"
     :git/sha "4b1407d4de9139429d0294987ff343013109d3dd"}

    ;; JVM Clojure only.
    org.babashka/ffi {:mvn/version "0.1.3"}

    ;; Optional; only when requiring hegel.malli.
    metosin/malli {:mvn/version "0.20.4"}}}}}
```

Keep the `:hegel` alias free of `:main-opts`. An alias that already names a
main namespace can send installer arguments to the wrong program. Use the same
alias for the installer and your own runner:

```bash
clojure -M:hegel -m hegel.install
clojure -M:hegel -m project.property-runner
```

Dependency aliases do not propagate into consuming projects. JVM consumers
therefore add `org.babashka/ffi` and the native-access option themselves.

## Host setup

### Jolt

Jolt 0.8.1 or later is supported; 0.8.35 is the primary CI target. Jolt 0.8.35
also fixes a garbage-collector card-marking defect that could surface as an
intermittent invalid memory reference in long, allocation-heavy property suites.

```bash
jolt -A:hegel -m hegel.install
jolt -A:hegel -m project.property-runner
```

If Jolt cannot write its default AOT cache, set `JOLT_CACHE_DIR` to a writable
directory. In CI, key that cache by the jolt-hegel dependency SHA.

### Babashka

Put jolt-hegel in the top-level `:deps` of `bb.edn`, or otherwise place it on
Babashka's classpath:

```clojure
{:deps
 {io.github.chucklehead-dev/jolt-hegel
  {:git/url "https://github.com/chucklehead-dev/jolt-hegel.git"
   :git/sha "4b1407d4de9139429d0294987ff343013109d3dd"}}}
```

Then install the native library:

```bash
bb -m hegel.install
```

Babashka 1.13.220 is the minimum supported release. Its build must include
libffi and dynamic library loading. On Linux, use the ordinary release asset,
not the `-static` asset. Confirm that `bb describe` reports a non-nil
`:libffi/version`.

Babashka embeds its FFI namespace, so do not add the JVM `org.babashka/ffi`
dependency to `bb.edn`.

### JVM Clojure

JVM Clojure requires JDK 25 or later, `org.babashka/ffi` 0.1.3, and native
access:

```bash
clojure -M:hegel -m hegel.install
```

The dedicated alias in the dependency example supplies both the FFI dependency
and `--enable-native-access=ALL-UNNAMED`.

## Caches, mirrors, and proxies

| Variable | Purpose |
| --- | --- |
| `HEGEL_CACHE_DIR` | Writable native library cache |
| `HEGEL_LIBHEGEL_LIBRARY` | Explicit path to a compatible libhegel library |
| `HEGEL_NATIVE_ARCH` | Target override: `amd64` or `arm64` |
| `HEGEL_LIBHEGEL_RELEASE_BASE` | Mirror for the pinned upstream release |
| `JOLT_CACHE_DIR` | Writable Jolt AOT cache |

Checksum verification is always performed. An explicit library path controls
where libhegel loads from, but its ABI version is still checked at run startup.

On JVM Clojure and Babashka, HTTP(S) downloads use `curl` when proxy environment
variables are configured, including `HTTPS_PROXY` and `NO_PROXY`. A verified
local library or release mirror is useful for isolated CI environments.

Concurrent installers publish through unique staging files and an atomic rename
on the same filesystem. A matching concurrent winner is accepted. A conflicting
existing destination is preserved and reported instead of being deleted.

## Standalone Jolt applications

Standalone builds must embed jolt-hegel's `resources` directory explicitly:

```clojure
{:jolt/build {:embed ["path/to/staged/jolt-hegel/resources"]}}
```

Embed the classpath root so the ABI descriptor remains available as
`hegel/abi.edn`. Stage resources from the pinned dependency or release rather
than hard-coding a local Git cache path.

Embedding the descriptor does not package libhegel. Deploy the native library
separately through the installer, an explicit verified path, or Jolt's static
native dependency packaging on supported Linux and macOS builds. Test a
relocated executable with its build inputs unavailable; running beside the
source checkout can hide a missing embedded resource or library.

The packaging and relocation gates are described in the
[upstream adoption report](UPSTREAM_ADOPTION.md). ABI inspection and backend
routing are documented in [the ABI guide](ABI.md).

## Compatibility boundary

Saved replay blobs and databases are tied to the native engine version. Do not
reuse artifacts from an older libhegel release after upgrading. See the
[0.51 migration guide](LIBHEGEL-051-MIGRATION.md) and
[replay bundle contract](REPLAY_BUNDLES.md) for the exact boundary.

For a development commit, use the installer from the same commit as the
library. The current source and release pins are recorded in
[`hegel.version`](../src/hegel/version.cljc), the
[upstream adoption report](UPSTREAM_ADOPTION.md), and the
[release guide](RELEASING.md).
