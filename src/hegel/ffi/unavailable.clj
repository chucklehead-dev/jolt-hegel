(ns hegel.ffi.unavailable
  "Stand-in JVM backend for a classpath without babashka.ffi.

  ClojureScript compilers such as shadow-cljs load jolt-hegel's macro
  namespaces in Clojure on the JVM, which loads hegel.ffi there too. Those
  builds never call libhegel from the JVM, so they need not carry
  babashka.ffi. Loading succeeds and binds every function, so hegel.ffi
  loads; calling any native function throws.")

(defn- unavailable [operation]
  (throw (ex-info (str "libhegel is not available on this JVM: babashka.ffi is "
                       "not on the classpath (add org.babashka/ffi, as the :jvm "
                       "alias does)")
                  {:type :hegel.ffi/backend-unavailable :operation operation})))

(def null nil)
(defn null? [pointer] (nil? pointer))

(defn load! [_] nil)
(defn function [function-id]
  (fn [& _] (unavailable function-id)))
(defn layout [type-id] {::unavailable type-id})
(defn with-native-scope [call] (call))
(defn with-output-callback [_ _] (unavailable 'with-output-callback))
(defn alloc [_] (unavailable 'alloc))
(defn free [_] (unavailable 'free))
(defn sizeof [_] (unavailable 'sizeof))
(defn read-value ([_ _] (unavailable 'read-value)) ([_ _ _] (unavailable 'read-value)))
(defn write-value [_ _ _ _] (unavailable 'write-value))
(defn read-array [_ _] (unavailable 'read-array))
(defn write-array [_ _] (unavailable 'write-array))
(defn read-utf8 [_ _] (unavailable 'read-utf8))
(defn native->string [_] (unavailable 'native->string))
(defn layout-size [_] (unavailable 'layout-size))
(defn read-field [_ _ _] (unavailable 'read-field))
(defn write-field [_ _ _ _] (unavailable 'write-field))
(defn by-value [_ _] (unavailable 'by-value))
