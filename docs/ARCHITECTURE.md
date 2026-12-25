# Architecture

jolt-hegel is one Clojure-family property-testing library backed by libhegel.
Generators, shrinking and replay orchestration, stateful testing, result data,
reporting, and optional Malli integration are shared. Runtime-specific code is
confined to resource/process discovery and a narrow native boundary.

```text
                         resources/hegel/abi.edn
                                   |
                         hegel.abi validation
                                   |
       core / generators / stateful / reporting / Malli adapter
                                   |
                         hegel.ffi.backend
                     /       /       |       \       \
             jolt.ffi   babashka.ffi (BB/JVM)   jank C++  CLR P/Invoke
                     \       \       |       /       /
                                libhegel 0.53.10
```

## Source layers

| Namespace or resource | Responsibility |
| --- | --- |
| `resources/hegel/abi.edn` | Canonical libhegel types, functions, blocking metadata, and ownership |
| `hegel.abi` | Native-code-free descriptor loading, validation, and coverage reports |
| `hegel.core` | Run lifecycle, case outcomes, seeds, shrinking, and final replay |
| `hegel.generator` | Primitive, formatted, compositional, and collection generators |
| `hegel.stateful` | Rules, invariants, swarm-driven state machines, and pools |
| `hegel.stateful.journal` | Bounded command capture and terminal comparisons inside a property |
| `hegel.stateful.history` | Engine-free history validation, legacy conversion, and ordered scenario matching |
| `hegel.writ` | Writ trace projection, state plans, generated-law and whole-behaviour plans, finite data/input derivation, lifecycle-safe execution, and confirmed law-path coverage |
| `hegel.clojure-test` | `clojure.test` capture and final publication |
| `hegel.report` | Framework-independent counting and reporting |
| `hegel.malli` | Optional Malli AST adapter built from shared generators |
| `hegel.ffi` | Backend-neutral checked libhegel operations and explicit ownership |
| `hegel.ffi.backend` | Selected-backend contract |
| `hegel.ffi.jolt`, `.babashka`, `.clr` and generated jank artifacts | Signature construction, native memory, calls, and layouts; `.babashka` is shared by Babashka and JVM Clojure |
| `hegel.host` | Host identity and resource loading |
| `hegel.native` | Platform, cache, and library path selection |
| `hegel.install` | Version-pinned, checksum-verified native acquisition |

The common implementation never asks which runtime it is running on. Reader
conditionals select a host implementation once; ordinary property and stateful
code calls the same boundary.

## Native backend contract

The contract is intentionally smaller than any host FFI API. It can load one
library, construct functions from the ABI descriptor, allocate and free native
memory, read and write scalar values and byte ranges, convert UTF-8 strings,
and access fields in descriptor-derived layouts.

- Jolt translates descriptor types to `jolt.ffi` aggregate and function
  descriptors. Calls marked blocking in the ABI use Jolt's blocking call path.
- Babashka and JVM Clojure share one adapter over the upstream standalone
  `babashka.ffi` API. Native Babashka uses its compiled trampoline or libffi
  route; the JVM uses its FFM linker route. Symbols, arena-scoped memory,
  aggregate maps, bulk byte copies, and resolved field places therefore have
  one implementation while the backend report retains exact host routes.
- ClojureCLR loads an AnyCPU managed bridge whose P/Invoke declarations and
  typed invokers are generated from the descriptor. The bridge loads the exact
  selected library, validates all exports eagerly, and exposes the same memory
  contract to shared Clojure code.
- jank compiles generated C++ layouts, symbol lookup, memory operations, and
  typed downcalls derived from the same descriptor.

By-value `date`, `time`, and nested `datetime` arguments are ordinary descriptor
types. Each backend computes native alignment, padding, offsets, and argument
classification for its platform rather than sharing guessed constants.

See [ABI.md](ABI.md) for the schema, diagnostics, and binding workflow.

## Property-run lifecycle

1. `run-test!` verifies the loaded libhegel version against the descriptor pin.
2. It resolves a seed, creates a context and settings, and starts a native run.
3. The pull loop binds each native test-case handle while the shared Clojure
   property draws values and returns, rejects, overruns, or throws.
4. The runner completes the root case with its outcome. On failure it supplies
   the stable origin, a summary when requested, and diagnostic detail when
   requested. libhegel shrinks and confirms failing choices.
5. For each reported failure, jolt-hegel copies the reproduction blob, output
   and diagnostic while the native failure handle is alive. It pairs them with
   the Clojure exception for that origin. Explicit bundle replay runs the
   recorded choices through the same property.
6. Nested `finally` paths release every wrapper-owned context, run, result,
   collection, state-machine, pool, and temporary allocation.

Final replay is public behavior, not merely reporting. Reproduction requires a
failure with the same stable origin; a missing or different failure marks the
result flaky.

## Ownership and lifetime

Ownership remains explicit across all hosts:

- caller-owned allocations are paired with `free` in lexical `finally` paths;
- borrowed strings are copied while their owner remains alive;
- engine result bytes and strings are copied before their release function;
- collection and state-machine handles are released by the operation that
  created them; and
- pools register cleanup against their current test case and cannot escape it.

Upstream `babashka.ffi` arenas implement explicit lexical allocation lifetime
on both Babashka and the JVM; garbage collection is not the primary ownership
mechanism. A backend must preserve the same common ownership contract even if
its host FFI offers automatic cleanup.

## Stateful boundary

libhegel owns rule choice, sequence length, shrinking, and random nonempty swarm
selection. The shared layer maps rule indices to named Clojure transitions and
runs invariants initially and after successful steps. The public API currently
drives the libhegel round protocol at concurrency one.

Pool variables are native integer identities mapped to arbitrary host values.
Reusable draws retain a mapping, consumed draws remove it, and an empty draw is
an assumption rejection.

## Installation boundary

Jolt, Babashka, JVM Clojure, and ClojureCLR use the same pinned version and
checksum table. `HEGEL_CACHE_DIR` selects a writable cache, while
`HEGEL_LIBHEGEL_LIBRARY` selects an explicit library. Common selection and
verification orchestration calls the narrow `hegel.install.backend` seam;
filesystem, process, download, and digest mechanics live in host-specific
installer namespaces. Jolt retains its source/AOT identity check because cached
compiled namespaces can otherwise point at a different Git checkout. JVM
Clojure and Babashka use their normal download and digest facilities. jank
uses a native C++-interop backend for filesystem operations and SHA-256, and
uses shell-quoted `curl` arguments for downloads because current jank does not
provide a portable consumer HTTP/process API. The experimental jank CI lane
therefore installs libhegel through jank itself on Linux and macOS; `curl` must
be available on `PATH`.

The runtime verifies libhegel's reported version before executing a property,
including when the library path was supplied by the user.

## Optional dependencies

Requiring `hegel.malli` opts into a consumer-supplied Malli dependency. The
adapter compiles a schema and validator once, rejects unsupported AST constructs
synchronously, and composes shared Hegel generators so structural spans remain
available to shrinking. A supported single self-recursive registry is lowered
to the shared `g/recursive` constructor, so libhegel still owns depth, leaf
budget, retry, and subtree-hoisting semantics. The core library never loads
Malli.

## Experimental hosts

The jank spike selects generated C++ interop and the ClojureCLR spike selects a
generated AnyCPU P/Invoke bridge at the same boundary; ordinary property,
generator, and stateful namespaces remain shared. Both generated surfaces are
derived from `resources/hegel/abi.edn`, not maintained as additional signature
lists. See [JANK.md](JANK.md) and [CLR.md](CLR.md) for proven surfaces,
commands, and remaining release gates.

The support distinction is a release and evidence boundary, not a source-tree
fork. Jolt, Babashka, and JVM Clojure run the complete shared semantic and
consumer suites on the core three-OS matrix. jank and ClojureCLR run focused
backend and shared-semantics suites; they remain experimental until their
documented packaging and full-suite gates close.
