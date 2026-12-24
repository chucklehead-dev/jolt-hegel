(ns hegel.ffi.koffi
  "JavaScript implementation of the narrow native boundary, through koffi.

  Runs on Node (and so nbb), where koffi loads the same libhegel C ABI as the
  other hosts. Signatures and layouts are derived from hegel/abi.edn.

  Koffi 3 represents pointers as BigInt addresses and NULL as nil, so pointer
  arithmetic is BigInt addition. Memory comes from koffi's malloc and is
  released explicitly, as in the Jolt backend.

  JavaScript numbers are exact only up to 2^53. 64-bit values that koffi
  returns as BigInt are converted to the nearest Number, and UINT64_MAX,
  which reads as 2^64 once it is a Number, is passed back as UINT64_MAX."
  (:require [hegel.abi :as abi]
            ["koffi$default" :as koffi]))

;; Called as methods of a ^js-tagged value so that advanced compilation keeps
;; their names under any ClojureScript compiler, not only shadow-cljs.
(def ^:private ^js koffi-js koffi)

(def ^:private two-64 (js/Math.pow 2 64))

(defn- scalar-type [type-id]
  (case type-id
    (:c/void :void) "void"
    ;; libhegel's public C wrapper accepts and returns one-byte numeric flags.
    (:c/bool :c/uint8 :uint8) "uint8_t"
    (:c/int8 :int8) "int8_t"
    (:c/int16 :int16) "int16_t"
    (:c/uint16 :uint16) "uint16_t"
    (:c/int32 :int32 :int) "int32_t"
    (:c/uint32 :uint32 :uint) "uint32_t"
    (:c/int64 :int64) "int64_t"
    (:c/uint64 :uint64) "uint64_t"
    (:c/size :size_t) "size_t"
    (:c/float :float) "float"
    (:c/double :double) "double"
    (:c/string :pointer) "void *"
    nil))

(declare native-type)

(defonce ^:private struct-types* (atom {}))

(defn- struct-type [type-id descriptor]
  (or (get @struct-types* type-id)
      (let [fields (get-in descriptor [:types type-id :fields])
            spec (reduce (fn [o {field-name :name field-type :type}]
                           (doto o
                             (aset (name field-name)
                                   (native-type field-type descriptor))))
                         #js {}
                         fields)
            t (.struct koffi-js spec)]
        (swap! struct-types* assoc type-id t)
        t)))

(defn native-type [type descriptor]
  (cond
    (vector? type)
    (let [[kind target] type]
      (case kind
        :pointer "void *"
        :by-value (native-type target descriptor)
        (throw (ex-info "unsupported koffi ABI type form" {:type type}))))

    (scalar-type type) (scalar-type type)

    :else
    (case (get-in descriptor [:types type :kind])
      :opaque (throw (ex-info "opaque values must be passed through pointers"
                              {:type type}))
      :struct (struct-type type descriptor)
      :function-pointer "void *"
      (throw (ex-info "unsupported koffi ABI type"
                      {:type type
                       :descriptor (get-in descriptor [:types type])})))))

(defn- bigint? [value] (and (some? value) (identical? js/BigInt (.-constructor value))))

(defn- from-native [value]
  (if (bigint? value) (js/Number value) value))

(def ^:private two-63 (js/Math.pow 2 63))
(def ^:private uint64-max (js/BigInt "18446744073709551615"))
(def ^:private int64-max (js/BigInt "9223372036854775807"))
(def ^:private int64-min (js/BigInt "-9223372036854775808"))

;; A double cannot hold INT64_MAX or UINT64_MAX: both round up to the next
;; power of two, which is outside the C type and would wrap to its minimum.
;; Every double at or past that power can only be such a rounded maximum, so
;; it is passed as the exact maximum. Other doubles are exact integers already.
(defn- to-unsigned-64 [value]
  (cond
    (bigint? value) value
    (and (number? value) (not (js/Number.isFinite value)))
    (throw (ex-info "unsigned 64-bit integer argument must be finite"
                    {:type ::invalid-integer :value value}))
    (and (number? value) (>= value two-64)) uint64-max
    (and (number? value) (> value 9007199254740991)) (js/BigInt value)
    :else value))

(defn- to-signed-64 [value]
  (cond
    (bigint? value) value
    (not (number? value)) value
    (not (js/Number.isFinite value))
    (throw (ex-info "signed 64-bit integer argument must be finite"
                    {:type ::invalid-integer :value value}))
    (>= value two-63) int64-max
    (< value (- two-63)) int64-min
    (or (> value 9007199254740991) (< value -9007199254740991)) (js/BigInt value)
    :else value))

(defn- coerce-argument [type value]
  (cond
    (contains? #{:c/uint64 :c/size} type) (to-unsigned-64 value)
    (= :c/int64 type) (to-signed-64 value)
    (= :c/bool type) (if (boolean? value) (if value 1 0) value)
    :else value))

(defn capability [_function-id function descriptor]
  (try
    (doseq [t (conj (:args function) (:return function))]
      (native-type t descriptor))
    {:status :supported :route :js/koffi}
    (catch :default error
      {:status :unsupported
       :route :js/koffi
       :reason (ex-message error)
       :data (ex-data error)})))

(def backend
  {:id :koffi
   :check-signature capability})

(defonce ^:private library* (atom nil))
(defonce ^:private functions* (atom nil))

(defn- by-value-return? [function]
  (let [return (:return function)]
    (and (vector? return) (= :by-value (first return)))))

(defn- make-binding [^js library function descriptor]
  (let [args (:args function)
        ^js raw (.func library (:symbol function)
                   (native-type (:return function) descriptor)
                   (into-array (map #(native-type % descriptor) args)))
        expected (count args)
        check-arity! (fn [values]
                       (when-not (= expected (count values))
                         (throw (ex-info (str "libhegel function " (:symbol function)
                                              " expects " expected " args, got "
                                              (count values))
                                         {:type ::wrong-arity
                                          :symbol (:symbol function)}))))
        invoke-raw (fn [values]
                     (check-arity! values)
                     (.apply raw nil (into-array (map coerce-argument args values))))]
    (if (by-value-return? function)
      (let [return-type (native-type (:return function) descriptor)]
        ;; By-value returns write into a caller-provided destination first.
        (fn [destination & values]
          (.encode koffi-js destination return-type (invoke-raw (vec values)))))
      (fn [& values] (from-native (invoke-raw (vec values)))))))

(defn load! [library-path]
  (or @functions*
      (let [descriptor (abi/validate!)
            coverage (abi/check-backend backend descriptor)]
        (when-not (:supported? coverage)
          (throw (ex-info "koffi cannot express the canonical libhegel ABI"
                          coverage)))
        (let [library (.load koffi-js library-path)
              bindings (into {}
                             (map (fn [[function-id function]]
                                    [function-id (make-binding library function descriptor)]))
                             (:functions descriptor))]
          (reset! library* library)
          (reset! functions* bindings)
          (abi/register-backend-report! coverage)
          bindings))))

(defn function [function-id]
  (or (get @functions* function-id)
      (throw (ex-info "koffi libhegel bindings are not loaded"
                      {:function function-id}))))

(def null nil)
(defn null? [pointer] (or (nil? pointer) (and (bigint? pointer) (zero? (js/Number pointer)))))

(defn with-native-scope [call] (call))

(def ^:private output-proto
  (delay (.proto koffi-js "void hegel_output_callback(void *, void *, size_t)")))

(defn with-output-callback
  "Keep a synchronous output callback registered for the full lexical call."
  [callback call]
  (let [registered (.register koffi-js (fn [_user-data data length]
                                     (callback data (from-native length)))
                                   (.pointer koffi-js @output-proto))]
    (try
      (call registered)
      (finally (.unregister koffi-js registered)))))

(defn alloc [size] (.alloc koffi-js "uint8_t" (max 1 size)))
(defn free [pointer] (when-not (null? pointer) (.free koffi-js pointer)))

(defn- type-name [type]
  (if (string? type) type (or (scalar-type type) (throw (ex-info "unknown native type" {:type type})))))

(defn sizeof [type] (.sizeof koffi-js (type-name type)))

(defn read-value
  ([pointer type] (read-value pointer type 0))
  ([pointer type offset]
   (from-native (.decode koffi-js pointer offset (type-name type)))))

(defn write-value [pointer type offset value]
  (.encode koffi-js pointer offset (type-name type)
                (case (type-name type)
                  ("uint64_t" "size_t") (to-unsigned-64 value)
                  "int64_t" (to-signed-64 value)
                  value)))

(defn read-array
  "Copy `length` bytes into a vector of signed bytes, like a JVM byte[]."
  [pointer length]
  (if (zero? length)
    []
    (vec (js/Array.from (js/Int8Array. (.view koffi-js pointer length))))))

(defn write-array [pointer value]
  (let [n (count value)]
    (when (pos? n)
      (.set (js/Uint8Array. (.view koffi-js pointer n))
            (js/Uint8Array.from (into-array value))))))

(defn read-utf8 [pointer length]
  (if (zero? length)
    ""
    (.decode (js/TextDecoder. "utf-8") (js/Uint8Array. (.view koffi-js pointer length)))))

(defn alloc-utf8
  "Return [pointer byte-count] for one UTF-8 copy. The caller frees the pointer."
  [text]
  (let [bytes (.encode (js/TextEncoder.) text)
        n (.-length bytes)
        pointer (alloc (max 1 n))]
    (when (pos? n)
      (.set (js/Uint8Array. (.view koffi-js pointer n)) bytes))
    [pointer n]))

(defn native->string [pointer] (.decode koffi-js pointer "char *"))

;; A layout is the koffi struct type for a descriptor type.
(defn layout [type-id] (native-type type-id (abi/descriptor)))
(defn layout-size [layout] (.sizeof koffi-js layout))

(defn- field-place
  "Return [offset koffi-type] for a field path within a struct layout."
  [layout path]
  (reduce (fn [[offset t] field]
            (let [members (.-members (.type koffi-js t))
                  ^js member (aget members (name field))]
              (when-not member
                (throw (ex-info "unknown struct field" {:field field :path path})))
              [(+ offset (.-offset member)) (.-type member)]))
          [0 layout]
          path))

(defn read-field [pointer layout path]
  (let [[offset t] (field-place layout path)]
    (from-native (.decode koffi-js pointer offset t))))

(defn write-field [pointer layout path value]
  (let [[offset t] (field-place layout path)
        tname (.-name (.type koffi-js t))]
    (.encode koffi-js pointer offset t
                  (case tname
                    ("uint64_t" "size_t" "unsigned long" "ulong" "uint64") (to-unsigned-64 value)
                    ("int64_t" "long" "int64") (to-signed-64 value)
                    value))))

(defn by-value
  "Copy a descriptor-derived aggregate from native memory to the JS object
  koffi passes by value."
  [pointer layout]
  (.decode koffi-js pointer layout))
