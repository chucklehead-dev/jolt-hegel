(ns hegel.suites.generators
  "Generator contract scenarios, loaded only when their suite is selected."
  (:require [clojure.string :as str]
            [clojure.test :as t]
            [hegel.big-integer-test]
            [hegel.big-integer-ffi-test]
            [hegel.check :as check]
            [hegel.check.generators :as check-gen]
            [hegel.check.properties :as check-prop]
            [hegel.check.results :as check-results]
            [hegel.float32-test]
            [hegel.signed-bytes-test]
            [hegel.core :as h]
            [hegel.ffi :as hffi]
            [hegel.generator :as g]
            [hegel.generator-cleanup-test]
            [hegel.grammar-test]
            [hegel.internal.render :as render]
            [hegel.report :as report]
            [hegel.sequence-generators-test]
            [hegel.temporal-test]
            [hegel.test-support :as support]
            [hegel.transducer-program-smoke :as transducer-smoke]))

(defrecord EvidenceResult [passed? data]
  check-results/Result
  (pass? [_] passed?)
  (result-data [_] data))

(defn single-dispatch-result [data]
  (let [verdict-calls (atom 0)
        data-calls (atom 0)]
    (reify check-results/Result
      (pass? [_]
        (when-not (= 1 (swap! verdict-calls inc))
          (throw (ex-info "pass? called more than once" {})))
        false)
      (result-data [_]
        (when-not (= 1 (swap! data-calls inc))
          (throw (ex-info "result-data called more than once" {})))
        data))))

(defn test-check-generator-facade [context]
  (support/check!
   context "test.check-style Result defaults preserve Clojure truth semantics"
   (and (false? (check-results/pass? false))
        (false? (check-results/pass? nil))
        (check-results/pass? true)
        (check-results/pass? 0)
        (check-results/pass? [])
        (check-results/pass? "")
        (nil? (check-results/result-data :ordinary-value))))
  (let [user-generator
        (check-gen/let
         [id (check-gen/choose 1 100000)
          name check-gen/string-alphanumeric
          roles (check-gen/vector
                 (check-gen/elements [:admin :member]) 1 3)]
         {:id id :name name :roles roles})
        expression-generator
        (check-gen/recursive-gen
         (fn [child]
           (check-gen/one-of
            [(check-gen/fmap (fn [value] [:neg value]) child)
             (check-gen/let [left child right child]
               [:add left right])]))
         (check-gen/fmap (fn [value] [:num value])
                         (check-gen/choose -10 10)))
        values (atom [])
        result
        (h/run-test!
         {:test-cases 80
          :seed 20260830
          :database ""
          :verbosity :quiet}
         (fn [_]
           (swap! values conj
                  {:user (h/draw! user-generator)
                   :weighted (h/draw!
                              (check-gen/frequency
                               [[3 (check-gen/return :common)]
                                [1 (check-gen/return :rare)]]))
                   :distinct (h/draw!
                              (check-gen/vector-distinct
                               (check-gen/choose 0 20)
                               {:min-elements 2 :max-elements 5}))
                   :fixed (h/draw!
                           (check-gen/hash-map
                            :enabled check-gen/boolean
                            :limit (check-gen/choose 1 9)))
                   :integer-aliases
                   [(h/draw! check-gen/pos-int)
                    (h/draw! check-gen/neg-int)
                    (h/draw! check-gen/s-pos-int)
                    (h/draw! check-gen/s-neg-int)]
                   :zero-weight
                   (h/draw! (check-gen/frequency
                             [[0 (check-gen/return :unreachable)]
                              [1 (check-gen/return :reachable)]]))
                   :list-round-trip
                   (h/draw! (check-gen/list check-gen/small-integer))
                   :character (h/draw! check-gen/char)
                   :lexical [(h/draw! check-gen/keyword)
                             (h/draw! check-gen/keyword-ns)
                             (h/draw! check-gen/symbol)
                             (h/draw! check-gen/symbol-ns)]
                   :expression (h/draw! expression-generator)})))]
    (support/check! context
                    "test.check-style generators are native Hegel generators"
                    (and (check-gen/generator? user-generator)
                         (check-gen/generator? expression-generator)
                         (:passed? result)))
    (support/check!
     context "test.check-style composition preserves requested domains"
     (every?
      (fn [{:keys [user weighted distinct fixed integer-aliases zero-weight
                   list-round-trip character lexical expression]}]
        (and (<= 1 (:id user) 100000)
             (string? (:name user))
             (some? (re-matches #"[A-Za-z0-9]*" (:name user)))
             (<= 1 (count (:roles user)) 3)
             (every? #{:admin :member} (:roles user))
             (contains? #{:common :rare} weighted)
             (<= 2 (count distinct) 5)
             (= (count distinct) (count (clojure.core/set distinct)))
             (boolean? (:enabled fixed))
             (<= 1 (:limit fixed) 9)
             (let [[nonnegative nonpositive positive negative] integer-aliases]
               (and (<= 0 nonnegative 100)
                    (<= -100 nonpositive 0)
                    (<= 1 positive 101)
                    (<= -101 negative -1)))
             (= :reachable zero-weight)
             (= list-round-trip (apply list (vec list-round-trip)))
             (char? character)
             (<= 0 (int character) 255)
             (let [[plain-keyword namespaced-keyword plain-symbol
                    namespaced-symbol] lexical]
               (and (keyword? plain-keyword)
                    (nil? (namespace plain-keyword))
                    (keyword? namespaced-keyword)
                    (some? (namespace namespaced-keyword))
                    (symbol? plain-symbol)
                    (or (= '/ plain-symbol) (nil? (namespace plain-symbol)))
                    (symbol? namespaced-symbol)
                    (some? (namespace namespaced-symbol))))
             (contains? #{:num :neg :add} (first expression))))
      @values))
    (support/check!
     context "test.check-style interactive helpers return domain values"
     (let [default-samples (check-gen/sample (check-gen/return :default))
           samples (check-gen/sample (check-gen/elements [:a :b]) 5)
           generated (check-gen/generate (check-gen/return :only))]
       (and (= 10 (count default-samples))
            (every? #{:default} default-samples)
            (= 5 (count samples))
            (every? #{:a :b} samples)
            (= [] (check-gen/sample (check-gen/return :unused) 0))
            (= :only generated))))
    (support/check!
     context "engine-specific retry options fail with an actionable boundary"
     (let [retry-error (try
                         (check-gen/such-that even? (check-gen/choose 0 10) 100)
                         nil
                         (catch Throwable error error))
           size-error (try
                        (check-gen/generate (check-gen/return :unused) 10)
                        nil
                        (catch Throwable error error))
           seed-error (try
                        (check-gen/generate (check-gen/return :unused) 10 42)
                        nil
                        (catch Throwable error error))]
       (and (= ::check-gen/unsupported (:type (ex-data retry-error)))
            (= :such-that (:operation (ex-data retry-error)))
            (= ::check-gen/unsupported (:type (ex-data size-error)))
            (= :generate (:operation (ex-data size-error)))
            (= ::check-gen/unsupported (:type (ex-data seed-error)))
            (= :generate (:operation (ex-data seed-error))))))
    (let [passing
          (h/run-test!
           {:test-cases 20 :seed 20260901 :database "" :verbosity :quiet}
           (check-prop/for-all [x (check-gen/choose 0 10)
                                y (check-gen/choose 0 10)]
             (<= 0 (+ x y) 20)))
          failing
          (h/run-test!
           {:test-cases 40 :seed 20260902 :database "" :verbosity :quiet}
           (check-prop/for-all* [(check-gen/choose 0 10)] #(< % 0)))
          fixture (first (report/failure-fixtures failing))]
      (support/check!
       context "test.check-style property constructors run native Hegel properties"
       (and (:passed? passing)
            (= :failed (:status failing))
            (= "hegel.check.properties/false" (:origin fixture))
            (vector? (:input fixture))
            (= 1 (count (:input fixture))))))
    (let [passing
          (check/quick-check
           20
           (check-prop/for-all [x (check-gen/choose 0 10)] (<= 0 x 10))
           :seed 20260903)
          failing
          (check/quick-check
           20
           (check-prop/for-all [x (check-gen/choose 0 10)] (< x 0))
           :seed 20260904)
          generated-seed
          (check/quick-check 1 (check-prop/for-all [] true))
          returned-error
          (ex-info "returned failure" {:source :returned})
          returned-throwable
          (check/quick-check
           20
           (check-prop/for-all [_x (check-gen/choose 0 10)] returned-error)
           :seed 20260906)
          thrown
          (check/quick-check
           20
           (check-prop/for-all [x (check-gen/choose 0 10)]
             (throw (ex-info "predicate exploded" {:value x})))
           :seed 20260907)
          structured
          (check/quick-check
           20
           (check-prop/for-all [x (check-gen/choose 0 10)]
             (->EvidenceResult false {:value x :reason :not-negative}))
           :seed 20260910)
          structured-again
          (check/quick-check
           20
           (check-prop/for-all [x (check-gen/choose 0 10)]
             (->EvidenceResult false {:value x :reason :not-negative}))
           :seed 20260910)
          structured-pass
          (check/quick-check
           2
           (check-prop/for-all []
             (->EvidenceResult true {:diagnostic :not-returned-on-success}))
           :seed 20260911)
          single-dispatch
          (check/quick-check
           1
           (check-prop/for-all [x (check-gen/choose 0 1)]
             (single-dispatch-result {:value x}))
           :seed 20260912)
          unsupported
          (try
            (check/quick-check 20 (constantly true) :max-size 20)
            nil
            (catch Throwable error error))]
      (support/check!
       context "quick-check projects only truthful portable runner evidence"
       (and (:pass? passing)
            (= true (:result passing))
            (= 20 (:num-tests passing))
            (= 20260903 (:seed passing))
            (= :passed (get-in passing [:hegel/result :status]))
            (false? (:pass? failing))
            (= false (:result failing))
            (= 20260904 (:seed failing))
            (vector? (:fail failing))
            (= [0] (get-in failing [:shrunk :smallest]))
            (= :failed (get-in failing [:hegel/result :status]))
            (integer? (:seed generated-seed))
            (not (neg? (:seed generated-seed)))
            (false? (:pass? returned-throwable))
            (identical? returned-error (:result returned-throwable))
            (vector? (:fail returned-throwable))
            (= [0] (get-in returned-throwable [:shrunk :smallest]))
            (false? (:pass? thrown))
            (= "predicate exploded" (ex-message (:result thrown)))
            (= {:value 0} (ex-data (:result thrown)))
            (= "predicate exploded"
               (ex-message
                (get-in thrown
                        [:shrunk :result-data
                         :clojure.test.check.properties/error])))
            (= {:value 0}
               (ex-data
                (get-in thrown
                        [:shrunk :result-data
                         :clojure.test.check.properties/error])))
            (vector? (:fail thrown))
            (= [0] (get-in thrown [:shrunk :smallest]))
            (false? (:pass? structured))
            (= false (:result structured))
            (= :not-negative (get-in structured [:result-data :reason]))
            (= (first (:fail structured))
               (get-in structured [:result-data :value]))
            (= false (get-in structured [:shrunk :result]))
            (= {:value 0 :reason :not-negative}
               (get-in structured [:shrunk :result-data]))
            (= [0] (get-in structured [:shrunk :smallest]))
            (= (select-keys structured [:fail :result-data :shrunk])
               (select-keys structured-again [:fail :result-data :shrunk]))
            (:pass? structured-pass)
            (not (contains? structured-pass :result-data))
            (false? (:pass? single-dispatch))
            (= {:value 0} (get-in single-dispatch [:shrunk :result-data]))
            (= ::check/unsupported-option (:type (ex-data unsupported)))
            (= :max-size (:option (ex-data unsupported))))))))

(defn test-check-portable-programs [context]
  (let [report (transducer-smoke/qualify!)]
    (support/check!
     context
     "portable generated transducer programs agree across five execution paths"
     (transducer-smoke/passed? report))
    (support/check!
     context
     "the generated-program swarm finds and reproduces an indexed-transform defect"
     (transducer-smoke/control-detected? report))))

(defn- valid-ipv4? [value]
  (let [parts (str/split value #"\.")]
    (and (= 4 (count parts))
         (every? (fn [part]
                   (let [number (parse-long part)]
                     (and (some? number) (<= 0 number 255))))
                 parts))))

(defn- valid-ipv6? [value]
  (let [compressed? (str/includes? value "::")
        first-compression (str/index-of value "::")
        last-compression (str/last-index-of value "::")
        groups (remove empty? (str/split value #":"))]
    (and (not (str/includes? value ":::"))
         (= first-compression last-compression)
         (every? #(some? (re-matches #"[0-9a-f]{1,4}" %)) groups)
         (if compressed?
           (< (count groups) 8)
           (= 8 (count groups))))))

(defn primitive-generators [context]
  (doseq [[description min-value max-value]
          [["rejects fractional integer bounds" 1.5 1.5]
           ["rejects integral double integer bounds" 1.0 1.0]
           ["rejects ratio integer bounds" 3/2 3/2]
           ["rejects nil integer bounds" nil 0]
           ["rejects non-numeric integer bounds" :minimum 0]
           ["rejects integer bounds below int64" -9223372036854775809N 0]
           ["rejects integer bounds above int64" 0 9223372036854775808N]]]
    (let [error (try
                  (g/integer min-value max-value)
                  nil
                  (catch Throwable error error))]
      (support/check! context description
             (and (= {:type ::g/invalid-bounds
                      :min min-value
                      :max max-value}
                     (select-keys (ex-data error) [:type :min :max]))
                  (true? (:hegel/usage-error? (ex-data error)))))))
  (support/check! context "accepts in-range BigInt integer bounds"
         (g/generator? (g/integer 1N 1N)))
  (support/check! context "accepts exact signed int64 endpoints"
         (g/generator? (g/integer -9223372036854775808N
                                    9223372036854775807)))
  (let [error (try
                (g/integer 1 0)
                nil
                (catch Throwable error error))]
    (support/check! context "inverted integer bounds retain their message and abort classification"
           (and (= "integer generator minimum exceeds maximum"
                   (ex-message error))
                (= ::g/invalid-bounds (:type (ex-data error)))
                (true? (:hegel/usage-error? (ex-data error))))))
  (let [native-draw? (atom false)
        error (try
                (with-redefs [hffi/generate-integer!
                              (fn [& _]
                                (reset! native-draw? true)
                                0)]
                  (h/run-test!
                   {:test-cases 1 :seed 1 :database "" :verbosity :quiet}
                   (fn [_]
                     (h/draw! (g/integer 1.5 1.5)))))
                nil
                (catch Throwable error error))]
    (support/check! context "invalid integer bounds abort a property before a native draw"
           (and (= ::g/invalid-bounds (:type (ex-data error)))
                (true? (:hegel/usage-error? (ex-data error)))
                (false? @native-draw?))))
  (let [values (atom {:true [] :false [] :octets [] :doubles [] :bytes []
                      :empty-bytes [] :uuids [] :ipv4 [] :ipv6 []})
        result
        (h/run-test!
         {:test-cases 40
          :seed 20260722
          :database ""
          :verbosity :quiet}
         (fn [_]
           (let [true-value (h/draw! (g/boolean 1.0))
                 false-value (h/draw! (g/boolean 0.0))
                 octet-value (h/draw! (g/octet))
                 double-value (h/draw! (g/double 0.0 1.0))
                 bytes-value (h/draw! (g/bytes 8 8))
                 empty-bytes-value (h/draw! (g/bytes 0 0))
                 uuid-value (h/draw! (g/uuid 4))
                 ipv4-value (h/draw! (g/ipv4))
                 ipv6-value (h/draw! (g/ipv6))]
             (swap! values
                    (fn [seen]
                      (-> seen
                          (update :true conj true-value)
                          (update :false conj false-value)
                          (update :octets conj octet-value)
                          (update :doubles conj double-value)
                          (update :bytes conj bytes-value)
                          (update :empty-bytes conj empty-bytes-value)
                          (update :uuids conj uuid-value)
                          (update :ipv4 conj ipv4-value)
                          (update :ipv6 conj ipv6-value)))))))]
    (support/check! context "primitive generator run passes" (:passed? result))
    (support/check! context "probability endpoints force booleans"
           (and (seq (:true @values))
                (every? true? (:true @values))
                (every? false? (:false @values))))
    (support/check! context "bounded doubles stay in range"
           (every? #(<= 0.0 % 1.0) (:doubles @values)))
    (support/check! context "octets are unsigned-comparable integers"
           (and (seq (:octets @values))
                (every? #(and (integer? %) (<= 0 % 255))
                        (:octets @values))))
    (support/check! context "fixed-size bytes are copied into jolt byte arrays"
           (and (every? (fn [data]
                          (and (= 8 (alength data))
                               (every? #(<= -128 % 127) (seq data))
                               (every? #(<= 0 (bit-and % 0xff) 255)
                                       (seq data))))
                        (:bytes @values))
                (seq (:empty-bytes @values))
                (every? #(and (some? %) (zero? (alength %))) (:empty-bytes @values))))
    (support/check! context "versioned UUIDs use canonical RFC 4122 text"
           (every? (fn [value]
                     (and (some? (re-matches
                                  #"[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"
                                  value))
                          (= value (str (java.util.UUID/fromString value)))))
                   (:uuids @values)))
    (support/check! context "UUID formatting is portable across byte representations"
           (let [expected "00010203-0405-0607-0809-0a0bffa5807f"
                 formatted (fn [data]
                             (with-redefs [hffi/generate-uuid!
                                           (fn [& _] data)]
                               ((g/uuid) {:context nil :handle nil})))]
             (and (= expected
                     (formatted (byte-array [0 1 2 3 4 5 6 7
                                             8 9 10 11 -1 -91 -128 127])))
                  (= expected
                     (formatted [0 1 2 3 4 5 6 7
                                 8 9 10 11 255 165 128 127])))))
    (support/check! context "IPv4 draws use valid dotted-quad text"
           (every? valid-ipv4? (:ipv4 @values)))
    (support/check! context "IPv6 draws use valid canonical colon-hex text"
           (every? valid-ipv6? (:ipv6 @values)))
    (let [formatted
          (fn [data]
            (with-redefs [hffi/generate-ipv6! (fn [& _] (byte-array data))]
              ((g/ipv6) {:context nil :handle nil})))
          formatted-vector
          (fn [data]
            (with-redefs [hffi/generate-ipv6! (fn [& _] (vec data))]
              ((g/ipv6) {:context nil :handle nil})))]
      (support/check! context "IPv6 formatting compresses the longest zero run"
             (and (= "2001:db8::1"
                     (formatted [0x20 0x01 0x0d 0xb8 0 0 0 0
                                 0 0 0 0 0 0 0 1]))
                  (= "::" (formatted (repeat 16 0)))
                  (= "2001:db8::1"
                     (formatted-vector [0x20 0x01 0x0d 0xb8 0 0 0 0
                                        0 0 0 0 0 0 0 1]))
                  (= "::" (formatted-vector (repeat 16 0)))
                  (= "ffff::" (formatted (concat [-1 -1] (repeat 14 0))))
                  (= "ffff::"
                     (formatted-vector (concat [255 255]
                                               (repeat 14 0)))))))))

(defn temporal-generators [context]
  (let [fixed-date {:year 2024 :month 2 :day 29}
        fixed-time {:hour 14 :minute 30 :second 15 :microsecond 123456}
        fixed-datetime {:date fixed-date :time fixed-time}
        minimum-date {:year 1 :month 1 :day 1}
        maximum-date {:year 9999 :month 12 :day 31}
        minimum-time {:hour 0 :minute 0 :second 0 :microsecond 0}
        maximum-time {:hour 23 :minute 59 :second 59 :microsecond 999999}
        minimum-datetime {:date minimum-date :time minimum-time}
        maximum-datetime {:date maximum-date :time maximum-time}
        values (atom {:dates [] :times [] :datetimes []
                      :fixed-dates [] :fixed-times [] :fixed-datetimes []
                      :minimum-dates [] :maximum-dates []
                      :minimum-times [] :maximum-times []
                      :minimum-datetimes [] :maximum-datetimes []})
        result
        (h/run-test!
         {:test-cases 30
          :seed 20260723
          :database ""
          :verbosity :quiet}
         (fn [_]
           (let [date-value (h/draw! (g/date))
                 time-value (h/draw! (g/time))
                 datetime-value (h/draw! (g/datetime))
                 fixed-date-value (h/draw! (g/date fixed-date fixed-date))
                 fixed-time-value (h/draw! (g/time fixed-time fixed-time))
                 fixed-datetime-value
                 (h/draw! (g/datetime fixed-datetime fixed-datetime))
                 minimum-date-value
                 (h/draw! (g/date minimum-date minimum-date))
                 maximum-date-value
                 (h/draw! (g/date maximum-date maximum-date))
                 minimum-time-value
                 (h/draw! (g/time minimum-time minimum-time))
                 maximum-time-value
                 (h/draw! (g/time maximum-time maximum-time))
                 minimum-datetime-value
                 (h/draw! (g/datetime minimum-datetime minimum-datetime))
                 maximum-datetime-value
                 (h/draw! (g/datetime maximum-datetime maximum-datetime))]
             (swap! values
                    (fn [seen]
                      (-> seen
                          (update :dates conj date-value)
                          (update :times conj time-value)
                          (update :datetimes conj datetime-value)
                          (update :fixed-dates conj fixed-date-value)
                          (update :fixed-times conj fixed-time-value)
                          (update :fixed-datetimes conj
                                  fixed-datetime-value)
                          (update :minimum-dates conj minimum-date-value)
                          (update :maximum-dates conj maximum-date-value)
                          (update :minimum-times conj minimum-time-value)
                          (update :maximum-times conj maximum-time-value)
                          (update :minimum-datetimes conj
                                  minimum-datetime-value)
                          (update :maximum-datetimes conj
                                  maximum-datetime-value)))))))]
    (support/check! context "temporal generator run passes through direct aggregate bindings"
           (:passed? result))
    (support/check! context "date draws use conventional ISO 8601 text"
           (and (seq (:dates @values))
                (every? #(some? (re-matches #"[0-9]{4}-[0-9]{2}-[0-9]{2}" %))
                        (:dates @values))))
    (support/check! context "time draws use ISO 8601 text with optional microseconds"
           (every? #(some? (re-matches
                            #"[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]{6})?" %))
                   (:times @values)))
    (support/check! context "datetime draws combine the date and time layouts"
           (every? #(some? (re-matches
                            #"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]{6})?"
                            %))
                   (:datetimes @values)))
    (support/check! context "fixed leap-day bounds round-trip through hegel_date_t"
           (every? #{"2024-02-29"} (:fixed-dates @values)))
    (support/check! context "fixed microsecond bounds round-trip through hegel_time_t"
           (every? #{"14:30:15.123456"} (:fixed-times @values)))
    (support/check! context "fixed nested bounds round-trip through hegel_datetime_t"
           (every? #{"2024-02-29T14:30:15.123456"}
                   (:fixed-datetimes @values)))
    (support/check! context "minimum temporal bounds round-trip through aggregate layouts"
           (and (every? #{"0001-01-01"} (:minimum-dates @values))
                (every? #{"00:00:00"} (:minimum-times @values))
                (every? #{"0001-01-01T00:00:00"}
                        (:minimum-datetimes @values))))
    (support/check! context "maximum temporal bounds round-trip through aggregate layouts"
           (and (every? #{"9999-12-31"} (:maximum-dates @values))
                (every? #{"23:59:59.999999"} (:maximum-times @values))
                (every? #{"9999-12-31T23:59:59.999999"}
                        (:maximum-datetimes @values))))
    (support/check! context "invalid calendar bounds fail before entering native code"
           (try
             (g/date {:min {:year 2023 :month 2 :day 29}})
             false
             (catch Throwable _ true))))
  (let [clock {:hour 0 :minute 0 :second 0 :microsecond 0}
        leap {:year 2024 :month 2 :day 29}
        march {:year 2024 :month 3 :day 1}
        date (g/date {:min {:year 2024 :month 2 :day 28} :max march
                      :weekdays #{:thursday :friday} :months [2]})
        time (g/time {:min (assoc clock :microsecond 999)
                      :max (assoc clock :microsecond 1001) :precision :milliseconds})
        last-tick {:hour 23 :minute 59 :second 59 :microsecond 999999}
        datetime (g/datetime {:min {:date leap :time last-tick} :max {:date march :time clock}
                              :precision :hours})
        nano (assoc (dissoc clock :microsecond) :nanosecond 123456789)
        nanos (g/time {:min nano :max nano :precision :nanoseconds})
        values (h/sample 1 (g/tuple date time datetime nanos))]
    (support/check! context "weekday and month filters intersect; precision selects ticks inside inclusive bounds"
                    (= [["2024-02-29" "00:00:00.001000" "2024-03-01T00:00:00" "00:00:00.123456789"]] values))
    (doseq [constructor [#(g/date {:min leap :max leap :weekdays [:friday]})
                         #(g/date {:months []}) #(g/date {:weekdays [:unknown]})
                         #(g/time {:min (assoc clock :microsecond 1) :max (assoc clock :microsecond 999)
                                   :precision :milliseconds})
                         #(g/datetime {:precision :unknown})]]
      (support/check! context "impossible filters and precision bounds fail at construction"
                      (try (constructor) false
                           (catch Throwable error
                             (= :hegel.generator/invalid-option (:type (ex-data error))))))))
  (let [before {:second -2 :nanosecond 500000123}
        last-nano {:second -1 :nanosecond 999999999}
        epoch {:second 0 :nanosecond 0}
        next-nano {:second 0 :nanosecond 1}]
    (support/check! context "timestamp keeps pre-epoch nanoseconds and rounds inward across the epoch"
                    (= [[before epoch]]
                       (h/sample 1 (g/tuple (g/timestamp {:min before :max before :precision :nanoseconds})
                                            (g/timestamp last-nano next-nano)))))
    (doseq [options [{:min before :max before}
                     {:min last-nano :max before}
                     {:min {:second 0 :nanosecond -1}}
                     {:min {:second -9223372036854775808N :nanosecond 0}}
                     {:precision :unknown}]]
      (support/check! context "timestamp rejects invalid bounds or an empty precision grid before drawing"
                      (try (g/timestamp options) false
                           (catch Throwable error
                             (= :hegel.generator/invalid-option (:type (ex-data error))))))))
  (let [center {:second 946684800 :nanosecond 0}
        instants (g/timestamp {:min (update center :second - 12)
                               :max (update center :second + 13)
                               :precision :seconds})
        result (h/run-test! {:seed 4488 :test-cases 30 :database "" :verbosity :quiet}
                            (fn [_]
                              (throw (ex-info "Timestamp control"
                                              {:hegel/origin "timestamp/shrink"
                                               :input (h/draw! instants)}))))]
    (support/check! context "timestamp shrinks to 2000-01-01 UTC and retains its confirmed instant"
                    (= [{:origin "timestamp/shrink" :input center}]
                       (report/failure-fixtures result))))
  (let [minimum {:year 2024 :month 2 :day 28}
        maximum {:year 2024 :month 3 :day 2}
        final-dates (atom [])
        result
        (h/run-test!
         {:test-cases 50
          :seed 20260724
          :database ""
          :report-multiple-failures? false
          :verbosity :quiet}
         (fn [_]
           (let [value (h/draw! (g/date minimum maximum))]
             (when (h/final?)
               (swap! final-dates conj value))
             (when (not (neg? (compare value "2024-02-29")))
               (throw
                (ex-info "date threshold violated"
                         {:hegel/origin "hegel.test-runner:date-threshold"
                          :date value}))))))
        failure (first (:failures result))]
    (support/check! context "date failures shrink through direct aggregate bindings"
           (not (:passed? result)))
    (support/check! context "date shrinking finds and replays the minimal leap-day failure"
           (= "2024-02-29" (last @final-dates)))
    (support/check! context "the temporal counterexample is reproduced, not flaky"
           (and (:reproduced? failure) (false? (:flaky? result))))))

(defn temporal-precision-contract [context]
  (let [result (t/run-tests 'hegel.temporal-test)]
    (support/check! context "temporal precision contract suite"
                    (zero? (+ (:fail result) (:error result))))))

(defn generator-cleanup-contract [context]
  (let [result (t/run-tests 'hegel.generator-cleanup-test)]
    (support/check! context "generator cleanup exception precedence suite"
                    (zero? (+ (:fail result) (:error result))))))

(defn sequence-generators-contract [context]
  (let [result (t/run-tests 'hegel.sequence-generators-test)]
    (support/check! context "sequence generator contract suite"
                    (zero? (+ (:fail result) (:error result))))))

(defn big-integer-contract [context]
  (let [result (t/run-tests 'hegel.signed-bytes-test
                            'hegel.big-integer-ffi-test
                            'hegel.big-integer-test)]
    (support/check! context "arbitrary-width integer contract suite"
                    (zero? (+ (:fail result) (:error result))))))

(defn float32-contract [context]
  (let [result (t/run-tests 'hegel.float32-test)]
    (support/check! context "native float32 contract suite"
                    (zero? (+ (:fail result) (:error result))))))

(defn string-generators [context]
  (let [text-gen (g/string {:min-size 2 :max-size 5
                            :alphabet "ab😀"})
        nul-gen (g/string {:min-size 1 :max-size 1 :alphabet "\u0000"})
        character-gen
        (g/character {:codec :ascii
                      :min-codepoint 97
                      :max-codepoint 122
                      :exclude-characters "aeiou"})
        strict-regex-gen (g/regex-str "[A-Z]{2}-[0-9]{4}")
        loose-regex-gen (g/regex-str "[A-Z]{2}" {:full-match? false})
        email-gen (g/email)
        url-gen (g/url-str)
        domain-gen (g/domain {:max-length 30})
        values (atom [])
        result
        (h/run-test!
         {:test-cases 50
          :seed 20260725
          :database ""
          :verbosity :quiet}
         (fn [_]
           (swap! values conj
                  {:text (h/draw! text-gen)
                   :nul (h/draw! nul-gen)
                   :character (h/draw! character-gen)
                   :strict (h/draw! strict-regex-gen)
                   :loose (h/draw! loose-regex-gen)
                   :email (h/draw! email-gen)
                   :url (h/draw! url-gen)
                   :domain (h/draw! domain-gen)})))]
    (support/check! context "string and format generators run through owned native handles"
           (:passed? result))
    (support/check! context "text sizes count Unicode code points"
           (every? #(<= 2 (support/codepoint-count (:text %)) 5) @values))
    (support/check! context "length-delimited UTF-8 preserves an embedded NUL"
           (every? #(= "\u0000" (:nul %)) @values))
    (support/check! context "character filters reach the native text generator"
           (every? #(some? (re-matches #"[b-df-hj-np-tv-z]"
                                       (:character %)))
                   @values))
    (support/check! context "regex generation defaults to full matching"
           (every? #(some? (re-matches #"[A-Z]{2}-[0-9]{4}" (:strict %)))
                   @values))
    (support/check! context "non-full regex generation always contains a match"
           (every? #(some? (re-find #"[A-Z]{2}" (:loose %))) @values))
    (support/check! context "email, URL, and bounded domain generators produce their formats"
           (every?
            (fn [{:keys [email url domain]}]
              (and (str/includes? email "@")
                   (or (str/starts-with? url "http://")
                       (str/starts-with? url "https://"))
                   (not (empty? domain))
                   (<= (count domain) 30)))
            @values)))
  (support/check! context "alphabet cannot be combined with character filters"
         (support/throws? #(g/string {:alphabet "abc" :codec :ascii})))
  (let [error (try
                (g/string {:alphabet (vec "abc")})
                nil
                (catch Throwable error
                  error))]
    (support/check! context "alphabet rejects character collections with a useful message"
           (and (= "string alphabet must be a string" (ex-message error))
                (= ::g/invalid-option (:type (ex-data error))))))
  (support/check! context "invalid regexes fail when the generator is constructed"
         (support/throws? #(g/regex-str "(")))
  (support/check! context "unknown codecs fail when the generator is constructed"
         (support/throws? #(g/string {:codec :not-a-codec})))
  (support/check! context "domain length is validated before native construction"
         (and (support/throws? #(g/domain {:max-length 3}))
              (support/throws? #(g/domain {:max-length 256})))))

(defn- unique-vector-run [wrap fail?]
  ;; Equal list and vector wrappers exercise the linear and indexed paths
  ;; with the same native draw structure, including duplicate candidates.
  (let [draws (atom [])
        gen (g/vector {:min-size 3 :max-size 20 :unique? true} (g/fmap wrap (g/integer 0 31)))
        result (h/run-test! {:database "" :seed 47 :test-cases 4 :verbosity :quiet}
                 (fn [_]
                   (let [xs (mapv first (h/draw! gen))]
                     (swap! draws conj xs)
                     (when (and fail? (>= (count xs) 4))
                       (throw (ex-info "four entries" {:hegel/origin "unique/four" :input xs}))))))]
    [@draws result]))

(defn collection-combinators [context]
  (doseq [fail? [false true]]
    (let [[linear reference] (unique-vector-run list fail?)
          [indexed result] (unique-vector-run vector fail?)
          failure (first (:failures result))]
      (support/check! context "unique indexing preserves accepted order, rejection, shrinking and replay"
                      (and (seq indexed) (= linear indexed)
                           (every? #(= (count %) (count (set %))) indexed)
                           (= (:invalid-test-cases reference) (:invalid-test-cases result))
                           (if fail?
                             (and (:reproduced? failure)
                                  (= (:reproduction-blob failure)
                                     (:reproduction-blob (first (:failures reference)))))
                             (:passed? result))))))
  (doseq [make-generator [(fn [keys] (g/sorted-set {:size 3} keys))
                          (fn [keys] (g/sorted-map {:size 3} keys (g/just :v)))]]
    (let [opts {:seed 7 :test-cases 15 :verbosity :quiet :database ""}
          sizes (atom #{})
          generator (make-generator (g/sampled-from [1 1.0 2 3]))
          result (h/run-test! opts
                   (fn [_]
                     (swap! sizes conj (count (h/draw! generator)))
                     (throw (ex-info "exercise shrinking and replay"
                                     {:hegel/origin "sorted-cardinality"}))))]
      (support/check! context "sorted collection cardinality survives shrinking and replay"
                      (and (= #{3} @sizes) (true? (:reproduced? (first (:failures result))))))
      (let [impossible (make-generator (g/sampled-from [1 1.0 2]))
            returned (atom false)
            error (try (h/run-test! opts (fn [_] (h/draw! impossible) (reset! returned true)))
                       nil
                       (catch Throwable e e))]
        (support/check! context "comparator-equivalent keys cannot fill an impossible size"
                        (and (not @returned) (= ::h/run-error (:type (ex-data error))))))))
  (let [dependent
        (g/bind
         (fn [size]
           (g/tuple (g/vector {:size size} (g/integer 0 9))
                    (g/vector {:size size} (g/boolean))))
         (g/integer 1 5))
        values (atom [])
        result
        (h/run-test!
         {:test-cases 40
          :seed 20260726
          :database ""
          :verbosity :quiet}
         (fn [_]
           (g/let [drawn (g/integer 1 5)
                   dependent-value (+ drawn 2)
                   ordinary-fn identity]
             (swap!
              values conj
              {:dependent [drawn dependent-value]
               :ordinary-fn? (fn? ordinary-fn)
               :mapped (h/draw! (g/fmap #(* 2 %) (g/integer 0 20)))
               :bound (h/draw! dependent)
               :filtered (h/draw! (g/filter even? (g/integer 0 100)))
               :sampled (h/draw! (g/sampled-from [:a :b :c]))
               :chosen (h/draw! (g/one-of [(g/just :left)
                                            (g/just :right)]))
               :optional (h/draw! (g/optional (g/just 1)))
               :chunks (h/draw! (g/chunkings [0 1 2 3 4 5]))
               :empty-chunks (h/draw! (g/chunkings []))
               :single-chunks (h/draw! (g/chunkings [7]))
               :vector (h/draw! (g/vector {:min-size 3 :max-size 5
                                            :unique? true}
                                           (g/integer 0 20)))
               :list (h/draw! (g/list {:size 3} (g/boolean)))
               :set (h/draw! (g/set {:min-size 2 :max-size 4}
                                     (g/integer 0 20)))
               :sorted-set (h/draw! (g/sorted-set {:size 3}
                                                   (g/integer 0 20)))
               :map (h/draw! (g/map {:min-size 2 :max-size 4}
                                     (g/integer 0 20) (g/boolean)))
               :sorted-map (h/draw! (g/sorted-map {:size 2}
                                                   (g/integer 0 20)
                                                   (g/boolean)))
               :tuple (h/draw! (g/tuple (g/boolean) (g/integer 0 9)))
               :hmap (h/draw! (g/hmap {:name (g/just "Ada")
                                       :age (g/integer 0 100)}))}))))]
    (support/check! context "collection and composition generators pass together"
           (:passed? result))
    (support/check! context "g/let draws tagged generators and keeps dependent values ordinary"
           (every? (fn [{:keys [dependent ordinary-fn?]}]
                     (and (= (+ (first dependent) 2) (second dependent))
                          ordinary-fn?))
                   @values))
    (support/check! context "fmap, filter, sampled-from, and one-of preserve their contracts"
           (every? (fn [{:keys [mapped filtered sampled chosen]}]
                     (and (even? mapped)
                          (even? filtered)
                          (contains? #{:a :b :c} sampled)
                          (contains? #{:left :right} chosen)))
                   @values))
    (support/check! context "bind supports dependent fixed-size collection draws"
           (every? (fn [{:keys [bound]}]
                     (and (<= 1 (count (first bound)) 5)
                          (= (count (first bound))
                             (count (second bound)))))
                   @values))
    (support/check! context "chunkings preserve payloads with nonempty chunks"
           (every?
            (fn [{:keys [chunks empty-chunks single-chunks]}]
              (and (vector? chunks)
                   (every? #(and (vector? %) (pos? (count %))) chunks)
                   (= [0 1 2 3 4 5] (vec (mapcat identity chunks)))
                   (= [] empty-chunks)
                   (= [[7]] single-chunks)))
            @values))
    (support/check! context "vector, list, set, and map shapes and bounds are enforced"
           (every?
            (fn [{:keys [vector list set map]}]
              (and (vector? vector)
                   (<= 3 (count vector) 5)
                   (= (count vector) (count (distinct vector)))
                   (list? list) (= 3 (count list))
                   (set? set) (<= 2 (count set) 4)
                   (map? map) (<= 2 (count map) 4)))
            @values))
    (support/check! context "sorted collections, tuples, hmaps, and optional values work"
           (every?
            (fn [{:keys [sorted-set sorted-map tuple hmap optional]}]
              (and (sorted? sorted-set) (set? sorted-set)
                   (sorted? sorted-map) (map? sorted-map)
                   (= 2 (count tuple))
                   (= "Ada" (:name hmap))
                   (<= 0 (:age hmap) 100)
                   (contains? #{nil 1} optional)))
            @values)))
  (support/check! context "empty sampled-from and one-of inputs are rejected"
         (and (support/throws? #(g/sampled-from []))
              (support/throws? #(g/one-of []))))
  (let [capture (fn [call]
                  (try
                    (call)
                    nil
                    (catch Throwable error error)))
        one-of-error (capture #(g/one-of [(g/just :ok) :invalid :later]))
        tuple-error (capture #(g/tuple (g/just :ok) :invalid :later))]
    (support/check! context "collection combinators validate generators eagerly in order"
           (and (= {:type ::g/invalid-option
                    :operation "one-of"
                    :value :invalid}
                   (select-keys (ex-data one-of-error)
                                [:type :operation :value]))
                (= {:type ::g/invalid-option
                    :operation "tuple"
                    :value :invalid}
                   (select-keys (ex-data tuple-error)
                                [:type :operation :value]))
                (= "one-of requires a generator" (ex-message one-of-error))
                (= "tuple requires a generator" (ex-message tuple-error)))))
  (support/check! context "inverted collection bounds are rejected"
         (support/throws? #(g/vector {:min-size 3 :max-size 2} (g/boolean)))))

(defn- minimal-value [origin generator interesting?]
  (let [final-values (atom [])
        result
        (h/run-test!
         {:test-cases 300
          :seed 1
          :database ""
          :report-multiple-failures? false
          :verbosity :quiet}
         (fn [_]
           (let [value (h/draw! generator)]
             (when (h/final?)
               (swap! final-values conj value))
             (when (interesting? value)
               (throw
                (ex-info "shrink-quality predicate matched"
                         {:hegel/origin origin
                          :value value}))))))]
    {:result result
     :value (last @final-values)
     :failure (first (:failures result))}))

(defn combinator-shrink-quality [context]
  (let [string-case
        (minimal-value "hegel.test-runner:string-length"
                       (g/string)
                       #(>= (support/codepoint-count %) 10))
        vector-case
        (minimal-value "hegel.test-runner:vector-containment"
                       (g/vector (g/integer 0 100))
                       #(some #{42} %))
        bind-case
        (minimal-value
         "hegel.test-runner:bind-trues"
         (g/bind (fn [size]
                   (g/vector {:size size} (g/boolean)))
                 (g/integer 0 20))
         #(>= (count (clojure.core/filter true? %)) 3))
        set-case
        (minimal-value "hegel.test-runner:set-size"
                       (g/set (g/integer))
                       #(>= (count %) 3))
        one-of-case
        (minimal-value
         "hegel.test-runner:one-of"
         (g/one-of
          [(g/fmap (fn [value] [:boolean value]) (g/boolean))
           (g/fmap (fn [value] [:integer value]) (g/integer -100 100))])
         (fn [[kind value]]
           (if (= kind :boolean) value (not (zero? value)))))]
    (support/check! context "text shrinking matches Hegel's ten-zero minimum"
           (= "0000000000" (:value string-case)))
    (support/check! context "collection shrinking keeps only the required contained value"
           (= [42] (:value vector-case)))
    (support/check! context "flat-map shrinking minimizes both dependent sides"
           (= [true true true] (:value bind-case)))
    (support/check! context "set shrinking finds one of Hegel's canonical adjacent triples"
           (contains? #{#{0 1 2} #{-1 0 1}} (:value set-case)))
    (support/check! context "one-of shrinking prefers the simpler failing branch"
           (= [:boolean true] (:value one-of-case)))
    (support/check! context "all cross-binding shrink cases reproduce without flakiness"
           (every? (fn [{:keys [result failure]}]
                     (and (not (:passed? result))
                          (:reproduced? failure)
                          (false? (:flaky? result))))
                   [string-case vector-case bind-case set-case one-of-case]))))

(defn- recursive-tree-generator
  ([]
   (recursive-tree-generator {}))
  ([opts]
   (g/recursive
    opts
    (g/fmap (fn [value] [:leaf value]) (g/integer 0 20))
    (fn [subtree]
      ;; Reusing the same subtree generator is the public contract: every
      ;; draw advances the shared recursion scope at the appropriate depth.
      (g/fmap (fn [[left right]] [:branch left right])
              (g/tuple subtree subtree))))))

(defn- tree-height [tree]
  (if (= :leaf (first tree))
    0
    (inc (max (tree-height (second tree))
              (tree-height (nth tree 2))))))

(defn- tree-leaf-count [tree]
  (if (= :leaf (first tree))
    1
    (+ (tree-leaf-count (second tree))
       (tree-leaf-count (nth tree 2)))))

(defn- tree-has-odd-leaf-pair? [tree]
  (and (= :branch (first tree))
       (let [left (second tree)
             right (nth tree 2)]
         (or (and (= :leaf (first left))
                  (= :leaf (first right))
                  (odd? (second left))
                  (odd? (second right)))
             (tree-has-odd-leaf-pair? left)
             (tree-has-odd-leaf-pair? right)))))

(defn recursive-generators [context]
  (support/check! context "recursive construction rejects invalid options and declarations"
         (and (support/throws? #(g/recursive [] (g/just :leaf) identity))
              (support/throws? #(g/recursive {:max-depth -1}
                                     (g/just :leaf) identity))
              (support/throws? #(g/recursive {:max-leaves (inc hffi/no-max-size)}
                                     (g/just :leaf) identity))
              (support/throws? #(g/recursive {:unknown true}
                                     (g/just :leaf) identity))
              (support/throws? #(g/recursive :not-a-generator identity))
              (support/throws? #(g/recursive (g/just :leaf) :not-a-function))))
  (let [values (atom [])
        recursion-counts (atom {:new 0 :free 0})
        new-recursion! hffi/new-recursion!
        recursion-free! hffi/recursion-free!
        result
        (with-redefs
         [hffi/new-recursion!
          (fn [& args]
            (swap! recursion-counts update :new inc)
            (apply new-recursion! args))
          hffi/recursion-free!
          (fn [& args]
            (swap! recursion-counts update :free inc)
            (apply recursion-free! args))]
         (h/run-test!
          {:test-cases 120
           :seed 20260828
           :database ""
           :verbosity :quiet}
          (fn [_]
            (swap! values conj
                   (h/draw!
                    (recursive-tree-generator
                     {:max-depth 3 :max-leaves 6}))))))]
    (support/check! context "recursive generation respects depth and leaf bounds"
           (and (:passed? result)
                (seq @values)
                (every? #(<= (tree-height %) 3) @values)
                (every? #(<= (tree-leaf-count %) 6) @values)))
    (support/check! context "recursive generation produces nested branches"
           (some #(>= (tree-height %) 2) @values))
    (support/check! context "real recursive scopes are freed exactly once"
           (and (pos? (:new @recursion-counts))
                (= (:new @recursion-counts)
                   (:free @recursion-counts)))))
  (let [{:keys [result value failure]}
        (minimal-value
         "hegel.test-runner:recursive-hoist"
         (recursive-tree-generator {:max-depth 3 :max-leaves 8})
         tree-has-odd-leaf-pair?)]
    (support/check! context "recursive shrinking hoists a deep witness to the root"
           (= [:branch [:leaf 1] [:leaf 1]] value))
    (support/check! context "recursive shrinking reproduces without flakiness"
           (and (not (:passed? result))
                (:reproduced? failure)
                (false? (:flaky? result))))))

(defn recursive-retry-protocol [context]
  (let [events (atom [])
        branch-decisions (atom [true false false])
        leaf-results (atom [:retry :ok])
        generator
        (g/recursive
         {:max-depth 2 :max-leaves 1}
         (g/just :leaf)
         (fn [subtree]
           (g/fmap (fn [child] [:branch child]) subtree)))
        value
        (with-redefs
         [hffi/new-recursion!
          (fn [_ _ max-depth max-leaves]
            (swap! events conj [:new max-depth max-leaves])
            :recursion)
          hffi/start-span!
          (fn [_ _ label] (swap! events conj [:start label]))
          hffi/stop-span!
          (fn [& _] (swap! events conj [:stop]))
          hffi/recursion-branch!
          (fn [_ _ _ depth]
            (let [decision (first @branch-decisions)]
              (swap! branch-decisions subvec 1)
              (swap! events conj [:branch depth decision])
              decision))
          hffi/recursion-leaf!
          (fn [& _]
            (let [result (first @leaf-results)]
              (swap! leaf-results subvec 1)
              (swap! events conj [:leaf result])
              result))
          hffi/recursion-retry!
          (fn [& _] (swap! events conj [:retry]))
          hffi/recursion-finish!
          (fn [& _]
            (swap! events conj [:finish :ok])
            :ok)
          hffi/recursion-free!
          (fn [& _] (swap! events conj [:free]))]
         (generator {:context :context :handle :test-case}))
        retry-index (.indexOf @events [:retry])
        first-stop-index (.indexOf @events [:stop])]
    (support/check! context "leaf-budget retry unwinds to the recursive root"
           (and (= :leaf value)
                (pos? retry-index)
                (or (= -1 first-stop-index)
                    (> first-stop-index retry-index))))
    (support/check! context "leaf-budget retry preserves nested recursive span order"
           (= [[:new 2 1]
               [:start (:hegel.generator/label (meta generator))]
               [:branch 0 true]
               [:start (:hegel.generator/label (meta (g/fmap identity (g/composite-fn identity))))]
               [:start (:hegel.generator/label (meta generator))]
               [:branch 1 false]
               [:leaf :retry]
               [:retry]
               [:start (:hegel.generator/label (meta generator))]
               [:branch 0 false]
               [:leaf :ok]
               [:finish :ok]
               [:stop]
               [:free]]
              @events)))
  (let [events (atom [])
        finish-results (atom [:retry :ok])
        generator (g/recursive (g/just :leaf) identity)
        value
        (with-redefs
         [hffi/new-recursion! (fn [& _] :recursion)
          hffi/start-span! (fn [& _] (swap! events conj :start))
          hffi/stop-span! (fn [& _] (swap! events conj :stop))
          hffi/recursion-branch! (fn [& _] false)
          hffi/recursion-leaf! (fn [& _] :ok)
          hffi/recursion-retry! (fn [& _] (swap! events conj :retry))
          hffi/recursion-finish!
          (fn [& _]
            (let [result (first @finish-results)]
              (swap! finish-results subvec 1)
              (swap! events conj result)
              result))
          hffi/recursion-free! (fn [& _] (swap! events conj :free))]
         (generator {:context :context :handle :test-case}))]
    (support/check! context "finish retry restarts directly without recursion-retry"
           (and (= :leaf value)
                (= [:start :retry :start :ok :stop :free] @events))))
  (let [render-events (atom [])
        leaf-results (atom [:retry :ok])
        retry-count (atom 0)
        generator (g/recursive (g/just :leaf) identity)
        value
        (with-redefs
         [hffi/new-recursion! (fn [& _] :recursion)
          hffi/start-span! (fn [& _] nil)
          hffi/stop-span! (fn [& _] nil)
          hffi/recursion-branch! (fn [& _] false)
          hffi/recursion-leaf!
          (fn [& _]
            (let [result (first @leaf-results)]
              (swap! leaf-results subvec 1)
              result))
          hffi/recursion-retry! (fn [& _] (swap! retry-count inc))
          hffi/recursion-finish! (fn [& _] :ok)
          hffi/recursion-free! (fn [& _] nil)
          render/begin-attempt! (fn [_] (swap! render-events conj :begin))
          render/commit-attempt! (fn [_] (swap! render-events conj :commit))
          render/abort-attempt! (fn [_] (swap! render-events conj :abort))]
         (generator {:context :context :handle :test-case :render :render-state}))]
    (support/check! context "leaf-budget retry aborts its render region before retry and commits the accepted attempt"
           (and (= :leaf value)
                (= 1 @retry-count)
                (= [:begin :abort :begin :commit] @render-events))))
  (let [render-events (atom [])
        finish-results (atom [:retry :ok])
        retry-count (atom 0)
        generator (g/recursive (g/just :leaf) identity)
        value
        (with-redefs
         [hffi/new-recursion! (fn [& _] :recursion)
          hffi/start-span! (fn [& _] nil)
          hffi/stop-span! (fn [& _] nil)
          hffi/recursion-branch! (fn [& _] false)
          hffi/recursion-leaf! (fn [& _] :ok)
          hffi/recursion-retry! (fn [& _] (swap! retry-count inc))
          hffi/recursion-finish!
          (fn [& _]
            (let [result (first @finish-results)]
              (swap! finish-results subvec 1)
              result))
          hffi/recursion-free! (fn [& _] nil)
          render/begin-attempt! (fn [_] (swap! render-events conj :begin))
          render/commit-attempt! (fn [_] (swap! render-events conj :commit))
          render/abort-attempt! (fn [_] (swap! render-events conj :abort))]
         (generator {:context :context :handle :test-case :render :render-state}))]
    (support/check! context "finish retry aborts its render region without recursion-retry and commits the accepted attempt"
           (and (= :leaf value)
                (zero? @retry-count)
                (= [:begin :abort :begin :commit] @render-events))))
  (let [events (atom [])
        generator (g/recursive (g/just :leaf) (fn [_] :not-a-generator))]
    (support/check! context "recursive user errors close their span and free their scope"
           (and
            (with-redefs
             [hffi/new-recursion! (fn [& _] :recursion)
              hffi/start-span! (fn [& _] (swap! events conj :start))
              hffi/stop-span! (fn [& _] (swap! events conj :stop))
              hffi/recursion-branch! (fn [& _] true)
              hffi/recursion-free! (fn [& _] (swap! events conj :free))]
             (support/throws? #(generator {:context :context :handle :test-case})))
            (= [:start :stop :free] @events)))))

(defn grammar-contract [context]
  (let [result (t/run-tests 'hegel.grammar-test)]
    (support/check! context "Clojure grammar compilation and native shrinking"
                    (zero? (+ (:fail result) (:error result))))))
