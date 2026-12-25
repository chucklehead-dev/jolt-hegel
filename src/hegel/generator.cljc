(ns hegel.generator
  "Composable generators backed by libhegel draws and shrinker spans."
  (:refer-clojure :exclude [boolean bytes double filter integer let list map set
                            sorted-map sorted-set string time uuid vector])
  #?(:cljs (:require-macros [hegel.generator]))
  (:require [clojure.string :as str]
            [hegel.core :as h]
            [hegel.ffi :as hffi]
            [hegel.host :as host]
            [hegel.grammar :as grammar]
            [hegel.internal.binary32 :as binary32]
            [hegel.internal.draw-attempt :as attempt]
            [hegel.temporal :as temporal]
            [hegel.validation :as validation]))

(def ^:private min-int64 -9223372036854775808N)
(def ^:private max-int64 9223372036854775807)
(def ^:private max-double 1.7976931348623157E308)
(def ^:private min-positive-double 4.9406564584124654E-324)

(defn- invalid-option [message data]
  (validation/usage-error! ::invalid-option message data))

(defn- options! [label allowed opts]
  (validation/reject-unknown-keys! ::invalid-option label allowed opts))

(defn- uint64! [option value]
  (when-not (and (integer? value) (<= 0 value hffi/no-max-size))
    (invalid-option (str (name option) " must fit uint64") {option value}))
  value)

(defn- float-bound! [option value]
  (when-not (number? value)
    (invalid-option (str (name option) " must be numeric") {option value}))
  (clojure.core/let [value (clojure.core/double value)]
    (when (or (not (<= value ##Inf))
              (not (>= value ##-Inf)))
      (invalid-option (str (name option) " cannot be NaN") {option value})))
  value)

(defn generator?
  "True when value is a generator produced by this namespace."
  [value]
  (and (fn? value) (true? (::generator (meta value)))))

(defn composite-fn
  "Tag `(fn [test-case] value)` as a generator."
  [f]
  (when-not (fn? f)
    (invalid-option "composite-fn requires a function" {:value f}))
  ;; Hegel owns the marker, not the caller's function. In particular, Jolt
  ;; 0.8.1 implements `with-meta` on functions by mutating the same object;
  ;; tagging a shared function such as `identity` would otherwise change how
  ;; later public option validation classifies that function.
  ;; Indirect `with-meta` also keeps static analysis from leaking the wrapper's
  ;; function type through public constructors: generator values are opaque
  ;; inputs to `draw!`, not ordinary values produced by a property.
  (apply with-meta
         [(fn [test-case] (f test-case))
          (assoc (meta f) ::generator true)]))

(def ^:private primitive-labels
  (delay
   (into {} (clojure.core/map
             (fn [kind] [kind (hffi/label-from-name! nil (str "jolt-hegel." (name kind)))])
             [:custom :boolean :integer :big-integer :double :float32 :bytes :string :grammar :sampled-from :just]))))

;; Labels come from libhegel, computed as this namespace loads. A
;; ClojureScript build loads it on the JVM, without libhegel, only to expand
;; its macros; generators built at load time there carry no label and are
;; never drawn from.
(when hffi/native-available? @primitive-labels)

(defn- named-generator [kind f]
  (with-meta (composite-fn f)
    {::generator true
     ::label (when hffi/native-available? (get @primitive-labels kind))}))

(defn- labelled-composite [kind components body]
  (clojure.core/let [label (when hffi/native-available?
                             (hffi/label-combine!
                              (into [kind] (clojure.core/map #(or (::label (meta %)) (:custom @primitive-labels))
                                                             components))))]
    (with-meta (composite-fn (fn [test-case] (body test-case label)))
      {::generator true ::label label})))

(defn boolean
  "Generate a boolean. The optional probability is the chance of true."
  ([]
   (boolean 0.5))
  ([probability]
   (when-not (and (number? probability)
                  (<= 0.0 probability 1.0))
     (invalid-option "boolean probability must be between 0 and 1"
                     {:probability probability}))
   (named-generator :boolean
    (fn [test-case]
      (hffi/generate-boolean! (:context test-case)
                              (:handle test-case)
                              (clojure.core/double probability)
                              false
                              false)))))

(defn integer
  "Generate a signed 64-bit integer between inclusive bounds.

  With no options, uses the complete int64 range. The one-argument form accepts
  {:min x :max y}; the two-argument form is shorthand for those bounds."
  ([]
   (integer min-int64 max-int64))
  ([opts]
   (options! "integer options" #{:min :max} opts)
   (integer (if (contains? opts :min) (:min opts) min-int64)
            (if (contains? opts :max) (:max opts) max-int64)))
  ([min-value max-value]
   (when-not (and (integer? min-value)
                  (integer? max-value)
                  (<= min-int64 min-value max-int64)
                  (<= min-int64 max-value max-int64))
     (throw (ex-info "integer generator bounds must be signed 64-bit integers"
                     {:type ::invalid-bounds
                      :hegel/usage-error? true
                      :min min-value
                      :max max-value})))
   (when (> min-value max-value)
     (throw (ex-info "integer generator minimum exceeds maximum"
                     {:type ::invalid-bounds
                      :hegel/usage-error? true
                      :min min-value
                      :max max-value})))
   (named-generator :integer
    (fn [test-case]
      (hffi/generate-integer! (:context test-case)
                              (:handle test-case)
                              min-value
                              max-value)))))

(defn big-integer
  "Generate an arbitrary-width integer between explicit inclusive bounds.

  Both bounds are required, either as two arguments or {:min x :max y}.
  There is no implicit finite default for an unbounded integer domain."
  ([opts]
   (options! "big-integer options" #{:min :max} opts)
   (big-integer (:min opts) (:max opts)))
  ([min-value max-value]
   (when-not (and (integer? min-value) (integer? max-value)
                  (<= min-value max-value))
     (validation/usage-error! ::invalid-bounds
       "big-integer requires ordered inclusive integer bounds"
       {:min min-value :max max-value}))
   (named-generator :big-integer
     (fn [test-case]
       (hffi/generate-integer-big! (:context test-case) (:handle test-case)
                                 min-value max-value)))))

(defn octet
  "Generate an unsigned wire octet as an integer from 0 through 255.

  Convert it with `unchecked-byte` only at APIs that require Jolt's signed byte
  representation."
  []
  (integer 0 255))

(defn double
  "Generate a 64-bit floating-point value.

  Options are :min, :max, :exclude-min?, :exclude-max?, :nan?, and
  :infinity?. With no bounds, NaN and infinity are allowed by default, matching
  Hegel. Supplying either bound disables NaN by default; supplying both bounds
  disables infinity by default."
  ([]
   (double {}))
  ([opts]
   (options! "double options"
             #{:min :max :exclude-min? :exclude-max? :nan? :infinity?} opts)
   (doseq [option [:exclude-min? :exclude-max? :nan? :infinity?]
           :when (contains? opts option)]
     (validation/require-boolean! ::invalid-option option (get opts option)))
   (doseq [option [:min :max]
           :when (some? (get opts option))]
     (float-bound! option (get opts option)))
   (clojure.core/let [has-min? (some? (:min opts))
         has-max? (some? (:max opts))
         allow-nan? (if (contains? opts :nan?)
                      (clojure.core/boolean (:nan? opts))
                      (and (not has-min?) (not has-max?)))
         allow-infinity? (if (contains? opts :infinity?)
                           (clojure.core/boolean (:infinity? opts))
                           (or (not has-min?) (not has-max?)))
         min-value (if has-min?
                     (clojure.core/double (:min opts))
                     (if allow-infinity?
                       ##-Inf
                       (- max-double)))
         max-value (if has-max?
                     (clojure.core/double (:max opts))
                     (if allow-infinity?
                       ##Inf
                       max-double))]
     (when (> min-value max-value)
       (invalid-option "double generator minimum exceeds maximum"
                       {:min min-value :max max-value}))
     (when (or (and (= min-value ##Inf) (:exclude-min? opts))
               (and (= max-value ##-Inf) (:exclude-max? opts))
               (and (== min-value max-value)
                    (or (:exclude-min? opts) (:exclude-max? opts))))
       (invalid-option "double generator bounds exclude all values"
                       (select-keys opts [:min :max :exclude-min? :exclude-max?])))
     (when (and allow-nan? (or has-min? has-max?))
       (invalid-option "double generator cannot allow NaN with a bound"
                       {:min (:min opts) :max (:max opts)}))
     (when (and allow-infinity? has-min? has-max?)
       (invalid-option
        "double generator cannot allow infinity with both bounds"
        {:min min-value :max max-value}))
     (named-generator :double
      (fn [test-case]
        (hffi/generate-float!
         (:context test-case) (:handle test-case)
         64 min-value max-value allow-nan? allow-infinity?
         (:exclude-min? opts) (:exclude-max? opts) min-positive-double)))))
  ([min-value max-value]
   (double {:min min-value :max max-value})))

(defn float32
  "Generate native binary32 values, returned as exactly widened host doubles.

  Options mirror double: :min, :max, :exclude-min?, :exclude-max?, :nan?,
  :infinity?. Bounds must be exactly representable, or explicit infinities.
  With no bounds, NaN and infinities are allowed. Subnormals are included."
  ([] (float32 {}))
  ([opts]
   (options! "float32 options"
             #{:min :max :exclude-min? :exclude-max? :nan? :infinity?} opts)
   (doseq [option [:exclude-min? :exclude-max? :nan? :infinity?]
           :when (contains? opts option)]
     (validation/require-boolean! ::invalid-option option (get opts option)))
   (doseq [option [:min :max]
           :let [value (get opts option)]
           :when (some? value)]
     (when-not (or (and (float? value) (or (= value ##Inf) (= value ##-Inf)))
                   (binary32/finite-exact? value))
       (invalid-option "float32 bound must be exactly representable or infinite"
                       {option value})))
   (clojure.core/let [has-min? (some? (:min opts))
         has-max? (some? (:max opts))
         allow-nan? (get opts :nan? (and (not has-min?) (not has-max?)))
         allow-infinity? (get opts :infinity? (or (not has-min?) (not has-max?)))
         min-value (if has-min? (clojure.core/double (:min opts))
                       (if allow-infinity? ##-Inf (- binary32/max-finite)))
         max-value (if has-max? (clojure.core/double (:max opts))
                       (if allow-infinity? ##Inf binary32/max-finite))]
     (when (> min-value max-value)
       (invalid-option "float32 generator minimum exceeds maximum"
                       {:min min-value :max max-value}))
     (when (or (and (= min-value ##Inf) (:exclude-min? opts))
               (and (= max-value ##-Inf) (:exclude-max? opts))
               (and (== min-value max-value)
                    (or (:exclude-min? opts) (:exclude-max? opts))))
       (invalid-option "float32 generator bounds exclude all values"
                       (select-keys opts [:min :max :exclude-min? :exclude-max?])))
     (when (and allow-nan? (or has-min? has-max?))
       (invalid-option "float32 generator cannot allow NaN with a bound"
                       {:min (:min opts) :max (:max opts)}))
     (when (and allow-infinity? (not (or (= min-value ##-Inf)
                                                       (= max-value ##Inf))))
       (invalid-option "float32 infinity requires an unbounded endpoint" opts))
     (named-generator :float32
       (fn [test-case]
         (hffi/generate-float!
           (:context test-case) (:handle test-case)
           32 min-value max-value allow-nan? allow-infinity?
           (:exclude-min? opts) (:exclude-max? opts) binary32/min-positive)))))
  ([min-value max-value] (float32 {:min min-value :max max-value})))

(defn- bytes-generator [min-size max-size]
  (when-not (and (integer? min-size) (integer? max-size)
                 (<= 0 min-size max-size hffi/no-max-size))
    (invalid-option "byte generator sizes must be non-negative integers with min <= max"
                    {:min-size min-size :max-size max-size}))
  (named-generator :bytes
    (fn [test-case]
      (hffi/generate-bytes! (:context test-case) (:handle test-case) min-size max-size))))

(defn bytes
  "Generate a byte array with an inclusive length range.

  With no options, lengths range from 0 through 100. The one-argument form
  accepts :min-size and :max-size; when :max-size is omitted it defaults to the
  engine default: 100, or :min-size + 100 when the minimum exceeds 100."
  ([]
   (bytes {}))
  ([opts]
   (options! "bytes options" #{:min-size :max-size} opts)
   (clojure.core/let [min-size (or (:min-size opts) 0)
         _ (uint64! :min-size min-size)
         max-size (if (some? (:max-size opts))
                    (:max-size opts)
                    hffi/default-max-size)]
     (uint64! :max-size max-size)
     (bytes-generator min-size (if (and (some? (:max-size opts))
                                  (>= max-size hffi/default-max-size))
                           hffi/no-max-size max-size))))
  ([min-size max-size]
   (uint64! :max-size max-size)
   (bytes-generator min-size (if (>= max-size hffi/default-max-size)
                              hffi/no-max-size max-size))))

(def ^:private lowercase-hex-digits
  ["0" "1" "2" "3" "4" "5" "6" "7"
   "8" "9" "a" "b" "c" "d" "e" "f"])

(defn- lowercase-hex-digit [value]
  ;; jank currently represents quot/mod results as small_real values; nth
  ;; requires the integral index to be explicit.
  (nth lowercase-hex-digits (int value)))

(defn- lowercase-hex-word [value]
  (loop [remaining (bit-and value 0xffff)
         result ""]
    (clojure.core/let [digit (lowercase-hex-digit (mod remaining 16))
          remaining (quot remaining 16)
          result (str digit result)]
      (if (zero? remaining)
        result
        (recur remaining result)))))

(defn- lowercase-hex-octet [value]
  (clojure.core/let [value (bit-and value 0xff)]
    (str (lowercase-hex-digit (quot value 16))
         (lowercase-hex-digit (mod value 16)))))

(defn- canonical-uuid [data]
  (apply str
         (map-indexed
          (fn [index value]
            (str (when (#{4 6 8 10} index) "-")
                 (lowercase-hex-octet value)))
          (seq data))))

(defn uuid
  "Generate a canonical lowercase UUID string.

  Pass a version from 1 through 5 to force the RFC 4122 version and variant."
  ([]
   (uuid nil))
  ([version]
   (when (and (some? version)
              (not (and (integer? version) (<= 1 version 5))))
     (invalid-option "UUID version must be an integer from 1 through 5"
                     {:version version}))
   (composite-fn
    (fn [test-case]
      (canonical-uuid
       (hffi/generate-uuid! (:context test-case)
                            (:handle test-case)
                            version))))))

(defn- format-ipv4 [data]
  (str/join "." (clojure.core/map #(str (bit-and % 0xff)) (seq data))))

(defn- ipv6-groups [data]
  (mapv (fn [index]
          (bit-or (bit-shift-left (bit-and (nth data (* 2 index)) 0xff) 8)
                  (bit-and (nth data (inc (* 2 index))) 0xff)))
        (range 8)))

(defn- longest-zero-run [groups]
  (loop [index 0 best-start nil best-length 0]
    (if (= index (count groups))
      (when (>= best-length 2) [best-start best-length])
      (if (zero? (nth groups index))
        (clojure.core/let [end (loop [end index]
                    (if (and (< end (count groups))
                             (zero? (nth groups end)))
                      (recur (inc end))
                      end))
              length (- end index)]
          (if (> length best-length)
            (recur end index length)
            (recur end best-start best-length)))
        (recur (inc index) best-start best-length)))))

(defn- format-ipv6 [data]
  (clojure.core/let [groups (ipv6-groups data)]
    (if-let [[start length] (longest-zero-run groups)]
      (str (str/join ":" (clojure.core/map lowercase-hex-word
                                             (subvec groups 0 start)))
           "::"
           (str/join ":" (clojure.core/map lowercase-hex-word
                            (subvec groups (+ start length)))))
      (str/join ":" (clojure.core/map lowercase-hex-word groups)))))

(defn ipv4
  "Generate an IPv4 address in dotted-quad form."
  []
  (composite-fn
   (fn [test-case]
     (format-ipv4
      (hffi/generate-ipv4! (:context test-case) (:handle test-case))))))

(defn ipv6
  "Generate an IPv6 address in canonical lowercase colon-hex form."
  []
  (composite-fn
   (fn [test-case]
     (format-ipv6
      (hffi/generate-ipv6! (:context test-case) (:handle test-case))))))

(def ^:private minimum-date {:year 1 :month 1 :day 1})
(def ^:private maximum-date {:year 9999 :month 12 :day 31})
(def ^:private minimum-time
  {:hour 0 :minute 0 :second 0 :microsecond 0})
(def ^:private maximum-time
  {:hour 23 :minute 59 :second 59 :microsecond 999999})
(def ^:private minimum-datetime
  {:date minimum-date :time minimum-time})
(def ^:private maximum-datetime
  {:date maximum-date :time maximum-time})

(defn- leap-year? [year]
  (or (zero? (mod year 400))
      (and (zero? (mod year 4))
           (not (zero? (mod year 100))))))

(defn- days-in-month [year month]
  (cond
    (= 2 month) (if (leap-year? year) 29 28)
    (contains? #{4 6 9 11} month) 30
    :else 31))

(defn- valid-date? [value]
  (and (map? value)
       (every? #(integer? (get value %)) [:year :month :day])
       (<= 1 (:year value) 9999)
       (<= 1 (:month value) 12)
       (<= 1 (:day value)
           (days-in-month (:year value) (:month value)))))

(defn- valid-time? [value precision]
  (and (map? value)
       (every? #(integer? (get value %)) [:hour :minute :second])
       (<= 0 (:hour value) 23)
       (<= 0 (:minute value) 59)
       (<= 0 (:second value) 59)
       (if (and (= precision :nanoseconds) (contains? value :nanosecond))
         (and (integer? (:nanosecond value)) (<= 0 (:nanosecond value) 999999999))
         (and (integer? (:microsecond value)) (<= 0 (:microsecond value) 999999)))))

(defn- ordered-fields? [minimum maximum fields]
  (loop [[field & more] fields]
    (if field
      (clojure.core/let [comparison (compare (get minimum field) (get maximum field))]
        (cond
          (neg? comparison) true
          (pos? comparison) false
          :else (recur more)))
      true)))

(defn- ordered-dates? [minimum maximum]
  (ordered-fields? minimum maximum [:year :month :day]))

(defn- ordered-times? [minimum maximum]
  (ordered-fields? (temporal/native-time minimum) (temporal/native-time maximum)
                   [:hour :minute :second :nanosecond]))

(defn- ordered-datetimes? [minimum maximum]
  (if (= (select-keys (:date minimum) [:year :month :day])
         (select-keys (:date maximum) [:year :month :day]))
    (ordered-times? (:time minimum) (:time maximum))
    (ordered-dates? (:date minimum) (:date maximum))))

(defn- validate-bounds! [kind valid? ordered? minimum maximum]
  (when-not (and (valid? minimum) (valid? maximum))
    (invalid-option (str kind " bounds contain an invalid value")
                    {:min minimum :max maximum}))
  (when-not (ordered? minimum maximum)
    (invalid-option (str kind " generator minimum exceeds maximum")
                    {:min minimum :max maximum})))

(defn- zero-pad [width value]
  (clojure.core/let [text (str value)]
    (str (apply str (repeat (max 0 (- width (count text))) "0")) text)))

(defn- format-date [value]
  (str (zero-pad 4 (:year value))
       "-" (zero-pad 2 (:month value))
       "-" (zero-pad 2 (:day value))))

(defn- format-time [native nanos?]
  (clojure.core/let [{:keys [hour minute second nanosecond]} native
        base (str (zero-pad 2 hour) ":" (zero-pad 2 minute) ":" (zero-pad 2 second))]
    (if (zero? nanosecond)
      base
      (str base "." (if nanos?
                      (zero-pad 9 nanosecond)
                      (zero-pad 6 (quot nanosecond 1000)))))))

(defn- calendar-mask [opts option positions]
  (when (contains? opts option)
    (clojure.core/let [values (get opts option)]
      (when-not (and (or (sequential? values) (set? values)) (seq values)
                     (every? #(contains? positions %) values))
        (invalid-option (str (name option) " requires a nonempty collection of allowed values")
                        {option values :allowed (keys positions)}))
      (reduce (fn [mask value] (bit-set mask (get positions value))) 0 values))))

(def ^:private weekday-positions
  (zipmap [:monday :tuesday :wednesday :thursday :friday :saturday :sunday] (range)))
(def ^:private month-positions (zipmap (range 1 13) (range)))

(defn- validate-domain! [kind minimum maximum precision weekdays months opts]
  (host/try-catch-all
   (hffi/validate-temporal-bounds! kind minimum maximum precision weekdays months)
   error
   (if (= -5 (:result (ex-data error)))
     (invalid-option (str (name kind) " bounds contain no permitted value") opts)
     (throw error))))

(defn date
  "Generate an ISO 8601 date from inclusive :min and :max calendar maps.
  Optional :weekdays (:monday through :sunday) and :months (1 through 12)
  restrict the draw to their intersection. Each is a nonempty collection."
  ([] (date {}))
  ([opts]
   (options! "date options" #{:min :max :weekdays :months} opts)
   (clojure.core/let [minimum (get opts :min minimum-date)
         maximum (get opts :max maximum-date)
         weekdays (calendar-mask opts :weekdays weekday-positions)
         months (calendar-mask opts :months month-positions)]
     (validate-bounds! "date" valid-date? ordered-dates? minimum maximum)
     (when (or weekdays months)
       (validate-domain! :date minimum maximum nil weekdays months opts))
     (composite-fn
      (fn [test-case]
        (format-date (hffi/generate-date! (:context test-case) (:handle test-case)
                                          minimum maximum weekdays months))))))
  ([minimum maximum] (date {:min minimum :max maximum})))

(defn- clock-generator [kind opts]
  (options! (str (name kind) " options") #{:min :max :precision} opts)
  (clojure.core/let [precision (get opts :precision :microseconds)
        code (get temporal/precision-values precision)
        nanos? (= precision :nanoseconds)
        datetime? (= kind :datetime)
        default-clock (if nanos?
                        (assoc (dissoc maximum-time :microsecond) :nanosecond 999999999)
                        maximum-time)
        lo (get opts :min (if datetime? minimum-datetime minimum-time))
        hi (get opts :max (if datetime? (assoc maximum-datetime :time default-clock) default-clock))]
    (when-not (some? code)
      (invalid-option "unsupported temporal precision" {:precision precision}))
    (doseq [[bound value] [[:min lo] [:max hi]]
            :let [clock (if datetime? (:time value) value)]]
      (when (and (map? clock) (contains? clock :microsecond) (contains? clock :nanosecond))
        (invalid-option "clock bound contains both :microsecond and :nanosecond"
                        {:bound bound :value clock})))
    (validate-bounds! (name kind)
                      (if datetime?
                        #(and (valid-date? (:date %)) (valid-time? (:time %) precision))
                        #(valid-time? % precision))
                      (if datetime? ordered-datetimes? ordered-times?) lo hi)
    (clojure.core/let [native (if datetime? #(update % :time temporal/native-time) temporal/native-time)
          minimum (native lo)
          maximum (native hi)]
      ;; Every admissible endpoint is already on a microsecond or nanosecond tick.
      (when (> code 1)
        (validate-domain! kind minimum maximum code nil nil opts))
      (if datetime?
        (composite-fn
         (fn [{:keys [context handle]}]
           (clojure.core/let [{:keys [date time]} (hffi/generate-datetime! context handle minimum maximum code)]
             (str (format-date date) "T" (format-time time nanos?)))))
        (composite-fn
         (fn [{:keys [context handle]}]
           (format-time (hffi/generate-time! context handle minimum maximum code) nanos?)))))))

(defn time
  "Generate an ISO local time within inclusive :min/:max clock maps.
  :precision accepts :hours, :minutes, :seconds, :milliseconds, :microseconds
  (default), or :nanoseconds. The last accepts :nanosecond instead of
  :microsecond in a bound and prints nine fractional digits when nonzero."
  ([] (time {}))
  ([opts] (clock-generator :time opts))
  ([minimum maximum] (time {:min minimum :max maximum})))

(defn datetime
  "Generate an ISO naive datetime from inclusive {:date ... :time ...} bounds.
  :precision and fractional fields follow time."
  ([] (datetime {}))
  ([opts] (clock-generator :datetime opts))
  ([minimum maximum] (datetime {:min minimum :max maximum})))

(defn- timestamp-bound? [value]
  (and (map? value) (= 2 (count value))
       (integer? (:second value)) (<= min-int64 (:second value) max-int64)
       (integer? (:nanosecond value)) (<= 0 (:nanosecond value) 999999999)))

(defn timestamp
  "Draw a UTC instant as {:second Unix-epoch-seconds :nanosecond 0..999999999}.
  Nanoseconds count forward from the second, including before the epoch.
  :min and :max are inclusive instant maps and default to years 0001..9999.
  :precision sets the grid from the Unix epoch: :hours, :minutes, :seconds,
  :milliseconds, :microseconds (default), or :nanoseconds."
  ([] (timestamp {}))
  ([opts]
   (options! "timestamp options" #{:min :max :precision} opts)
   (clojure.core/let [minimum (get opts :min {:second -62135596800 :nanosecond 0})
         maximum (get opts :max {:second 253402300799 :nanosecond 999999999})
         precision (get opts :precision :microseconds)
         code (get temporal/precision-values precision)]
     (when-not (some? code)
       (invalid-option "unsupported temporal precision" {:precision precision}))
     (validate-bounds! "timestamp" timestamp-bound?
                       #(ordered-fields? %1 %2 [:second :nanosecond]) minimum maximum)
     (validate-domain! :timestamp minimum maximum code nil nil opts)
     (composite-fn
      (fn [{:keys [context handle]}]
        (hffi/generate-timestamp! context handle minimum maximum code)))))
  ([minimum maximum] (timestamp {:min minimum :max maximum})))

;; String generators ---------------------------------------------------------

(def ^:private character-filter-options
  [:codec :min-codepoint :max-codepoint :categories :exclude-categories
   :include-characters :exclude-characters])

(defn- normalize-categories [option value]
  (when (some? value)
    (when-not (and (sequential? value) (not (string? value)))
      (invalid-option (str (name option) " must be a collection")
                      {option value}))
    (mapv (fn [category]
            (clojure.core/let [category
                  (cond
                    (string? category) category
                    (keyword? category) (name category)
                    :else
                    (invalid-option
                     (str (name option)
                          " entries must be strings or keywords")
                     {option value :entry category}))]
              (when (str/includes? category "\u0000")
                (invalid-option (str (name option) " entries cannot contain NUL")
                                {option value :entry category}))
              category))
          value)))

(defn- normalize-text-options [opts]
  (when-not (map? opts)
    (invalid-option "string options must be a map" {:options opts}))
  (options! "string options"
            #{:min-size :max-size :codec :min-codepoint :max-codepoint
              :categories :exclude-categories :include-characters
              :exclude-characters :alphabet}
            opts)
  (clojure.core/let [min-size (if (contains? opts :min-size) (:min-size opts) 0)
        _ (uint64! :min-size min-size)
        max-size (if (contains? opts :max-size)
                   (:max-size opts)
                   hffi/default-max-size)
        min-codepoint (if (contains? opts :min-codepoint)
                        (:min-codepoint opts)
                        0)
        max-codepoint (if (contains? opts :max-codepoint)
                        (:max-codepoint opts)
                        4294967295)
        alphabet (:alphabet opts)
        has-character-filter?
        (some #(some? (get opts %)) character-filter-options)]
    (when-not (and (integer? min-size) (integer? max-size)
                   (<= 0 min-size max-size hffi/no-max-size))
      (invalid-option
       "string sizes must be non-negative integers with min <= max"
       {:min-size min-size :max-size max-size}))
    (when-not (and (integer? min-codepoint) (integer? max-codepoint)
                   (<= 0 min-codepoint max-codepoint 4294967295))
      (invalid-option
       "string code points must fit uint32 with min <= max"
       {:min-codepoint min-codepoint :max-codepoint max-codepoint}))
    (when (and (some? alphabet) (not (string? alphabet)))
      (invalid-option "string alphabet must be a string"
                      {:alphabet alphabet}))
    (when (and (some? alphabet) has-character-filter?)
      (invalid-option
       "string alphabet cannot be combined with character filters"
       {:alphabet alphabet}))
    (doseq [option [:include-characters :exclude-characters]
            :let [value (get opts option)]
            :when (and (some? value) (not (string? value)))]
      (invalid-option (str (name option) " must be a string")
                      {option value}))
    (clojure.core/let [codec (:codec opts)
          normalized
          {:min-size min-size
           :max-size (if (and (contains? opts :max-size)
                              (>= max-size hffi/default-max-size))
                       hffi/no-max-size max-size)
           :codec (cond
                    (nil? codec) nil
                    (keyword? codec) (name codec)
                    (string? codec) codec
                    :else
                    (invalid-option "string codec must be a string or keyword"
                                    {:codec codec}))
           :min-codepoint min-codepoint
           :max-codepoint max-codepoint
           :categories (normalize-categories :categories (:categories opts))
           :exclude-categories
           (normalize-categories
            :exclude-categories (:exclude-categories opts))
           :include-characters (:include-characters opts)
           :exclude-characters (:exclude-characters opts)}]
      (when (and (some? (:codec normalized))
                 (str/includes? (:codec normalized) "\u0000"))
        (invalid-option "string codec cannot contain NUL"
                        {:codec (:codec normalized)}))
      (if (some? alphabet)
        (assoc normalized
               :categories []
               :include-characters alphabet)
        normalized))))

(defn- with-cleanup
  "Run `cleanup` after `body`, at most once.

  A cleanup failure after a successful body remains visible. During an
  existing body failure cleanup is best-effort, so it cannot replace the
  original throwable or its identity. Callers may opt out of cleanup for a
  specific error when the native engine has already discarded that resource."
  [body cleanup cleanup-on-error?]
  (clojure.core/let [cleaned? (atom false)
        clean! (fn []
                 (when-not @cleaned?
                   ;; Mark before cleanup: a throwing cleanup must never be
                   ;; attempted again while handling that throw.
                   (reset! cleaned? true)
                   (cleanup)))]
    (host/try-catch-all
     (clojure.core/let [value (body)]
       (clean!)
       value)
     error
     (do
       (when (and (not @cleaned?) (cleanup-on-error? error))
         (host/try-catch-all
          (clean!)
          _cleanup-error
          nil))
       (throw error)))))

(defn- native-generator [kind builder release draw]
  ;; Validate immediately, then reuse the immutable compiled generator within
  ;; each test case. A case owns its cache and frees handles before its context.
  ;; Without native access (a ClojureScript build expanding macros on the
  ;; JVM) there is nothing to validate with, and nothing will draw.
  (when hffi/native-available?
    (clojure.core/let [validation-context (hffi/context-new!)]
      (with-cleanup #(release validation-context (builder validation-context))
                    #(hffi/context-free! validation-context) (constantly true))))
  (clojure.core/let [cache-key (gensym "native-generator-")]
    (named-generator
     kind
     (fn [test-case]
       (clojure.core/let [context (:context test-case)
             cache (:native-generators test-case)]
           (if-let [handle (when cache (get @cache cache-key))]
             (draw context (:handle test-case) handle)
             (if (and cache (< (count @cache) 64))
               (clojure.core/let [handle (builder context)]
                 (h/register-native-cleanup! test-case #(release context handle))
                 (swap! cache assoc cache-key handle)
                 (draw context (:handle test-case) handle))
               ;; Bound retained handles and cleanup callbacks even when a long
               ;; workload constructs a fresh generator on every iteration.
               ;; Manual test cases also use lexical ownership.
               (clojure.core/let [handle (builder context)]
                 (with-cleanup #(draw context (:handle test-case) handle)
                               #(release context handle) (constantly true))))))))))

(defn- native-string-generator [builder]
  (native-generator :string builder
                    (fn [ctx handle] (hffi/string-generator-free! ctx handle))
                    (fn [ctx tc handle] (hffi/generate-string! ctx tc handle))))

(defn grammar-str
  "Generate strings from a Lark grammar, with native grammar-aware shrinking.
  Options: :start, :max-size (0 selects 8192), :max-depth (0 selects 200),
  :alphabet (string-generator options), and :imports (path to source map).
  Imports are supplied only from that map or Hegel's bundled grammars; this
  function does not read files. Explicit user-supplied terminals are not supported."
  ([source] (grammar-str source {}))
  ([source opts]
   (when-not (string? source)
     (invalid-option "grammar source must be a string" {:source source}))
   (options! "grammar options" #{:start :max-size :max-depth :alphabet :imports} opts)
   (clojure.core/let [max-size (get opts :max-size 0)
         max-depth (get opts :max-depth 0)
         imports (get opts :imports {})]
     (validation/require-integer-range! ::invalid-option :max-size max-size 0 1048576)
     (validation/require-integer-range! ::invalid-option :max-depth max-depth 0 500)
     (when-not (and (map? imports) (every? (fn [[path source]] (and (string? path) (string? source))) imports))
       (invalid-option "grammar imports must map paths to source strings" {:imports imports}))
     (when (and (some? (:start opts)) (not (string? (:start opts))))
       (invalid-option "grammar start must be a string" {:start (:start opts)}))
     (clojure.core/let [options {:start (:start opts) :max-size max-size :max-depth max-depth
                    :imports imports :alphabet (some-> (:alphabet opts) normalize-text-options)}]
       (native-generator :grammar #(hffi/grammar-new! % source options)
                         hffi/grammar-free! hffi/generate-grammar!)))))

(defn grammar
  "Generate strings from Clojure grammar data; see hegel.grammar/compile.
  Options: :max-size, :max-depth and :alphabet, as for grammar-str.
  The grammar's :start key selects its root rule."
  ([spec] (grammar spec {}))
  ([spec opts]
   (options! "grammar generator options" #{:max-size :max-depth :alphabet} opts)
   (clojure.core/let [{:keys [source start]} (grammar/compile spec)]
     (grammar-str source (assoc opts :start start)))))

(defn string
  "Generate Unicode text.

  Options include :min-size, :max-size, :codec, :min-codepoint,
  :max-codepoint, :categories, :exclude-categories, :include-characters,
  :exclude-characters, and :alphabet. :alphabet, :include-characters, and
  :exclude-characters must be strings, not collections of characters. Sizes
  count Unicode code points."
  ([]
   (string {}))
  ([opts]
   (clojure.core/let [params (normalize-text-options opts)]
     (native-string-generator
      #(hffi/string-generator-text! % params)))))

(defn character
  "Generate one Unicode character, represented as a one-code-point string."
  ([]
   (character {}))
  ([opts]
   (options! "character options"
             #{:codec :min-codepoint :max-codepoint
               :categories :exclude-categories :include-characters
               :exclude-characters :alphabet}
             opts)
   (string (assoc opts :min-size 1 :max-size 1))))

(defn regex-str
  "Generate a string matching pattern.

  The whole generated string matches by default. Pass
  {:full-match? false} to allow arbitrary prefix and suffix text."
  ([pattern]
   (regex-str pattern {}))
  ([pattern opts]
   (when (nil? pattern)
     (invalid-option "regex pattern cannot be nil" {:pattern pattern}))
   (options! "regex options" #{:full-match?} opts)
   (when (contains? opts :full-match?)
     (validation/require-boolean! ::invalid-option :full-match?
                                  (:full-match? opts)))
   (clojure.core/let [full-match? (if (contains? opts :full-match?)
                       (clojure.core/boolean (:full-match? opts))
                       true)
         pattern (str pattern)]
     (native-string-generator
      #(hffi/string-generator-regex! % pattern full-match?)))))

(defn email
  "Generate an RFC 5321/5322 email-address string."
  []
  (native-string-generator hffi/string-generator-email!))

(defn url-str
  "Generate an RFC 3986 HTTP or HTTPS URL string."
  []
  (native-string-generator hffi/string-generator-url!))

(defn domain
  "Generate an RFC 1035 domain name.

  :max-length defaults to 255 and must be between 4 and 255."
  ([]
   (domain {}))
  ([opts]
   (options! "domain options" #{:max-length} opts)
   (clojure.core/let [max-length (if (contains? opts :max-length)
                      (:max-length opts)
                      255)]
     (when-not (and (integer? max-length) (<= 4 max-length 255))
       (invalid-option "domain max length must be between 4 and 255"
                       {:max-length max-length}))
     (native-string-generator
      #(hffi/string-generator-domain! % max-length)))))

;; Composition and collection generators -----------------------------------

(defn- require-generator! [operation value]
  (when-not (fn? value)
    (invalid-option (str operation " requires a generator")
                    {:operation operation :value value}))
  value)

(defn- require-generators! [operation values]
  (doseq [value values]
    (require-generator! operation value)))

(def ^:private leaf-budget-retry ::leaf-budget-retry)
(def ^:private finish-retry ::finish-retry)

(defn- recursion-retry-control? [error]
  (contains? #{leaf-budget-retry finish-retry}
             (:type (ex-data error))))

(defn- in-span [test-case label body]
  (hffi/start-span! (:context test-case) (:handle test-case) label)
  (with-cleanup
    body
    #(hffi/stop-span! (:context test-case) (:handle test-case))
    (complement recursion-retry-control?)))

(defn fmap
  "Transform values from generator with f while preserving shrink structure."
  [f generator]
  (require-generator! "fmap" generator)
  (when-not (fn? f)
    (invalid-option "fmap requires a function" {:value f}))
  (labelled-composite hffi/label-mapped [generator]
   (fn [test-case label]
     (in-span test-case label
              #(f (generator test-case))))))

(defn bind
  "Draw from generator, then draw from the generator returned by f."
  [f generator]
  (require-generator! "bind" generator)
  (when-not (fn? f)
    (invalid-option "bind requires a function" {:value f}))
  (labelled-composite hffi/label-flat-map [generator]
   (fn [test-case label]
     (in-span
      test-case label
      #(clojure.core/let [next-generator (f (generator test-case))]
         (require-generator! "bind result" next-generator)
         (next-generator test-case))))))

(defn recursive
  "Generate recursively defined values.

  leaf generates base values. branch-fn is called afresh for every branch
  with a reusable generator for child values and must return a generator.
  Options are :max-depth (default 32) and :max-leaves (default 100)."
  ([leaf branch-fn]
   (recursive {} leaf branch-fn))
  ([opts leaf branch-fn]
   (when-not (map? opts)
     (invalid-option "recursive options must be a map" {:options opts}))
   (clojure.core/let [unknown (seq (remove #{:max-depth :max-leaves} (keys opts)))
         max-depth (if (contains? opts :max-depth) (:max-depth opts) 32)
         max-leaves (if (contains? opts :max-leaves) (:max-leaves opts) 100)]
     (when unknown
       (invalid-option "recursive received unknown options"
                       {:options (vec unknown)}))
     (doseq [[option value] [[:max-depth max-depth]
                             [:max-leaves max-leaves]]]
       (when-not (and (integer? value) (<= 0 value hffi/no-max-size))
         (invalid-option
          (str "recursive " (name option) " must fit uint64")
          {option value})))
     (require-generator! "recursive leaf" leaf)
     (when-not (fn? branch-fn)
       (invalid-option "recursive requires a branch function"
                       {:value branch-fn}))
     (labelled-composite hffi/label-recursive [leaf]
      (fn [test-case label]
        (clojure.core/let [context (:context test-case)
              handle (:handle test-case)
              recursion
              (hffi/new-recursion!
               context handle max-depth max-leaves)]
          (with-cleanup
           (fn []
            (letfn [(draw-subtree! [current-test-case depth]
                      (clojure.core/let [current-context (:context current-test-case)
                            current-handle (:handle current-test-case)]
                        (hffi/start-span!
                         current-context current-handle label)
                        (with-cleanup
                         (fn []
                          (clojure.core/let [branch?
                                (hffi/recursion-branch!
                                 current-context current-handle recursion depth)
                                value
                                (if branch?
                                  (clojure.core/let [subtree
                                        (composite-fn
                                         (fn [child-test-case]
                                           (draw-subtree!
                                            child-test-case (inc depth))))
                                        branch-generator (branch-fn subtree)]
                                    (require-generator!
                                     "recursive branch result" branch-generator)
                                    (branch-generator current-test-case))
                                  (do
                                    (when (= :retry
                                             (hffi/recursion-leaf!
                                              current-context current-handle
                                              recursion))
                                      (throw
                                       (ex-info
                                        "recursive leaf budget exceeded"
                                        {:type leaf-budget-retry})))
                                    (leaf current-test-case)))]
                            ;; Finish while the root recursive span is open. On
                            ;; retry, libhegel has already discarded that span.
                            (when (and (zero? depth)
                                       (= :retry
                                          (hffi/recursion-finish!
                                           current-context current-handle
                                           recursion)))
                              (throw
                               (ex-info "recursive attempt was mispriced"
                                        {:type finish-retry})))
                            value))
                         #(hffi/stop-span! current-context current-handle)
                         (complement recursion-retry-control?))))]
              (loop []
                (attempt/begin! test-case)
                (clojure.core/let [attempt
                      (host/try-catch-all
                        {:status :accepted
                         :value (draw-subtree! test-case 0)}
                        error
                        (case (:type (ex-data error))
                          ::leaf-budget-retry
                          {:status :leaf-budget-retry}
                          ::finish-retry
                          {:status :finish-retry}
                          (attempt/abort-with-error! test-case error)))]
                  (case (:status attempt)
                    :accepted
                    (do (attempt/commit! test-case)
                        (:value attempt))
                    :leaf-budget-retry
                    (do
                      (attempt/abort! test-case)
                      (hffi/recursion-retry! context handle recursion)
                      (recur))
                    :finish-retry
                    (do
                      (attempt/abort! test-case)
                      (recur)))))))
           #(hffi/recursion-free! context recursion)
           (constantly true))))))))

(defn filter
  "Keep values satisfying pred. Three failed attempts reject the test case."
  [pred generator]
  (require-generator! "filter" generator)
  (when-not (fn? pred)
    (invalid-option "filter requires a predicate function" {:value pred}))
  (labelled-composite hffi/label-filter [generator]
   (fn [test-case label]
     (loop [attempt 0]
       (hffi/start-span! (:context test-case) (:handle test-case)
                         label)
       (attempt/begin! test-case)
       (clojure.core/let [discard? (atom false)
             [accepted? value]
             (host/try-catch-all
              (with-cleanup
                (fn []
                  (clojure.core/let [value (generator test-case)
                        accepted? (clojure.core/boolean (pred value))]
                    (reset! discard? (not accepted?))
                    [accepted? value]))
                #(hffi/stop-span! (:context test-case) (:handle test-case)
                                 @discard?)
                (complement recursion-retry-control?))
              error
              (attempt/abort-with-error! test-case error))]
         (if accepted?
           (do (attempt/commit! test-case)
               value)
           (do
             (attempt/abort! test-case)
             (if (< attempt (dec hffi/filter-attempts))
               (recur (inc attempt))
               (h/assume! test-case false)))))))))

(defn just
  "Return a generator which always produces value without making a draw."
  [value]
  (named-generator :just (fn [_] value)))

(defn sampled-from
  "Generate one value from a non-empty collection."
  [values]
  (clojure.core/let [values (vec values)]
    (when (empty? values)
      (invalid-option "sampled-from requires at least one value" {}))
    (named-generator :sampled-from
     (fn [test-case]
       (clojure.core/let [index (hffi/generate-integer!
                    (:context test-case) (:handle test-case)
                    0 (dec (count values)))]
         (nth values index))))))

(defn one-of
  "Draw from one of a non-empty collection of generators."
  [generators]
  (clojure.core/let [generators (vec generators)]
    (when (empty? generators)
      (invalid-option "one-of requires at least one generator" {}))
    (require-generators! "one-of" generators)
    (labelled-composite hffi/label-one-of generators
     (fn [test-case label]
       (in-span
        test-case label
        #(clojure.core/let [index (hffi/generate-integer!
                      (:context test-case) (:handle test-case)
                      0 (dec (count generators)))]
           ((nth generators index) test-case)))))))

(defn optional
  "Generate nil or a value from generator."
  [generator]
  (require-generator! "optional" generator)
  (labelled-composite hffi/label-optional [generator]
   (fn [test-case label]
     (in-span
      test-case label
      #(when (hffi/generate-boolean!
              (:context test-case) (:handle test-case) 0.5 false false)
         (generator test-case))))))

(defn tuple*
  "Generate a vector containing one draw from each generator in generators."
  [generators]
  (clojure.core/let [generators (vec generators)]
    (require-generators! "tuple" generators)
    (if (empty? generators)
      (just [])
      (labelled-composite hffi/label-tuple generators
       (fn [test-case label]
         (in-span test-case label
                  #(mapv (fn [generator] (generator test-case))
                         generators)))))))

(defn tuple
  "Generate a fixed-size vector with one value from each generator."
  [& generators]
  (tuple* generators))

(defn- collection-bounds [kind allowed opts]
  (options! (str kind " options") allowed opts)
  (clojure.core/let [min-size (get opts :min-size 0)
        max-size (get opts :max-size hffi/no-max-size)]
    (when-not (and (integer? min-size) (integer? max-size)
                   (<= 0 min-size max-size hffi/no-max-size))
      (invalid-option
       (str kind " sizes must be non-negative integers with min <= max")
       (select-keys opts [:size :min-size :max-size])))
    (if (contains? opts :size)
      (clojure.core/let [size (uint64! :size (:size opts))]
        (when-not (<= min-size size max-size)
          (invalid-option (str kind " :size must be within its size bounds")
                          (select-keys opts [:size :min-size :max-size])))
        [size size])
      [min-size max-size])))

(defn- draw-collection
  "step is a candidate step: (fn [collection result] [accepted? next-result]).
  Each call is one begin-attempt!/commit-attempt!/abort-attempt! region:
  accepted? true commits, false (after the step's own native reject/discard
  call) aborts, and an unexpected throwable aborts before propagating."
  [test-case label min-size max-size initial-value step]
  (in-span
   test-case label
   (fn []
     (clojure.core/let [context (:context test-case)
           handle (:handle test-case)
           collection (hffi/new-collection!
                       context handle min-size max-size)]
       (with-cleanup
         (fn []
           (loop [result initial-value]
             (if (hffi/collection-more! context handle collection)
               (do
                 (attempt/begin! test-case)
                 (clojure.core/let [[accepted? next-result]
                       (host/try-catch-all
                        (step collection result)
                        error
                        (attempt/abort-with-error! test-case error))]
                   (if accepted?
                     (attempt/commit! test-case)
                     (attempt/abort! test-case))
                   (recur next-result)))
               result)))
         #(hffi/collection-free! context collection)
         (constantly true))))))

(def ^:private sequence-size-options #{:size :min-size :max-size})

(defn- bounded-sequence-bounds [kind opts element-count]
  (clojure.core/let [opts (options! (str kind " options") sequence-size-options opts)
        normalized-opts
        (if (or (contains? opts :size) (contains? opts :max-size))
          opts
          (assoc opts :max-size element-count))
        [min-size max-size]
        (collection-bounds kind sequence-size-options normalized-opts)]
    (when (> max-size element-count)
      (invalid-option
       (str kind " maximum size cannot exceed input size")
       {:max-size max-size :input-size element-count}))
    [min-size max-size]))

(defn- sample-bounds [opts element-count replacement?]
  (clojure.core/let [opts (options! "samples options"
                       #{:size :min-size :max-size :replacement?} opts)
        normalized-opts
        (cond
          (or (contains? opts :size) (contains? opts :max-size)) opts
          (not replacement?) (assoc opts :max-size element-count)
          (zero? element-count) (assoc opts :max-size 0)
          :else opts)
        [min-size max-size]
        (collection-bounds "samples" #{:size :min-size :max-size :replacement?}
                           normalized-opts)]
    (when (and (zero? element-count)
               (or (pos? min-size) (pos? max-size)))
      (invalid-option "samples from an empty input require size zero"
                      {:min-size min-size :max-size max-size}))
    (if replacement?
      [min-size max-size]
      (do
        (when (> max-size element-count)
          (invalid-option
           "samples without replacement cannot exceed input size"
           {:max-size max-size :input-size element-count}))
        [min-size max-size]))))

(defn- remove-index [values index]
  ;; Positional removal intentionally costs O(n). It retains duplicate source
  ;; positions and lets the native integer choices shrink toward early indices.
  (into (subvec values 0 index) (subvec values (inc index))))

(defn- draw-without-replacement
  [test-case min-size max-size element-count]
  (clojure.core/let [remaining (atom (vec (range element-count)))]
    (draw-collection
     test-case hffi/label-list min-size max-size []
     (fn [_ selected]
       (clojure.core/let [available @remaining
             choice (hffi/generate-integer!
                     (:context test-case) (:handle test-case)
                     0 (dec (count available)))
             index (nth available choice)]
         (reset! remaining (remove-index available choice))
         [true (conj selected index)])))))

(defn permutations
  "Generate every input element in a native-choice-selected order.

  Duplicate values retain distinct source positions. Empty input produces an
  empty vector without a draw. Shrinking moves selections toward the original
  input order."
  [values]
  (clojure.core/let [values (vec values)
        element-count (count values)]
    (if (zero? element-count)
      (just [])
      (composite-fn
       (fn [test-case]
         (mapv #(nth values %)
               (draw-without-replacement
                test-case element-count element-count element-count)))))))

(defn subsequences
  "Generate an order-preserving positional subset of input values.

  Options are :size, :min-size, and :max-size. Duplicate values retain their
  source positions. The default size range is zero through input size."
  ([values]
   (subsequences {} values))
  ([opts values]
   (clojure.core/let [opts (options! "subsequences options" sequence-size-options opts)
         values (vec values)
         element-count (count values)
         [min-size max-size]
         (bounded-sequence-bounds "subsequences" opts element-count)]
     (if (zero? element-count)
       (just [])
       (composite-fn
        (fn [test-case]
          (mapv #(nth values %)
                (sort
                 (draw-without-replacement
                  test-case min-size max-size element-count)))))))))

(defn samples
  "Generate a positional sample of input values.

  Options are :size, :min-size, :max-size, and :replacement?. Replacement is
  true by default; without replacement each input position is selected at most
  once. Empty input permits only size zero."
  ([values]
   (samples {} values))
  ([opts values]
   (clojure.core/let [opts (options! "samples options"
                        #{:size :min-size :max-size :replacement?} opts)
         replacement?
         (if (contains? opts :replacement?)
           (do
             (validation/require-boolean!
              ::invalid-option :replacement? (:replacement? opts))
             (:replacement? opts))
           true)
         values (vec values)
         element-count (count values)
         [min-size max-size] (sample-bounds opts element-count replacement?)]
     (if (zero? element-count)
       (just [])
       (composite-fn
        (fn [test-case]
          (if replacement?
            (draw-collection
             test-case hffi/label-list min-size max-size []
             (fn [_ selected]
               (clojure.core/let [index (hffi/generate-integer!
                            (:context test-case) (:handle test-case)
                            0 (dec element-count))]
                 [true (conj selected (nth values index))])))
            (mapv #(nth values %)
                  (draw-without-replacement
                   test-case min-size max-size element-count)))))))))

(defn- indexable-value?
  ;; Keep linear equality for foreign, lazy, and custom-comparator values.
  ;; Looking inside ordinary maps/vectors prevents a nested foreign value
  ;; from changing uniqueness when its host hash differs from Clojure's.
  [value depth]
  (or (nil? value) (boolean? value) (integer? value)
      (string? value) (keyword? value) (symbol? value)
      (and (pos? depth)
           (cond
             (vector? value) (every? #(indexable-value? % (dec depth)) value)
             (and (map? value) (not (sorted? value))
                  #?(:jank true :default (not (record? value))))
             (every? (fn [[k v]] (and (indexable-value? k (dec depth))
                                      (indexable-value? v (dec depth)))) value)
             :else false))))

(defn vector
  "Generate a vector. Options: :size, :min-size, :max-size, :unique?."
  ([elements]
   (vector {} elements))
  ([opts elements]
   (require-generator! "vector" elements)
   (clojure.core/let [[min-size max-size] (collection-bounds "vector"
                                                #{:size :min-size :max-size :unique?}
                                                opts)
         _ (when (contains? opts :unique?)
             (validation/require-boolean! ::invalid-option :unique?
                                          (:unique? opts)))
         unique? (clojure.core/boolean (:unique? opts))]
     (labelled-composite hffi/label-list [elements]
      (fn [test-case label]
        (if-not unique?
         (draw-collection test-case label min-size max-size []
                          (fn [_ result] [true (conj result (elements test-case))]))
         (clojure.core/let [[result _]
               (draw-collection
                test-case label min-size max-size [[] (when (> max-size 16) #{})]
                (fn [collection [result seen :as state]]
                  (clojure.core/let [value (elements test-case)
                        indexed? (and (some? seen) (indexable-value? value 8))
                        duplicate? (if indexed? (contains? seen value)
                                       (some #(= value %) result))]
                    (if duplicate?
                      (do (hffi/collection-reject! (:context test-case) (:handle test-case)
                                                   collection "duplicate element")
                          [false state])
                      [true [(conj result value) (when indexed? (conj seen value))]]))))]
           result)))))))

(defn- split-by-sizes [payload sizes]
  (loop [remaining (vec payload)
         sizes (seq sizes)
         chunks []]
    (if (empty? remaining)
      chunks
      (clojure.core/let [requested (or (first sizes) (count remaining))
            chunk-size (min (max 1 requested) (count remaining))]
        (recur (subvec remaining chunk-size)
               (next sizes)
               (conj chunks (subvec remaining 0 chunk-size)))))))

(defn chunkings
  "Generate vector chunks whose concatenation equals payload.

  Every chunk of a nonempty payload is nonempty. Shrinking removes planned
  splits and moves retained chunk sizes toward one."
  [payload]
  (clojure.core/let [payload (vec payload)
        size (count payload)]
    (cond
      (zero? size) (just [])
      (= 1 size) (just [payload])
      :else
      (fmap #(split-by-sizes payload %)
            (vector {:max-size (dec size)} (integer 1 size))))))

(defn list
  "Generate a Clojure list. Accepts the same options as vector."
  ([elements]
   (list {} elements))
  ([opts elements]
   (fmap #(apply clojure.core/list %)
         (vector opts elements))))

(defn- set-generator [opts empty-result elements]
  (require-generator! "set" elements)
  (clojure.core/let [[min-size max-size] (collection-bounds "set"
                                               #{:size :min-size :max-size}
                                               opts)]
    (labelled-composite hffi/label-set [elements]
     (fn [test-case label]
       (draw-collection
        test-case label min-size max-size empty-result
        (fn [collection result]
          (clojure.core/let [value (elements test-case)]
            (if (contains? result value)
              (do
                (hffi/collection-reject!
                 (:context test-case) (:handle test-case)
                 collection "duplicate element")
                [false result])
              [true (conj result value)]))))))))

(defn set
  "Generate a set. Options: :size, :min-size, and :max-size."
  ([elements]
   (set {} elements))
  ([opts elements]
   (set-generator opts #{} elements)))

(defn sorted-set
  "Generate a sorted set. Accepts the same options as set."
  ([elements]
   (sorted-set {} elements))
  ([opts elements]
   ;; Keep the mapped span used by existing sorted collection generators.
   (fmap identity (set-generator opts (clojure.core/sorted-set) elements))))

(defn- map-generator [opts empty-result keys values]
  (require-generator! "map keys" keys)
  (require-generator! "map values" values)
  (clojure.core/let [[min-size max-size] (collection-bounds "map"
                                               #{:size :min-size :max-size}
                                               opts)]
    (labelled-composite hffi/label-map [keys values]
     (fn [test-case label]
       (draw-collection
        test-case label min-size max-size empty-result
        (fn [collection result]
          (clojure.core/let [key (keys test-case)]
            (if (contains? result key)
              (do
                (hffi/collection-reject!
                 (:context test-case) (:handle test-case)
                 collection "duplicate key")
                [false result])
              [true (assoc result key (values test-case))]))))))))

(defn map
  "Generate a map. Options: :size, :min-size, and :max-size."
  ([keys values]
   (map {} keys values))
  ([opts keys values]
   (map-generator opts {} keys values)))

(defn sorted-map
  "Generate a sorted map. Accepts the same options as map."
  ([keys values]
   (sorted-map {} keys values))
  ([opts keys values]
   ;; Keep the mapped span used by existing sorted collection generators.
   (fmap identity (map-generator opts (clojure.core/sorted-map) keys values))))

(defn hmap
  "Generate a map with fixed keys and a distinct generator for each value."
  [generators-by-key]
  (when-not (map? generators-by-key)
    (invalid-option "hmap requires a map of generators"
                    {:value generators-by-key}))
  (clojure.core/let [map-keys (vec (keys generators-by-key))]
    (fmap #(zipmap map-keys %)
          (tuple* (mapv generators-by-key map-keys)))))

(defmacro let
  "Like clojure.core/let, drawing right-hand sides tagged as generators.

  Ordinary expressions remain ordinary values, so later bindings can depend
  on values drawn by earlier bindings. Wrap a custom generator function with
  composite-fn so this macro can distinguish it from a function value."
  [binding-forms & body]
  (when-not (and (vector? binding-forms) (even? (count binding-forms)))
    (throw #?(:cljr
              (System.ArgumentException.
               "hegel.generator/let requires an even binding vector")
              :jank
              (ex-info "hegel.generator/let requires an even binding vector"
                       {:type ::invalid-bindings})
              :cljs
              (ex-info "hegel.generator/let requires an even binding vector"
                       {:type ::invalid-bindings})
              :default
              (IllegalArgumentException.
               "hegel.generator/let requires an even binding vector"))))
  (clojure.core/let
   [expanded
    (reduce
     (fn [result [lhs rhs]]
       (clojure.core/let [temporary (gensym "generated__")]
         (into result
               [temporary rhs
                lhs `(if (hegel.generator/generator? ~temporary)
                       (hegel.core/draw! ~temporary ~(pr-str lhs))
                       ~temporary)])))
     []
     (partition 2 binding-forms))]
   `(clojure.core/let [~@expanded]
      ~@body)))
