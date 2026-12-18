(ns hegel.ffi.backend
  "Selected runtime implementation of the small native boundary."
  ;; On JVM Clojure, impl is aliased after the ns form (see below).
  {:clj-kondo/config '{:linters {:unresolved-namespace {:exclude [impl]}}}}
  (:require [hegel.host :as host]
            #?(:clj [clojure.java.io :as io])
            #?(:cljr [hegel.ffi.clr :as impl]
               :jolt [hegel.ffi.jolt :as impl]
               :bb [hegel.ffi.babashka :as impl]
               :jank [hegel.ffi.jank-backend :as impl]
               :cljs [hegel.ffi.koffi :as impl])))

#?(:bb nil
   :jolt nil
   :clj
   ;; JVM Clojure uses babashka.ffi when it is on the classpath. A
   ;; ClojureScript build loads this namespace on the JVM only to expand
   ;; jolt-hegel's macros, so without babashka.ffi it gets a backend whose
   ;; native operations throw. Aliased here, after the ns form, because the
   ;; choice depends on the classpath.
   (def ^:private babashka-ffi?
     (boolean (some io/resource ["babashka/ffi.clj" "babashka/ffi.cljc"
                                 "babashka/ffi__init.class"]))))

#?(:bb nil
   :jolt nil
   :clj (if babashka-ffi?
          (require '[hegel.ffi.babashka :as impl])
          (require '[hegel.ffi.unavailable :as impl])))

(def available?
  "False when native calls cannot work in this process at all: JVM Clojure
  without babashka.ffi, as when a ClojureScript build expands macros."
  #?(:bb true :jolt true :clj babashka-ffi? :default true))

(defn load! [library-path] (impl/load! library-path))
(defn function
  ([function-id] (impl/function function-id))
  ([function-id route]
   #?(:jolt (impl/function function-id route)
      :default (throw (ex-info "the selected native backend has no alternate call routes"
                               {:function function-id :route route})))))
(defn layout [type-id] (impl/layout type-id))
(defn with-native-scope [call] (impl/with-native-scope call))
(defn with-output-callback [callback call]
  (impl/with-output-callback callback call))

(def null impl/null)
(defn null? [pointer] (impl/null? pointer))
(defn alloc [size] (impl/alloc size))
(defn free [pointer] (impl/free pointer))
(defn sizeof [type] (impl/sizeof type))
(defn read-value
  ([pointer type] (impl/read-value pointer type))
  ([pointer type offset] (impl/read-value pointer type offset)))
(defn write-value [pointer type offset value]
  (impl/write-value pointer type offset value))
(defn read-array [pointer length] (impl/read-array pointer length))
(defn write-array [pointer value] (impl/write-array pointer value))
(defn read-utf8 [pointer length] (impl/read-utf8 pointer length))

(defn alloc-utf8
  "Return [pointer byte-count] for one UTF-8 copy. The caller frees the pointer.
  Present empty strings have a non-NULL pointer and a zero byte count."
  [text]
  #?(:jolt (impl/alloc-utf8 text)
     :jank (impl/alloc-utf8 text)
     :cljs (impl/alloc-utf8 text)
     :default
     (let [bytes #?(:cljr (.GetBytes System.Text.Encoding/UTF8 text)
                    :default (.getBytes ^String text "UTF-8"))
           n (alength bytes)
           pointer (alloc (max 1 n))]
       (host/try-catch-all
        (do (write-array pointer bytes) [pointer n])
        error
        (do (free pointer) (throw error))))))

(defn native->string [pointer] (impl/native->string pointer))
(defn layout-size [layout] (impl/layout-size layout))
(defn read-field [pointer layout path] (impl/read-field pointer layout path))
(defn write-field [pointer layout path value]
  (impl/write-field pointer layout path value))
(defn by-value [pointer layout] (impl/by-value pointer layout))
