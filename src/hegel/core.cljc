(ns hegel.core
  "The property-test run loop and dynamic test-case API."
  #?(:cljs (:require-macros [hegel.core]))
  (:require [clojure.string :as str]
            [hegel.ffi :as hffi]
            [hegel.host :as host]
            [hegel.internal.observation-policy :as observation-policy]
            [hegel.internal.observations :as observations]
            [hegel.internal.render :as render]
            [hegel.internal.rule-coverage :as rule-coverage]
            [hegel.replay-bundle :as replay-bundle]
            [hegel.validation :as validation]
            [hegel.version :as version]
            #?(:cljs ["module" :as node-module])))

(def ^:dynamic *test-case*
  "The test case currently being executed by run-test!."
  nil)

#?(:cljs
   (defonce ^:private ^js async-local
     ;; A binding of *test-case* ends at an async case function's first await.
     ;; With AsyncLocalStorage (Node, and so nbb, Bun and Deno; koffi already
     ;; ties jolt-hegel's ClojureScript to them), run-test-async! runs each
     ;; case in its own async context, so draws after an await find their test
     ;; case and nothing outside the case does. The store is
     ;; {:test-case tc :live? (atom true)}; :live? turns false when the case
     ;; settles, before its native handle is freed, so work the case left
     ;; running cannot reach a freed test case.
     ;; Loaded through createRequire rather than an ns require, which not
     ;; every ClojureScript compiler resolves for async_hooks.
     (when-let [^js hooks (try ((.createRequire node-module
                                                (str (host/current-directory) "/"))
                                "async_hooks")
                               (catch :default _ nil))]
       (when-let [ctor (.-AsyncLocalStorage hooks)]
         (new ctor)))))

#?(:cljs
   (defonce ^:private async-test-case
     ;; Without AsyncLocalStorage: the test case of the one asynchronous run
     ;; allowed in flight. Any code that runs while it awaits can see it.
     (atom nil)))

#?(:cljs
   (defonce ^:private async-run-active?
     ;; Without AsyncLocalStorage: whether an asynchronous run is in flight.
     (atom false)))

#?(:cljs
   (defn- async-test-case-now []
     (if async-local
       (when-let [{:keys [test-case live?]} (.getStore async-local)]
         (when @live? test-case))
       @async-test-case)))

#?(:jank
   ;; jank does not implement records yet. Test cases are intentionally used
   ;; through associative lookup, so a plain map preserves the public behavior
   ;; without pushing a host distinction into generators or stateful testing.
   (defn ->TestCase [context handle final? verbosity]
     {:context context
      :handle handle
      :final? final?
      :verbosity verbosity})
   :default
   (defrecord TestCase [context handle final? verbosity]))

(defn register-native-cleanup!
  "Register a no-argument native cleanup for the active test case.

  This is an integration seam for engine-owned objects whose public API does
  not expose manual lifetime management. Cleanups run once in reverse creation
  order before the test-case handle is released."
  [test-case cleanup]
  (when-not (and test-case (fn? cleanup) (:native-cleanups test-case))
    (throw
     (ex-info "native cleanup requires a test case and function"
              {:type ::invalid-native-cleanup})))
  (swap! (:native-cleanups test-case) conj cleanup)
  nil)

(defn- run-native-cleanups! [test-case]
  (let [first-error (atom nil)]
    (doseq [cleanup (reverse @(:native-cleanups test-case))]
      (host/try-catch-all
       (cleanup)
       error
       (when-not @first-error
         (reset! first-error error))))
    (when-let [error @first-error]
      (throw error))))

(defn- test-case [ctx handle final? verbosity]
  (assoc (->TestCase ctx handle final? verbosity)
         :native-cleanups (atom [])
         :draw-attempts (atom [])
         :native-generators (atom {})))

(defn- should-log? [verbosity final?]
  (case verbosity
    :quiet false
    :normal final?
    :verbose true
    :debug true
    final?))

(defn- observed-test-case [ctx handle final? verbosity run-observations render-opts native-output?]
  (cond-> (test-case ctx handle final? verbosity)
    (and run-observations (:rule-summary @run-observations)) (assoc :final-check-counts (atom {})
                                                       :final-check-ids (:final-check-ids @run-observations))
    (and run-observations (:exploration @run-observations)) (assoc :observations (atom (observations/empty-case)))
    (and run-observations (not final?) (:rule-summary @run-observations)
         (not (get-in @run-observations [:rule-summary :stopped?])))
    (assoc :rule-counts (atom {}) :rule-census? (:census? @run-observations))
    (should-log? verbosity final?) (assoc :render (render/start! ctx handle render-opts native-output?))))

(defn- record-observations! [run-observations test-case outcome]
  (when-let [counts (:final-check-counts test-case)]
    (when (and (:rule-counts test-case) (= :valid (:status outcome)) (seq (:ids @counts)))
      (swap! run-observations update-in [:rule-summary :named-checks]
             #(reduce (fn [m id] (update m id (fnil inc 0))) % (:ids @counts))))
    (when (seq @counts)
      (swap! run-observations update-in [:rule-summary :final-checks]
             (fn [summary]
               (cond-> (update summary (if (:final? test-case) :capture :other)
                               #(merge-with + % (dissoc @counts :ids)))
                 (and (:rule-counts test-case) (= :valid (:status outcome))
                      (pos? (get @counts :completed 0)))
                 (update :valid-cases (fnil inc 0)))))))
  (when-let [counts (:rule-counts test-case)]
    (swap! run-observations update :rule-summary rule-coverage/record-case @counts (:status outcome)))
  (when (:observations test-case)
    (swap! run-observations update
           (if (:final? test-case) :final-replay :exploration)
           observations/record-case (:status outcome) @(:observations test-case))))

(def ^:private max-observed-failure-origins 16)
(def ^:private max-int64 9223372036854775807)
(def ^:private max-uint64 18446744073709551615N)
#?(:cljs
   (do
     (def ^:private max-int64-exact (js/BigInt "9223372036854775807"))
     (def ^:private max-uint64-exact (js/BigInt "18446744073709551615"))
     (def ^:private max-safe-seed-bigint (js/BigInt "9007199254740991"))))

(def ^:private backend-values
  {:auto 1
   :default 1
   :urandom 2})

(def ^:private verbosity-values
  {:quiet 1
   :normal 0
   :verbose 2
   :debug 3})

(def ^:private phase-values
  {:explicit 1
   :reuse 2
   :generate 4
   :target 8
   :shrink 16})

(def ^:private health-check-values
  {:filter-too-much 1
   :too-slow 2
   :test-cases-too-large 4
   :large-initial-test-case 8})

(defn- deterministic-seed [opts]
  ;; Clojure's collection/string hash is stable across processes. Mix two
  ;; independently hashed strings into a non-negative 63-bit seed so named
  ;; tests remain distinct when :derandomize? is requested.
  (let [key (str (or (:database-key opts) (:name opts) "jolt-hegel"))
        high (bit-and 0xffffffff (hash key))
        low (bit-and 0xffffffff (hash (str key "\u0000seed")))]
    ;; JavaScript bit operations are 32-bit and its numbers are exact only to
    ;; 2^53, so the JavaScript seed keeps 53 bits.
    #?(:cljs (+ (* (bit-and high 0x1fffff) 4294967296) (unsigned-bit-shift-right low 0))
       :default (bit-and max-int64
                         (bit-or (bit-shift-left high 32) low)))))

(defn- fresh-seed []
  ;; Jolt does not currently provide java.util.Random, but its core rand source,
  ;; monotonic clock, and wall clock together give us a fresh, replayable seed.
  #?(:cljs (js/Math.floor (* (js/Math.random) 9007199254740992))
     :default (bit-and max-int64
                       (bit-xor (host/nano-time)
                                (host/current-time-millis)
                                (rand-int 2147483647)))))

(defn- resolve-seed [opts]
  (if (some? (:seed opts))
    (:seed opts)
    (if (:derandomize? opts)
      (deterministic-seed opts)
      (fresh-seed))))

(defn- enum-value! [kind values value]
  (if (contains? values value)
    (get values value)
    (validation/usage-error!
     ::invalid-option
     (str "unknown " (name kind) " " (pr-str value))
     {:option kind :value value :allowed (vec (keys values))})))

(defn- enum-mask! [kind values selected]
  (reduce bit-or 0 (map #(enum-value! kind values %) selected)))

(defn current-test-case!
  "Return the active TestCase, or throw when called outside run-test!."
  []
  (or *test-case*
      #?(:cljs (async-test-case-now))
      (throw
       (ex-info "no Hegel test case is currently bound"
                {:type ::no-test-case}))))

(defn final?
  "True when native Hegel requests diagnostic capture.
  Capture can happen multiple times during shrinking and confirmation; it is
  not a guarantee that this is the eventual minimal failing example."
  []
  (boolean (:final? (current-test-case!))))

(defmacro when-final
  "Evaluate body when Hegel requests diagnostic capture. May run repeatedly."
  [& body]
  `(when (final?)
     ~@body))

(defmacro fprn
  "Print values to stderr during diagnostic capture passes."
  [& values]
  ;; Compiled ClojureScript expands this on the JVM (&env has :ns there) and
  ;; has no *err*: it prints to stderr through *print-err-fn*.
  (if (:ns &env)
    `(when-final
       (binding [cljs.core/*print-fn* cljs.core/*print-err-fn*]
         (prn ~@values)))
    `(when-final
       (binding [*out* *err*]
         (prn ~@values)))))

(defn note!
  "Record a diagnostic into the active render state (emitted once on final
  replay, or every case at verbose/debug levels)."
  [message & more]
  (render/record-note! (:render (current-test-case!)) message more)
  nil)

(defn draw!
  "Draw a value from a generator function `(fn [test-case] value)`."
  ([generator]
   (when-not (fn? generator)
     (validation/usage-error! ::invalid-generator
                              "draw! requires a generator function"
                              {:generator generator}))
   (generator (current-test-case!)))
  ([generator label]
   (when-not (fn? generator)
     (validation/usage-error! ::invalid-generator
                              "draw! requires a generator function"
                              {:generator generator}))
   (let [test-case (current-test-case!)
         value (generator test-case)]
     (render/record-draw! (:render test-case) label value)
     value)))

(defn assume!
  "Reject the current test case unless condition is truthy."
  ([condition]
   (assume! (current-test-case!) condition))
  ([test-case condition]
   (when-not test-case
     (throw (ex-info "assume! requires a test case"
                     {:type ::no-test-case})))
   (when-not condition
     (throw (ex-info "Hegel assumption rejected"
                     {:type ::assumption-rejected})))
   nil))

(defn target!
  "Report a finite score for Hegel's targeting phase."
  ([value]
   (target! value ""))
  ([value label]
   (let [test-case (current-test-case!)]
     (hffi/target! (:context test-case)
                   (:handle test-case)
                   (double value)
                   (if (string? label) label (pr-str label))))))

(defn event!
  "Record a categorical observation under a stable string label.

  Repeated occurrences count once per case. Native :show-statistics? output
  and opt-in :observations? / :coverage result data are separate facilities."
  [label]
  (let [test-case (current-test-case!)
        label (observation-policy/label! label)
        data (:observations test-case)
        next-data (when data (observations/event @data label))]
    ;; Validate capacity before native work, but publish the frontend event
    ;; only after the native call succeeds. Caught native errors are not hits.
    (hffi/event! (:context test-case) (:handle test-case) label)
    (when data (reset! data next-data)))
  nil)

(defn observe!
  "Record a finite numeric observation under a stable string label.

  Repeated observations are retained as count/min/max, not raw samples, in
  opt-in frontend data. This does not guide targeting; use target! for that."
  [value label]
  (let [test-case (current-test-case!)
        label (observation-policy/label! label)
        value (observation-policy/finite-value! value)
        data (:observations test-case)
        next-data (when data (observations/observe @data label value))]
    (hffi/event-value! (:context test-case) (:handle test-case) value label)
    (when data (reset! data next-data)))
  nil)

(defn- exception-type-name [error]
  #?(:jank (str (or (:type (ex-data error)) :jank/error))
     :cljs (if (instance? ExceptionInfo error)
             "ExceptionInfo"
             (str (or (some-> ^js error .-name) "js/Error")))
     :default (str (class error))))

(defn- exception-origin [error]
  ;; :hegel/origin is reserved for integrations such as hegel.clojure-test,
  ;; which can supply a stable assertion-site origin. The fallback mirrors the
  ;; C++ binding: exception class, never exception message or drawn data.
  (or (:hegel/origin (ex-data error))
      (exception-type-name error)))

(defn- usage-error? [error]
  (true? (:hegel/usage-error? (ex-data error))))

(def ^:private run-option-keys
  #{:test-location :profile :print-blob? :unbounded-choices? :mode :backend :test-cases :stateful-step-count :verbosity :seed
    :derandomize? :report-multiple-failures? :stop-on-first-failure? :nondeterminism-strictness :database :database-key :name
    :phases :suppress-health-checks :show-statistics? :observations? :engine-observability
    :coverage :stateful-coverage
    :counterexample})

(def ^:private engine-observability-keys
  #{:directory :phases :record-fn :redact-fn
    :max-record-bytes :max-total-bytes :max-records})

(def ^:private engine-observability-defaults
  {:max-record-bytes 262144
   :max-total-bytes 4194304
   :max-records 1024})

(def ^:private engine-observation-metadata
  (str "{\"backend\":{\"name\":\"jolt-hegel\",\"version\":\""
       version/jolt-hegel-version "\"}}"))

(defn- require-string! [option value]
  (when-not (string? value)
    (validation/usage-error!
     ::invalid-option (str (name option) " must be a string") {option value}))
  value)

(defn- require-option-keywords! [option values allowed]
  (when-not (and (coll? values) (not (string? values)))
    (validation/usage-error!
     ::invalid-option (str (name option) " must be a collection") {option values}))
  (doseq [value values]
    (enum-value! (if (= option :phases) :phase :health-check) allowed value))
  values)

(defn- validate-seed! [seed]
  #?(:cljs (when-not (and (js/Number.isSafeInteger seed) (not (neg? seed)))
             (validation/usage-error!
              ::invalid-option
              "seed on a JavaScript host must be a non-negative safe integer (0 to 2^53-1)"
              {:option :seed :value seed}))
     :default (validation/require-integer-range! ::invalid-option :seed seed
                                                 0 max-uint64)))

(defn- validate-run-options! [opts case-fn]
  (validation/reject-unknown-keys! ::invalid-option "run-test! options"
                                   run-option-keys opts)
  (when-not (fn? case-fn)
    (validation/usage-error! ::invalid-option "run-test! case-fn must be a function"
                             {:case-fn case-fn}))
  (when (contains? opts :mode)
    (validation/usage-error!
     ::removed-mode
     "libhegel removed :mode; omit it for normal runs. :test-cases 1 sets a valid-case budget, not the former no-shrink single-test-case mode."
     {:mode (:mode opts)}))
  (when (and (contains? opts :profile)
             (not (and (string? (:profile opts)) (seq (:profile opts)))))
    (validation/usage-error! ::invalid-option "profile must be a nonempty string" {:profile (:profile opts)}))
  (when-let [location (:test-location opts)]
    (validation/reject-unknown-keys! ::invalid-option "test location"
                                     #{:file :line :namespace :name} location)
    (doseq [key [:file :namespace :name]]
      (when-not (and (string? (get location key)) (seq (get location key)))
        (validation/usage-error! ::invalid-option "test location requires nonempty strings"
                                 {:field key :location location})))
    (validation/require-integer-range! ::invalid-option :line (:line location) 0 4294967295))
  (when (contains? opts :backend)
    (enum-value! :backend backend-values (:backend opts)))
  (when (contains? opts :verbosity)
    (enum-value! :verbosity verbosity-values (:verbosity opts)))
  (when (contains? opts :nondeterminism-strictness)
    (enum-value! :nondeterminism-strictness {:quiet 0 :warn 1 :error 2} (:nondeterminism-strictness opts)))
  (when (contains? opts :test-cases)
    #?(:cljs (let [v (:test-cases opts)]
               (when-not (and (integer? v)
                              (js/Number.isFinite v)
                              (<= (js/BigInt 1) (js/BigInt v) max-uint64-exact))
                 (validation/usage-error!
                  ::invalid-option
                  "test-cases must be an integer between 1 and UINT64_MAX"
                  {:option :test-cases :value v})))
       :default (validation/require-integer-range! ::invalid-option :test-cases
                                                   (:test-cases opts) 1 max-uint64)))
  (when (contains? opts :stateful-step-count)
    #?(:cljs (let [v (:stateful-step-count opts)]
               (when-not (and (integer? v)
                              (js/Number.isFinite v)
                              (<= (js/BigInt 1) (js/BigInt v) max-int64-exact))
                 (validation/usage-error!
                  ::invalid-option
                  "stateful-step-count must be an integer between 1 and INT64_MAX"
                  {:option :stateful-step-count :value v})))
       :default (validation/require-integer-range! ::invalid-option :stateful-step-count
                                                   (:stateful-step-count opts) 1 max-int64)))
  (when (contains? opts :seed)
    (validate-seed! (:seed opts)))
  (doseq [option [:print-blob? :unbounded-choices? :derandomize? :report-multiple-failures? :stop-on-first-failure?
                  :show-statistics? :observations?]
          :when (contains? opts option)]
    (validation/require-boolean! ::invalid-option option (get opts option)))
  (doseq [option [:database :database-key :name]
          :when (contains? opts option)]
    (require-string! option (get opts option)))
  (when (contains? opts :phases)
    (require-option-keywords! :phases (:phases opts) phase-values))
  (when (contains? opts :suppress-health-checks)
    (require-option-keywords! :suppress-health-checks
                              (:suppress-health-checks opts)
                              health-check-values))
  (when (contains? opts :engine-observability)
    (let [config (:engine-observability opts)]
      (when-not (map? config)
        (validation/usage-error! ::invalid-option
                                 "engine-observability must be a map"
                                 {:engine-observability config}))
      (validation/reject-unknown-keys! ::invalid-option "engine observability"
                                       engine-observability-keys config)
      (when-not (or (contains? config :directory) (fn? (:record-fn config)))
        (validation/usage-error! ::invalid-option
                                 "engine-observability requires :directory or :record-fn"
                                 {:engine-observability config}))
      (when (contains? config :directory)
        (let [directory (:directory config)]
          (when-not (or (= :default directory)
                        (and (string? directory) (not (str/blank? directory))))
            (validation/usage-error! ::invalid-option
                                     "engine observability directory must be :default or a nonempty string"
                                     {:directory directory}))))
      (doseq [option [:record-fn :redact-fn]
              :when (contains? config option)]
        (when-not (fn? (get config option))
          (validation/usage-error! ::invalid-option
                                   (str (name option) " must be a function")
                                   {option (get config option)})))
      (when (contains? config :phases)
        (require-option-keywords! :phases (:phases config) phase-values))
      (doseq [option [:max-record-bytes :max-total-bytes :max-records]
              :let [value (get (merge engine-observability-defaults config) option)]]
        (validation/require-integer-range! ::invalid-option option value 1 max-int64))))
  (rule-coverage/validate! opts)
  (observation-policy/validate-coverage! opts)
  ;; Validated before native setup, purely for its usage-error effect: the
  ;; resolved map is recomputed where it is actually needed.
  (render/resolve-options (:counterexample opts))
  opts)

(defn- engine-observability-config [opts]
  (when-let [config (:engine-observability opts)]
    (merge engine-observability-defaults config)))

(defn- retain-engine-record! [capture config record byte-count]
  (let [{:keys [max-total-bytes max-records]} config
        {:keys [bytes records]} @capture]
    (when (>= (count records) max-records)
      (throw (ex-info "native observation record count exceeds its limit"
                      {:type ::engine-observation-limit
                       :limit :records :max max-records})))
    (when (> (+ bytes byte-count) max-total-bytes)
      (throw (ex-info "native observation records exceed their total byte limit"
                      {:type ::engine-observation-limit
                       :limit :bytes :max max-total-bytes})))
    (swap! capture (fn [state]
                     (-> state
                         (update :bytes + byte-count)
                         (update :records conj record))))))

(defn- deliver-engine-records! [capture config]
  (let [redact (or (:redact-fn config) identity)
        record-fn (:record-fn config)]
    (doseq [record (:records @capture)]
      (when-let [redacted (redact record)]
        (when-not (string? redacted)
          (throw (ex-info "engine observability redaction must return a string or nil"
                          {:type ::invalid-engine-observation-redaction})))
        (record-fn redacted)))
    {:records (count (:records @capture))
     :bytes (:bytes @capture)}))

(defn- with-engine-observability [config call]
  (if (:record-fn config)
    (let [capture (atom {:bytes 0 :records []})
          result (hffi/with-observability-callback
                  (:max-record-bytes config)
                  #(retain-engine-record! capture config %1 %2)
                  call)
          summary (deliver-engine-records! capture config)]
      (assoc result :engine-observability summary))
    (call nil)))

(defn- error-outcome
  "The case outcome for an error the case function raised, or a rethrow of a
  usage, inconclusive or native error."
  [error]
  (cond
    (hffi/stop-test? error)
    {:status :overrun}

    (or (hffi/assumption-rejected? error)
        (= ::assumption-rejected (:type (ex-data error))))
    {:status :invalid}

    (or (usage-error? error)
        (:hegel/inconclusive? (ex-data error))
        (hffi/error? error))
    (throw error)

    :else
    {:status :interesting
     :origin (exception-origin error)
     :exception error}))

(defn- run-body [test-case case-fn]
  (host/try-catch-all
   {:status :valid
    :value (binding [*test-case* test-case]
             (case-fn test-case))}
   error
   (error-outcome error)))

#?(:cljs
   (defn- guard
     "`f` as a promise callback that rejects with what f throws. nbb wraps an
     error thrown out of a callback in a :sci/error; a rejection keeps it."
     [f]
     (fn [value]
       (try (f value) (catch :default e (js/Promise.reject e))))))

#?(:cljs
   (defn- then!
     "(.then p f g) with both callbacks guarded."
     ([^js p f] (.then p (guard f)))
     ([^js p f g] (.then p (guard f) (guard g)))))

#?(:cljs
   (defn- promise-finally
     "Run (cleanup) once `p` settles, keeping p's value or error unless the
     cleanup throws, as try/finally does."
     [p cleanup]
     (then! p
            (fn [value] (cleanup) value)
            (fn [error] (cleanup) (js/Promise.reject error)))))

#?(:cljs
   (defn- run-body-async
     "Like run-body, but awaits a case function that returns a promise.
     Returns a promise of the outcome; it rejects where run-body throws.
     The case function's synchronous part runs with `step-count` bound as
     hffi/*stateful-step-count*; the binding ends at its first await."
     [test-case case-fn step-count]
     (let [call (fn []
                  (binding [*test-case* test-case
                            hffi/*stateful-step-count* step-count]
                    (case-fn test-case)))
           store {:test-case test-case :live? (atom true)}
           clear! #(if async-local
                     (reset! (:live? store) false)
                     (reset! async-test-case nil))]
       (when-not async-local (reset! async-test-case test-case))
       (-> (js/Promise.
            (fn [resolve reject]
              (try
                (let [^js value (if async-local (.run async-local store call) (call))]
                  (if (and (some? value) (fn? (.-then value)))
                    (.then value resolve reject)
                    ;; A synchronous return ends the case now: anything it
                    ;; queued (microtasks included) must not see it as live.
                    (do (clear!) (resolve value))))
                (catch :default error (clear!) (reject error)))))
           (then! (fn [value]
                    (clear!)
                    {:status :valid :value value})
                  (fn [error]
                    (clear!)
                    (error-outcome (host/unwrap-error error))))))))

(defn- native-status [status]
  (case status
    :valid hffi/status-valid
    :invalid hffi/status-invalid
    :overrun hffi/status-overrun
    :interesting hffi/status-interesting))

(defn- failure-detail [error message]
  ;; Only stamped/debug failures need the stack. Leave arbitrary exception
  ;; data out of the native text; callers already hold the original exception.
  #?(:jank message
     :cljs message
     :default
     (host/try-catch-all
      (let [frames (:trace (Throwable->map error))]
        (if (seq frames)
          (str message "\n" (str/join "\n" (map pr-str frames)))
          message))
      _ message)))

(defn- mark-outcome! [test-case outcome wants-output? wants-detail?]
  (let [error (:exception outcome)
        message (when (and error wants-output?)
                  (str (exception-type-name error) ": " (ex-message error)))
        summary (when message
                  (let [[line more] (str/split message #"[\r\n]" 2)]
                    (if more (str line " …") line)))]
    (hffi/mark-complete! (:context test-case) (:handle test-case)
                         (native-status (:status outcome)) (:origin outcome)
                         summary (when (and error wants-detail?) (failure-detail error message)))))

(defn- count-outcome [counts outcome]
  (-> counts
      (update :test-cases inc)
      (update (case (:status outcome)
                :valid :valid-test-cases
                :invalid :invalid-test-cases
                :overrun :overrun-test-cases
                :interesting :interesting-test-cases)
              inc)))

(defn- throwable-observation [error]
  {:type (exception-type-name error)
   :message (ex-message error)
   :data (dissoc (ex-data error) :hegel.stateful.journal/journal)})

(defn- observation-index [observed origin]
  (first
   (keep-indexed (fn [index observation]
                   (when (= origin (:origin observation))
                     index))
                 observed)))

(defn- record-observed-failure [observed outcome]
  (if (not= :interesting (:status outcome))
    observed
    (let [origin (:origin outcome)
          details (throwable-observation (:exception outcome))]
      (if-let [index (observation-index observed origin)]
        (-> observed
            (update-in [index :count] inc)
            (assoc-in [index :last] details))
        (if (< (count observed) max-observed-failure-origins)
          (conj observed
                {:origin origin
                 :count 1
                 :first details
                 :last details})
          observed)))))

(defn- resolved-settings [ctx settings]
  (let [value #(hffi/settings-value! ctx settings %1 %2)
        flag #(not (zero? (value % :uint8)))
        enums (fn [table mask] (vec (for [[key bit] table :when (pos? (bit-and mask bit))] key)))
        seed (hffi/settings-seed! ctx settings)]
    (cond->
     {:backend ({1 :default 2 :urandom} (value :settings-get-backend :int32))
      :test-cases (value :settings-get-test-cases :uint64)
      :verbosity ({0 :normal 1 :quiet 2 :verbose 3 :debug} (value :settings-get-verbosity :int32))
      :derandomize? (flag :settings-get-derandomize)
      :report-multiple-failures? (flag :settings-get-report-multiple-failures)
      :stop-on-first-failure? (flag :settings-get-stop-on-first-failure)
      :unbounded-choices? (flag :settings-get-unbounded-choices)
      :phases (enums phase-values (value :settings-get-phases :uint32))
      :suppress-health-checks (enums health-check-values (value :settings-get-suppress-health-check :uint32))}
      (some? seed) (assoc :seed seed))))

(defn- configure-settings! [ctx settings opts]
  (when-let [location (:test-location opts)]
    (hffi/settings-set-test-location! ctx settings location))
  (when (contains? opts :unbounded-choices?)
    (hffi/settings-set-unbounded-choices! ctx settings (:unbounded-choices? opts)))
  (when (contains? opts :print-blob?)
    (hffi/settings-set-print-blob! ctx settings (:print-blob? opts)))
  (when (contains? opts :backend)
    (hffi/settings-set-backend!
     ctx settings (enum-value! :backend backend-values (:backend opts))))
  (when (contains? opts :test-cases)
    (hffi/settings-set-test-cases! ctx settings (:test-cases opts)))
  ;; Retain the public abort-on-nondeterminism default, while allowing the
  ;; new native confirmation/shrinking policy explicitly.
  (hffi/settings-set-nondeterminism-strictness!
   ctx settings ({:quiet 0 :warn 1 :error 2} (get opts :nondeterminism-strictness :error)))
  (when (contains? opts :stop-on-first-failure?)
    (hffi/settings-set-stop-on-first-failure! ctx settings (:stop-on-first-failure? opts)))
  (when (contains? opts :verbosity)
    (hffi/settings-set-verbosity!
     ctx settings
     (enum-value! :verbosity verbosity-values (:verbosity opts))))
  ;; run-test! always resolves a seed before reaching this function. Passing it
  ;; explicitly lets callers replay every run, including one started without a
  ;; :seed option.
  (hffi/settings-set-seed! ctx settings (:seed opts) true)
  (when (contains? opts :derandomize?)
    (hffi/settings-set-derandomize!
     ctx settings (:derandomize? opts)))
  (when (contains? opts :report-multiple-failures?)
    (hffi/settings-set-report-multiple-failures!
     ctx settings (:report-multiple-failures? opts)))
  (when (contains? opts :show-statistics?)
    (hffi/settings-set-show-statistics! ctx settings (:show-statistics? opts)))
  (when-let [config (:engine-observability opts)]
    (when (contains? config :directory)
      (hffi/settings-set-observability!
       ctx settings (if (= :default (:directory config)) "" (:directory config))))
    (when (contains? config :phases)
      (hffi/settings-set-observability-phases!
       ctx settings (enum-mask! :phase phase-values (:phases config)))))
  (when (contains? opts :database)
    (hffi/settings-set-database! ctx settings (:database opts)))
  (when (or (contains? opts :database-key)
            (contains? opts :name))
    (hffi/settings-set-database-key!
     ctx settings (or (:database-key opts) (:name opts))))
  (when (contains? opts :phases)
    (hffi/settings-set-phases!
     ctx settings (enum-mask! :phase phase-values (:phases opts))))
  (when (contains? opts :suppress-health-checks)
    (hffi/settings-set-suppress-health-check!
     ctx settings
     (enum-mask! :health-check
                 health-check-values
                 (:suppress-health-checks opts))))
  nil)

(defn- start-case
  "Read a pulled case's flags and build its TestCase."
  [ctx handle verbosity run-observations render-opts]
  (let [wants-observation? (hffi/test-case-wants-observation? ctx handle)
        wants-output? (hffi/test-case-wants-output? ctx handle)
        verbose? (= :verbose verbosity)
        ;; Verbose streams every case but only stamped cases want detail.
        ;; At debug, the NULL sink preserves the same capture distinction.
        capture? (if (and verbose? wants-output?)
                   (hffi/test-case-wants-detail? ctx handle)
                   wants-output?)]
    {:wants-observation? wants-observation?
     :wants-output? wants-output?
     :verbose? verbose?
     :capture? capture?
     :test-case (observed-test-case ctx handle capture? verbosity run-observations render-opts wants-output?)}))

(defn- describe-case!
  [ctx handle {:keys [wants-observation?]}]
  ;; The Clojure API has no fixed argument list: draws happen dynamically
  ;; inside case-fn. Supply an explicit empty argument object rather than
  ;; serializing arbitrary user values or exception data without a
  ;; redaction contract. Native notes, events, targets and shrink metadata
  ;; remain available in the engine record.
  (when wants-observation?
    (hffi/test-case-set-observation-data! ctx handle "{}")
    (hffi/test-case-set-observation-metadata!
     ctx handle engine-observation-metadata)))

(defn- complete-case!
  "Report a case's outcome to libhegel and record it. Returns
  [capture? outcome snapshot]."
  [ctx handle verbosity run-observations {:keys [wants-output? verbose? capture? test-case]} outcome]
  (let [interesting? (= :interesting (:status outcome))
        wants-detail? (and interesting? wants-output?
                           (if verbose? capture?
                             (hffi/test-case-wants-detail? ctx handle)))
        emit-debug? (and (= :debug verbosity) (not capture?))]
    (mark-outcome! test-case outcome wants-output? wants-detail?)
    (let [snapshot (when (or interesting? emit-debug?)
                     (render/finish! (:render test-case) (not capture?)))]
      (when emit-debug? (render/emit! snapshot))
      (record-observations! run-observations test-case outcome)
      [capture? outcome snapshot])))

(defn- execute-case! [ctx handle verbosity case-fn run-observations render-opts]
  ;; Own the handle from the moment next-test-case! returns it. Flag reads and
  ;; frontend setup can throw before any cleanup has been registered.
  (try
    (let [started (start-case ctx handle verbosity run-observations render-opts)
          test-case (:test-case started)]
      (try
        (describe-case! ctx handle started)
        (complete-case! ctx handle verbosity run-observations started
                        (run-body test-case case-fn))
        (finally (run-native-cleanups! test-case))))
    (finally (hffi/test-case-free! ctx handle))))



#?(:cljs
   (defn- execute-case-async!
     "execute-case!, awaiting the case function. Returns a promise."
     [ctx handle verbosity case-fn run-observations render-opts step-count]
     (-> (js/Promise.resolve nil)
         (then! (fn [_]
                  (let [started (start-case ctx handle verbosity run-observations render-opts)
                        test-case (:test-case started)]
                    (-> (js/Promise.resolve nil)
                        (then! (fn [_]
                                 (describe-case! ctx handle started)
                                 (run-body-async test-case case-fn step-count)))
                        (then! (fn [outcome]
                                 (complete-case! ctx handle verbosity run-observations started outcome)))
                        (promise-finally #(run-native-cleanups! test-case))))))
         (promise-finally #(hffi/test-case-free! ctx handle)))))

(def ^:private initial-run-state
  {:counts {:test-cases 0 :valid-test-cases 0 :invalid-test-cases 0
            :overrun-test-cases 0 :interesting-test-cases 0}
   :observed [] :captures {} :last-failure nil})

(defn- fold-case [{:keys [counts observed captures last-failure]} [capture? outcome snapshot]]
  {:counts (count-outcome counts outcome)
   :observed (record-observed-failure observed outcome)
   :captures (if (and capture? (= :interesting (:status outcome)))
               (assoc captures (:origin outcome)
                      (assoc outcome :counterexample snapshot
                                     :replay-origin (:origin outcome) :reproduced? true))
               captures)
   :last-failure (if (= :interesting (:status outcome))
                   (assoc outcome :counterexample snapshot) last-failure)})

(defn- run-summary [{:keys [counts observed captures last-failure]}]
  (assoc counts :observed-failures observed :captures captures
                :last-failure last-failure))

(defn- drive-run! [ctx run verbosity case-fn run-observations render-opts]
  (loop [state initial-run-state]
    (if-let [handle (hffi/next-test-case! ctx run)]
      (recur (fold-case state (execute-case! ctx handle verbosity case-fn run-observations render-opts)))
      (run-summary state))))

#?(:cljs
   (defn- drive-run-async!
     "drive-run!, awaiting each case before pulling the next. Returns a
     promise of the run summary. Each case runs with `step-count` bound as
     hffi/*stateful-step-count* until its first await."
     [ctx run verbosity case-fn run-observations render-opts step-count]
     (letfn [(step [state]
               (if-let [handle (hffi/next-test-case! ctx run)]
                 (then! (execute-case-async! ctx handle verbosity case-fn run-observations render-opts step-count)
                        #(step (fold-case state %)))
                 (js/Promise.resolve (run-summary state))))]
       (-> (js/Promise.resolve initial-run-state) (then! step)))))

(defn- snapshot-failure! [ctx result index]
  (let [failure (hffi/run-result-failure! ctx result index)]
    (try
      (let [output (host/try-catch-all (hffi/failure-output! ctx failure) _ ::read-error)
            diagnostic (host/try-catch-all (hffi/failure-diagnostic! ctx failure) _ ::read-error)]
        {:origin (hffi/failure-origin! ctx failure)
         :reproduction-blob (hffi/failure-reproduction-blob! ctx failure)
         :caveat (hffi/failure-caveat! ctx failure)
         :output (when-not (= ::read-error output) output)
         :diagnostic (when-not (= ::read-error diagnostic) diagnostic)
         ::read-error? (or (= ::read-error output) (= ::read-error diagnostic))})
      (finally
        (hffi/failure-free! ctx failure)))))

(defn- snapshot-failures! [ctx result]
  (let [n (hffi/run-result-failure-count! ctx result)]
    (mapv #(snapshot-failure! ctx result %) (range n))))

(defn- captured-failure
  ([captures failure] (captured-failure captures failure nil))
  ([captures failure last-failure]
   (if (and (nil? (:reproduction-blob failure))
            last-failure (= (:origin failure) (:origin last-failure))
            (not (contains? captures (:origin failure))))
     ;; Antithesis single-case workloads deliberately do not record or replay.
     ;; Retain one execution's evidence without claiming confirmation.
     (merge last-failure (dissoc failure ::read-error?) {:reproduced? false :unrecorded? true})
     (let [captured (get captures (:origin failure))]
       (merge {:status :missing-capture :reproduced? false}
              captured (dissoc failure ::read-error?)
              {:counterexample (render/attach-failure-output
                                (:counterexample captured) (:output failure) (::read-error? failure))})))))

(defn- replay-miss [failure counts]
  (let [total (:test-cases counts)
        observed (get-in counts [:last-failure :origin])
        reason (cond
                 (and observed (not= observed (:origin failure))) :different-origin
                 (zero? total) :unconfirmed
                 (= total (:invalid-test-cases counts)) :assumption-rejected
                 (= total (:overrun-test-cases counts)) :overrun
                 (= total (:valid-test-cases counts)) :passed
                 :else :unconfirmed)]
    (cond-> (assoc failure :status :not-reproduced :reproduced? false
                          :counterexample nil :reason reason)
      (= :different-origin reason) (assoc :observed-origin observed))))

(defn- replay-failure!
  ([ctx settings verbosity case-fn failure render-opts]
   (replay-failure! ctx settings verbosity case-fn failure render-opts nil))
  ([ctx settings verbosity case-fn failure render-opts run-observations]
   (if-let [blob (:reproduction-blob failure)]
     (let [run (hffi/run-start-blob! ctx settings blob (not= :debug verbosity))]
       (try
         (let [counts (drive-run! ctx run verbosity case-fn run-observations render-opts)
               result (hffi/run-result! ctx run)]
           (try
             (when (= hffi/run-status-error (hffi/run-result-status! ctx result))
               (throw (ex-info (str "Hegel replay error: " (hffi/run-result-error! ctx result))
                               {:type ::run-error})))
             (let [reported (snapshot-failures! ctx result)
                   matching (some #(when (= (:origin failure) (:origin %)) %) reported)
                   replayed (if matching
                              (captured-failure (:captures counts) (merge failure matching))
                              (replay-miss failure counts))]
               (when (not= :verbose verbosity) (render/emit! (:counterexample replayed)))
               replayed)
             (finally (hffi/run-result-free! ctx result))))
         (finally (hffi/run-free! ctx run))))
     (assoc failure :status :missing-reproduction-blob :reproduced? false :counterexample nil))))

(defn- run-status [native]
  (case native
    0 :passed
    1 :failed
    2 :error
    (throw (ex-info (str "unknown libhegel run status " native)
                    {:type ::unknown-run-status
                     :status native}))))



(defn- public-final [replayed]
  (mapv #(select-keys % [:status :value :origin :replay-origin :exception
                         :counterexample :reason :observed-origin])
        replayed))

(defn- capture-replay-options [opts]
  ;; These are already validated run options. Capture without applying export
  ;; bounds: a valid ordinary run must not fail merely because its eventual
  ;; artifact would exceed the deliberately smaller transport limits.
  (let [options (select-keys opts
                             [:backend :unbounded-choices? :test-cases :stateful-step-count
                              :verbosity :derandomize? :report-multiple-failures?
                              :stop-on-first-failure? :nondeterminism-strictness
                              :phases :suppress-health-checks])]
    (cond-> options
      (contains? options :phases) (update :phases vec)
      (contains? options :suppress-health-checks)
      (update :suppress-health-checks vec))))

(defn replay-bundle!
  "Directly replay the failure blobs in a trusted, validated bundle.

  `expected-provenance` must come from the current deployment/property
  manifest, independently of the input bundle. Supply the actual Hegel SHA,
  runtime identity and generator/model revisions; these assertions cannot be
  inferred from a function object. Every provenance field must match exactly.
  The current host and pinned native version are checked as well, followed by
  the ordinary loaded-library version gate before replay allocation.

  Returns :status :incompatible with :mismatches without executing a property,
  or :reproduced/:not-reproduced with per-failure results. Uses strict
  schema-first validation via `replay-bundle/compatibility`: a bundle that does
  not conform to the supported v1 schema (including unknown options) throws
  ::hegel.replay-bundle/invalid-bundle before provenance mismatches are
  reported; execution-time validation (`validate-run-options!`, including
  `case-fn` and JavaScript safe-integer seed bounds) runs only after
  provenance matches. On JavaScript hosts, seeds must be non-negative safe
  integers (0 to 2^53-1), matching `run-test!` and `run-test-async!`. A native
  blob replay run drives capture and confirmation; no seed-based generation is
  substituted and persistence is disabled.
  Usage, native and inconclusive errors propagate after resource cleanup.

  IMPORTANT: use only trusted artifacts. EDN bounds and matching provenance
  do not authenticate blobs or bound native decompression/property execution.
  Reproduction blobs may contain sensitive generated data."
  [expected-provenance bundle case-fn]
  (let [{:keys [mismatches]} (replay-bundle/compatibility expected-provenance bundle)
        mismatches
        (cond-> (mapv #(assoc % :source :bundle) mismatches)
          (not= (host/runtime) (get-in expected-provenance [:runtime :host]))
          (conj {:path [:runtime :host]
                 :source :runtime
                 :expected (get-in expected-provenance [:runtime :host])
                 :actual (host/runtime)})
          (not= version/libhegel-version (:libhegel-version expected-provenance))
          (conj {:path [:libhegel-version]
                 :source :native-binding
                 :expected (:libhegel-version expected-provenance)
                 :actual version/libhegel-version}))]
    (if (seq mismatches)
      {:status :incompatible :reproduced? false :mismatches mismatches}
      (let [seed #?(:cljs (let [big (js/BigInt (:seed bundle))]
                            (when (> big max-safe-seed-bigint)
                              (validation/usage-error!
                               ::invalid-option
                               "replay-bundle! seed exceeds JavaScript's exact safe integer range (0 to 2^53-1)"
                               {:option :seed :seed (:seed bundle)}))
                            (js/Number big))
                    :default (bigint (:seed bundle)))
            opts (assoc (:options bundle) :seed seed :database "")]
        (validate-run-options! opts case-fn)
        (hffi/ensure-compatible-version!)
        (let [ctx (hffi/context-new!)
              render-opts (render/resolve-options (:counterexample opts))]
          (try
            (let [settings (hffi/settings-new-for-profile! ctx "base")]
              (try
                (configure-settings! ctx settings opts)
                (let [failures (binding [hffi/*stateful-step-count* (get opts :stateful-step-count 50)]
                                 (mapv #(replay-failure!
                                      ctx settings (or (:verbosity opts) :normal)
                                      case-fn % render-opts)
                                    (:failures bundle)))
                      reproduced? (every? :reproduced? failures)]
                  {:status (if reproduced? :reproduced :not-reproduced)
                   :reproduced? reproduced?
                   :flaky? (boolean (or (not reproduced?) (some :caveat failures)))
                   :seed (:seed bundle)
                   :replay-options (capture-replay-options opts)
                   :n-failures (count failures)
                   :failures failures
                   :final (public-final failures)})
                (finally
                  (hffi/settings-free! ctx settings))))
            (finally
              (hffi/context-free! ctx))))))))

(defn- new-settings! [ctx overrides]
  (if-let [profile (:profile overrides)]
    (hffi/settings-new-for-profile! ctx profile)
    (hffi/settings-new! ctx)))

(defn- configure-run!
  "Resolve the effective options and seed and apply them to `settings`.
  Returns the effective options."
  [ctx settings overrides]
  (let [effective (merge (resolved-settings ctx settings) overrides)
        seed (resolve-seed effective)
        _ (validate-seed! seed)
        opts (assoc effective :seed seed
                              :nondeterminism-strictness (get overrides :nondeterminism-strictness :error))]
    (configure-settings! ctx settings (assoc overrides :seed seed))
    opts))

(defn- native-run-result
  "The result map of a driven run, from its summary and libhegel's result."
  [ctx run opts counts run-observations replay-options]
  (let [result (hffi/run-result! ctx run)]
        (try
          (let [status (run-status (hffi/run-result-status! ctx result))
                run-error (when (= :error status)
                            (or (hffi/run-result-error! ctx result)
                                "unknown error"))]
            (if (and run-error (contains? #{2 3} (hffi/run-result-error-kind! ctx result)))
              (observation-policy/finish
               (merge
                (dissoc counts :captures :last-failure)
                {:passed? false
                 :status :error
                 :seed (str (:seed opts))
                 :replay-options replay-options
                 :flaky? true
                 :health-check-failure? nil
                 :error run-error
                 :n-failures 0
                 :failures []
                 :final []})
               opts (when run-observations @run-observations))
              (do
                (when run-error
                  (throw
                   (ex-info
                    (str "Hegel run error: " run-error)
                    {:type ::run-error
                     :seed (str (:seed opts))})))
                (let [failures (if (= :failed status)
                                 (snapshot-failures! ctx result)
                                 [])
                      replayed (mapv #(captured-failure (:captures counts) % (:last-failure counts)) failures)]
                  (when (not= :verbose (:verbosity opts))
                    (doseq [failure replayed]
                      (render/emit! (:counterexample failure))))
                  (observation-policy/finish
                   (merge
                    (dissoc counts :captures :last-failure)
                    {:passed? (= :passed status)
                     :status status
                     :seed (str (:seed opts))
                     :replay-options replay-options
                     :flaky?
                     (boolean
                      (some #(or (:caveat %)
                                 (and (not (:reproduced? %))
                                      (not (:unrecorded? %)))) replayed))
                     :health-check-failure? nil
                     :error nil
                     :n-failures (count failures)
                     :failures replayed
                     :final (public-final replayed)})
                   opts (when run-observations @run-observations))))))
          (finally
            (hffi/run-result-free! ctx result)))))

(defn- execute-native-run!
  [ctx settings opts case-fn run-observations render-opts replay-options callback]
  (let [run (hffi/run-start! ctx settings (not= :debug (:verbosity opts)))]
    (try
      (when callback
        ;; Registration must happen before the first next-test-case call, and
        ;; callback storage remains live until run-free! returns.
        (hffi/run-set-observability-callback! ctx run callback))
      (native-run-result ctx run opts
                         (binding [hffi/*stateful-step-count* (get opts :stateful-step-count 50)]
                           (drive-run! ctx run (or (:verbosity opts) :normal)
                                       case-fn run-observations render-opts))
                         run-observations replay-options)
      (finally
        (hffi/run-free! ctx run)))))

(defn ^{:jolt.aspects/id :hegel.core/run-test
        :jolt.aspects/role :test/property-run}
  run-test!
  "Run `case-fn` under libhegel and return an aggregate result map.

  The function receives a TestCase and also runs with `*test-case*` bound, so
  generators can be drawn with `draw!`. Property failures are ordinary thrown
  exceptions. Use a stable `:hegel/origin` in ex-data when distinct assertion
  sites need distinct failure identities.

  Supported options are :backend, :test-cases, :stateful-step-count,
  :verbosity, :seed,
  :derandomize?, :report-multiple-failures?, :stop-on-first-failure?,
  :nondeterminism-strictness (:quiet/:warn/:error; default :error),
  :database, :database-key/:name,
  :phases, :suppress-health-checks, :show-statistics?, :observations?,
  :engine-observability, :coverage, and :counterexample. Engine observability
  writes native JSONL or delivers bounded callback records after native cleanup;
  it never automatically serializes generated inputs. Coverage names its scope and categorical
  requirements explicitly; it uses completed valid exploration cases, never
  final replay. A missed requirement changes an otherwise passing result to
  :coverage-failed without inventing a native failure blob. :counterexample
  is a diagnostic-only closed map of :render-fn, :redact-fn,
  :max-output-units, and :max-width that controls note!/labelled-draw!
  output; it is never captured into :replay-options. The C ABI does not
  expose an automatically chosen seed, so this wrapper always chooses and
  supplies one. When :derandomize? is true and no seed was supplied, it
  derives a stable seed from :database-key/:name. Property verdicts and
  libhegel-detected nondeterminism return result maps; the latter has
  :status :error, :flaky? true, and an :error explanation. Setup,
  health-check, and unexpected engine errors throw."
  [opts case-fn]
  (let [overrides (validate-run-options! opts case-fn)
        render-opts (render/resolve-options (:counterexample overrides))
        run-observations (some-> (observation-policy/initial overrides) atom)]
    (hffi/ensure-compatible-version!)
    (let [ctx (hffi/context-new!)]
      (try
        (let [settings (new-settings! ctx overrides)]
          (try
            (let [opts (configure-run! ctx settings overrides)]
              (with-engine-observability
                (engine-observability-config overrides)
                #(execute-native-run! ctx settings opts case-fn run-observations
                                      render-opts (capture-replay-options opts) %)))
            (finally
              (hffi/settings-free! ctx settings))))
        (finally
          (hffi/context-free! ctx))))))


#?(:cljs
   (defn run-test-async!
     "run-test! for a case function that may return a promise (ClojureScript).
     Each case is awaited before libhegel pulls the next, and its resolved
     value or rejection decides the case as a return or throw does in
     run-test!. Draws and other test-case operations work before and after
     the case function's awaits. Returns a promise of the same result map;
     it rejects where run-test! throws.

     Where the host has AsyncLocalStorage (Node, and so nbb, Bun and Deno),
     each case runs in its own async context: only code the case function
     starts sees its test case, and runs may overlap or nest. Elsewhere one
     asynchronous run may be in flight; starting another, nested or not,
     rejects with a usage error, and any code that runs while a case awaits
     can reach its test case.

     :engine-observability with a :record-fn is not supported here, and
     stateful runs see the default :stateful-step-count after an await."
     ^js [opts case-fn]
     (let [run (fn []
                 (let [overrides (validate-run-options! opts case-fn)
                       _ (when (:record-fn (engine-observability-config overrides))
                           (validation/usage-error!
                            ::invalid-option
                            "run-test-async! does not support an :engine-observability :record-fn"
                            {:option :engine-observability}))
                       render-opts (render/resolve-options (:counterexample overrides))
                       run-observations (some-> (observation-policy/initial overrides) atom)]
                   (hffi/ensure-compatible-version!)
                   (let [ctx (hffi/context-new!)]
                     (promise-finally
                      (-> (js/Promise.resolve nil)
                          (then!
                           (fn [_]
                             (let [settings (new-settings! ctx overrides)]
                               (promise-finally
                                (-> (js/Promise.resolve nil)
                                    (then!
                                     (fn [_]
                                       (let [opts (configure-run! ctx settings overrides)
                                             native-run (hffi/run-start! ctx settings (not= :debug (:verbosity opts)))]
                                         (promise-finally
                                          (-> (drive-run-async! ctx native-run (or (:verbosity opts) :normal)
                                                                case-fn run-observations render-opts
                                                                (get opts :stateful-step-count 50))
                                              (then! (fn [counts]
                                                       (native-run-result ctx native-run opts counts run-observations
                                                                          (capture-replay-options opts)))))
                                          #(hffi/run-free! ctx native-run))))))
                                #(hffi/settings-free! ctx settings))))))
                      #(hffi/context-free! ctx)))))
           start (fn [_]
                   (cond
                     async-local (run)
                     @async-run-active?
                     (validation/usage-error!
                      ::concurrent-async-run
                      "another run-test-async! is in flight; without AsyncLocalStorage only one may run at a time"
                      {})
                     :else
                     (do (reset! async-run-active? true)
                         (promise-finally (then! (js/Promise.resolve nil) (fn [_] (run)))
                                          #(reset! async-run-active? false)))))]
       (then! (js/Promise.resolve nil) start))))

(def test-fn!
  "Compatibility name for run-test!."
  run-test!)

(defmacro test!
  "Macro form of run-test! for an inline property body."
  [opts & body]
  `(run-test! ~opts (fn [~'_] ~@body)))

(defn- sample-failure! [run]
  ;; A failed property is normally returned by run-test!, rather than thrown.
  ;; Keep both the complete run and a portable summary of its original cause so
  ;; interactive callers never mistake a partial sample for a successful one.
  (let [cause (or (-> run :final first :exception)
                  (-> run :failures first :exception))]
    (throw
     (ex-info
      "Hegel sample failed"
      {:type ::sample-failed
       :run run
       :cause (when cause (throwable-observation cause))}
      cause))))

(defn sample
  "Generate up to n values for interactive inspection.

  Throws with the complete run result and original cause data when the
  underlying property fails or is flaky; it never returns a partial sample as
  a successful result."
  [n generator]
  (when-not (and (integer? n) (pos? n))
    (validation/usage-error! ::invalid-sample
                             "sample count must be a positive integer" {:n n}))
  (when-not (fn? generator)
    (validation/usage-error! ::invalid-sample
                             "sample requires a generator function"
                             {:generator generator}))
  (let [values (atom [])
        run (run-test! {:test-cases n
                        :database ""
                        :report-multiple-failures? false
                        :verbosity :quiet}
                       (fn [_]
                         (swap! values conj (draw! generator))))]
    (if (and (:passed? run) (not (:flaky? run)))
      @values
      (sample-failure! run))))
