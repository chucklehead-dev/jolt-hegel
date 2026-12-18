(ns hegel.host
  "Small host seam for resources and process identity."
  #?(:cljs (:require-macros [hegel.host]))
  (:require [clojure.string :as str]
            #?(:jolt [clojure.java.io :as io])
            #?(:jolt [jolt.host :as jolt-host]
               :bb [clojure.java.io :as io]
               :jank [hegel.host.jank-host :as jank-host]
               :clj [clojure.java.io :as io]
               :org.babashka/nbb [nbb.classpath :as nbb-classpath])
            #?(:cljs ["fs" :as fs])
            #?(:cljs ["path" :as node-path])))

(defn runtime []
  #?(:cljr :clr
     :jolt :jolt
     :bb :bb
     :jank :jank
     :org.babashka/nbb :nbb
     :cljs :cljs
     :clj :jvm))

(defmacro try-catch-all
  "Evaluate `try-form`, catching the broad throwable type for the active host.

  Catch types are compiler syntax and cannot be selected through a runtime
  value. This macro keeps that target distinction in the host seam while
  expanding to an ordinary zero-overhead `try`/`catch`. `try-form` is exactly
  one protected form; use `do` or `let` when it contains multiple steps."
  [try-form binding & catch-forms]
  (list 'try
        try-form
        (list* 'catch
               ;; Compiled ClojureScript expands macros in Clojure on the JVM,
               ;; so the target comes from the compiler's environment, which
               ;; carries :ns only when compiling ClojureScript.
               (if (:ns &env)
                 :default
                 #?(:cljr 'System.Exception
                    :jank 'cpp/jank.runtime.object_ref
                    :cljs :default
                    :default 'Throwable))
               binding
               catch-forms)))

(defmacro embedded-resource-text
  "The text of a resource. Compiled ClojureScript has no classpath at run
  time, so there the resource is read when the form is compiled and embedded
  in the output; other hosts, nbb included, read it when the form runs.
  `resource-name` must be a literal string."
  [resource-name]
  (if (:ns &env)
    #?(:org.babashka/nbb `(resource-text ~resource-name)
       :clj (if-let [resource (io/resource resource-name)]
              (slurp resource)
              (throw (ex-info (str "resource not found: " resource-name)
                              {:type ::resource-not-found :resource resource-name})))
       :default `(resource-text ~resource-name))
    `(resource-text ~resource-name)))

(defn throwable?
  "True when `value` is a throwable value on the active host.

  jank currently exposes exceptions through `ex-data` rather than a distinct
  public throwable class, so that host recognizes returned `ex-info` values."
  [value]
  #?(:cljr (instance? System.Exception value)
     :jank (some? (ex-data value))
     :cljs (instance? js/Error value)
     :default (instance? Throwable value)))

(defn unwrap-error
  "The error user code threw. nbb wraps an error that leaves interpreted code
  through a JavaScript caller, such as a promise callback, in a :sci/error
  carrying the original as its cause."
  [e]
  (let [cause (ex-cause e)]
    (if (and cause (= :sci/error (:type (ex-data e))))
      (recur cause)
      e)))

(defn getenv [name]
  #?(:cljr (System.Environment/GetEnvironmentVariable name)
     :jank (jank-host/getenv name)
     :cljs (aget (.-env js/process) name)
     :default (System/getenv name)))

(defn current-directory []
  #?(:cljr (System.IO.Directory/GetCurrentDirectory)
     :jank (jank-host/current-directory)
     :cljs (js/process.cwd)
     :default (System/getProperty "user.dir")))

(defn absolute-path?
  "Recognize POSIX-rooted, Windows-rooted/UNC, and drive-rooted paths
  independently of the current host operating system."
  [path]
  (or (str/starts-with? path "/")
      (str/starts-with? path "\\")
      (and (<= 3 (count path))
           (= \: (nth path 1))
           (let [drive (nth path 0)
                 separator (nth path 2)]
             (and (str/includes?
                   "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
                   (str drive))
                  (or (= \/ separator)
                      (= \\ separator)))))))

(defn parent-path
  "Return the lexical parent before the final slash or backslash, or nil."
  [path]
  (let [index (max (or (str/last-index-of path "/") -1)
                   (or (str/last-index-of path "\\") -1))]
    (cond
      (neg? index) nil
      (zero? index) (subs path 0 1)
      ;; Retain the separator for both a drive root and the direct child of
      ;; one: C:/src -> C:/ and C:\src -> C:\.
      (and (= 2 index)
           (= \: (nth path 1))
           (or (= \/ (nth path 2))
               (= \\ (nth path 2))))
      (subs path 0 (inc index))
      ;; UNC shares are roots, not children of their server names.
      (and (str/starts-with? path "\\\\")
           (= index (str/index-of path "\\" 2)))
      path
      :else (subs path 0 index))))

(defn join-path
  "Join a parent and relative child while preserving the parent's separator
  style. An empty component is an identity."
  [parent child]
  (cond
    (empty? parent) child
    (empty? child) parent
    :else
    (str parent
         (when-not (or (str/ends-with? parent "/")
                       (str/ends-with? parent "\\"))
           (if (str/includes? parent "\\") \\ \/))
         child)))

(defn os-name []
  #?(:cljr (cond
             (System.OperatingSystem/IsWindows) "Windows"
             (System.OperatingSystem/IsLinux) "Linux"
             (System.OperatingSystem/IsMacOS) "macOS"
             :else (System.Runtime.InteropServices.RuntimeInformation/OSDescription))
     :jank (jank-host/os-name)
     :cljs (case (.-platform js/process)
             "win32" "Windows"
             "linux" "Linux"
             "darwin" "Mac OS X"
             (.-platform js/process))
     :default (System/getProperty "os.name")))

(defn nano-time []
  #?(:cljr (* 1000000 (System.Environment/TickCount64))
     :jank (jank-host/nano-time)
     :cljs (js/Number (js/process.hrtime.bigint))
     :default (System/nanoTime)))

(defn current-time-millis []
  #?(:cljr (.ToUnixTimeMilliseconds (System.DateTimeOffset/UtcNow))
     :jank (jank-host/current-time-millis)
     :cljs (js/Date.now)
     :default (System/currentTimeMillis)))

#?(:jolt
   (defn- jolt-resource-path
     ([resource-name] (jolt-resource-path resource-name true))
     ([resource-name include-nested?]
      (some (fn [root]
              (let [direct (join-path root resource-name)
                    nested (join-path (join-path root "resources") resource-name)]
                (cond
                  (.isFile (java.io.File. direct)) direct
                  (and include-nested? (.isFile (java.io.File. nested))) nested
                  :else nil)))
            (jolt-host/source-roots)))))

#?(:jolt
   (defn- jolt-resource [resource-name]
     (let [resource (io/resource resource-name)]
       ;; Jolt 0.8.1 absolutizes source resources into file: URLs, but its URL
       ;; reader prefixes Windows drive paths with user.dir a second time.
       ;; For file resources only, retain the direct source path in resolver
       ;; order. Never replace an embedded (jar:) hit with a filesystem copy,
       ;; and never catch read errors to fall back to a different resource.
       (if (and resource
                (str/starts-with? (os-name) "Windows")
                (= "file" (.getProtocol resource)))
         (or (jolt-resource-path resource-name false) resource)
         resource))))

#?(:org.babashka/nbb
   (defn- js-source-roots []
     (remove str/blank? (str/split (or (nbb-classpath/get-classpath) "")
                                  (re-pattern (.-delimiter node-path)))))
   :cljs
   (defn- js-source-roots [] []))

#?(:cljs
   (defn- js-resource-path
     "Find a resource under a source root, or under the `resources` directory
     beside one, on nbb's classpath. Other JavaScript builds would need to
     embed resources at compile time, which jolt-hegel does not do yet."
     [resource-name]
     (let [roots (js-source-roots)]
       (some (fn [root]
               (let [direct (join-path root resource-name)
                     nested (join-path (join-path (or (parent-path root) ".") "resources")
                                       resource-name)]
                 (cond
                   (.existsSync fs direct) direct
                   (.existsSync fs nested) nested
                   :else nil)))
             roots))))

(defn- read-text [source]
  #?(:cljs (.readFileSync fs source "utf8")
     :default (slurp source)))

(defn- resource-text* [resource-name resolver fallback]
  (if-let [resource (resolver resource-name)]
    (read-text resource)
    (if-let [path (and fallback (fallback resource-name))]
      (read-text path)
      (throw (ex-info (str "resource not found: " resource-name)
                      {:type ::resource-not-found
                       :resource resource-name})))))

(defn resource-text
  "Read a classpath/source-root resource as text, or throw without loading any
  native library."
  [resource-name]
  #?(:cljr
     (if-let [resource (clojure.lang.RT/FindFile resource-name)]
       (slurp (.FullName resource))
       (throw (ex-info (str "resource not found: " resource-name)
                       {:type ::resource-not-found
                        :resource resource-name})))

     :jolt
     (resource-text* resource-name jolt-resource jolt-resource-path)

     :bb
     (resource-text* resource-name io/resource nil)

     :cljs
     (resource-text* resource-name js-resource-path nil)

     :jank
     (throw (ex-info (str "resource lookup is not available on jank: " resource-name)
                     {:type ::resource-not-found
                      :resource resource-name}))

     :clj
     (resource-text* resource-name io/resource nil)))
