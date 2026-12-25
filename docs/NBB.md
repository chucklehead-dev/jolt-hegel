# Experimental nbb host

jolt-hegel runs on [nbb](https://github.com/babashka/nbb), the ClojureScript
scripting runtime for Node. The shared Clojure implementation drives libhegel
through [koffi](https://koffi.dev/), the FFI library that Hegel's own
[TypeScript frontend](https://github.com/hegeldev/hegel/tree/main/frontends/typescript)
uses. This is another host for the same libhegel 0.53.10 C ABI, not another
property-testing implementation.

CI runs `test/nbb` on Linux x86_64, macOS arm64 and Windows x86_64 for every
relevant pull request and `main` push.

## Set up a project

nbb resolves npm packages relative to the script it runs, and jolt-hegel
looks up libhegel from the `package.json` in the launch directory. Put both
next to your test script:

```json
{
  "type": "module",
  "devDependencies": {
    "koffi": "3.5.1",
    "nbb": "1.6.215"
  },
  "optionalDependencies": {
    "@hegeldev/hegel-darwin-arm64": "0.6.11",
    "@hegeldev/hegel-linux-arm64": "0.6.11",
    "@hegeldev/hegel-linux-x64": "0.6.11",
    "@hegeldev/hegel-win32-arm64": "0.6.11",
    "@hegeldev/hegel-win32-x64": "0.6.11"
  }
}
```

The `@hegeldev/hegel-<platform>-<arch>` packages are the native libraries that
Hegel publishes for its TypeScript frontend. Version 0.6.11 carries libhegel
0.53.10, the version this source pins. npm installs only the package for the
current platform. `HEGEL_LIBHEGEL_LIBRARY` still overrides the lookup, and
`hegel.install` is not used on this host.

Put jolt-hegel's `src` directory on nbb's classpath. `resources/hegel/abi.edn`
is found beside it:

```bash
npx nbb --classpath path/to/jolt-hegel/src my_test.cljs
```

Write properties with the same `hegel.core` and `hegel.generator` API as on
the other hosts. `cljs.test` (or `clojure.test`) works as usual, and so does
the test.check-compatible facade (`hegel.check`, `hegel.check.generators`,
`hegel.check.properties` and `hegel.check.clojure-test/defspec`).

## Compiled ClojureScript (shadow-cljs)

The same sources also compile with [shadow-cljs](https://github.com/thheller/shadow-cljs)
for Node. Add `src` and `resources` to the build's source paths, and koffi and
the `@hegeldev/hegel-<platform>-<arch>` packages above to the project's
`package.json`:

```clojure
;; shadow-cljs.edn
{:source-paths ["src" "test" "path/to/jolt-hegel/src" "path/to/jolt-hegel/resources"]
 :builds {:test {:target :node-script :main my.test-runner/main
                 :output-to "out/test.js"}}}
```

- **Macros expand on the JVM.** shadow-cljs loads jolt-hegel's macro
  namespaces in Clojure, which loads `hegel.ffi` there too. That JVM needs
  neither libhegel nor babashka.ffi: without babashka.ffi on the classpath,
  jolt-hegel binds a stand-in backend that throws if anything calls libhegel.
- **`resources/hegel/abi.edn` is embedded** in the compiled output, so it is
  not needed at run time. libhegel is still found from the launch
  directory's `package.json`.
- **Advanced optimizations** (`shadow-cljs release`) are supported.
- **Node only**, as on nbb.

CI runs `test/shadow`, which compiles the nbb smoke tests, on Linux (with and
without advanced optimizations), macOS arm64 and Windows x86_64.

## Asynchronous properties

`hegel.core/run-test-async!` takes the same options as `run-test!`, and its case
function may return a promise. Each case is awaited before libhegel pulls the
next, so a rejection fails the case and shrinks as a throw does, and `draw!`,
`assume!` and the other test-case operations work before and after an await.
It returns a promise of the same result map.

```clojure
(-> (h/run-test-async! {:test-cases 100}
                       (fn [_]
                         (let [id (h/draw! (g/integer 1 99))]
                           (.then (fetch-user id)
                                  (fn [user] (assert (= id (:id user))))))))
    (.then (fn [result] (println (:status result)))))
```

Each case runs in its own async context (Node's `AsyncLocalStorage`, which
nbb, Bun and Deno also have), so draws after an await find their test case,
and code the case did not start cannot: an unrelated timer that calls `draw!`
while a case awaits gets `:hegel.core/no-test-case`, and so does work the case
leaves running after it settles. Runs may overlap, and a case may start and
await a run of its own.

A JavaScript host without `AsyncLocalStorage` (a browser) falls back to one
shared slot. There, only one asynchronous run may be in flight: starting
another, nested or not, rejects at once with `:hegel.core/concurrent-async-run`
instead of waiting, and any code that runs while a case awaits can reach its
test case. Browsers are not supported yet in any case (see below).

An `:engine-observability` `:record-fn` is refused, and stateful runs see the
default `:stateful-step-count` after an await.

## Limits

- **Numbers.** JavaScript numbers are exact only up to 2^53. 64-bit and
  big-integer draws beyond that arrive as the nearest double. Bounds are still
  exact at the edges: `INT64_MAX` and `UINT64_MAX`, which round up to the next
  power of two as doubles, cross the ABI as themselves, so default and
  one-sided integer ranges keep their full span. On JavaScript hosts, run
  seeds must be non-negative safe integers (`0` to `2^53 - 1`): generated
  seeds stay in that range, and larger seeds—whether passed as `:seed`,
  inherited from `HEGEL_SEED`, `hegel.toml`, or a profile, or carried in a
  replay bundle—are rejected with `:hegel.core/invalid-option` instead of
  being silently rounded.
- **nbb and shadow-cljs only.** Other ClojureScript compilers and dialects
  (cherry, squint) are not tested.
- **Asynchronous properties** need `run-test-async!`; `run-test!` and the
  test.check-compatible facade do not await a returned promise. Replay bundles
  are replayed synchronously.
- **Not yet covered by CI:** stateful machines, engine observability callbacks
  and the `hegel.malli` and Writ integrations. They use the same native boundary
  but have not been run on nbb or compiled.
- **Browsers** are not supported. libhegel's WebAssembly build has a different
  calling convention and no callbacks.
