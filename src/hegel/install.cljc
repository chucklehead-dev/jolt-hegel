(ns hegel.install
  "Install pinned native dependencies for a jolt-hegel Git dependency.

  This namespace lives on the normal source path. Consumers activate whichever
  alias contains the dependency, for example
  `jolt -A:test -m hegel.install`; repository aliases are not inherited."
  (:require [clojure.string :as str]
            [hegel.host :as host]
            [hegel.install.backend :as install-backend]
            [hegel.native :as native]
            [hegel.version :as version]))

(def ^:private libhegel-release-base
  (str "https://github.com/hegeldev/hegel/releases/download/libhegel/"
       version/libhegel-version))

(def ^:private libhegel-assets
  {[:linux "amd64"]
   {:name "libhegel-linux-amd64.so"
    :sha256 "765bdc34e5155bf09ccd73dd66c984c126d5a46a336a76e9d5f0f0deedb4d770"}

   [:linux "arm64"]
   {:name "libhegel-linux-arm64.so"
    :sha256 "e1a82d5a8eefe73f423851f74c69368e5f146b18eac8f2d44abb9189c80d04a1"}

   [:darwin "arm64"]
   {:name "libhegel-darwin-arm64.dylib"
    :sha256 "2f9fb57b0978d35dc50f9c92068d1107d8ed87d0da06be2154590a3ad0083821"}

   [:windows "amd64"]
   {:name "libhegel-windows-amd64.dll"
    :sha256 "3cc91fe9b5ab2af098fe45fedfd5854db06f54e55f1b85447bccc27b5011c7c7"}

   [:windows "arm64"]
   {:name "libhegel-windows-arm64.dll"
    :sha256 "0116bb88f6abd6966ff21902bfa910c267c8a75097ef5c049faf0bbd2d0b5de6"}})

(def ^:private libhegel-static-assets
  {[:linux "amd64"] {:name "libhegel-linux-amd64.a"
                     :sha256 "86e52f1f660af063a0903a3e348ec3442bc61e4ae32da2afe08e5db3093e22eb"}
   [:linux "arm64"] {:name "libhegel-linux-arm64.a"
                     :sha256 "88989dff86dc9d7a0b24fe4f9d0c7a3b503b8aeffcd61304249ce3e7d1f04ba0"}
   [:darwin "arm64"] {:name "libhegel-darwin-arm64.a"
                      :sha256 "86ef3a8673579665f62bfd9095ff0cd8c450682438325b69d98d29fcb68fd689"}})

(def ^:private jolt? (= :jolt (host/runtime)))

(defn- nonblank [value]
  (when-not (str/blank? value)
    value))

(defn- property [name]
  (nonblank (install-backend/property name)))

(defn- normalize-architecture [machine]
  (case (some-> machine str/trim str/lower-case)
    ("x86_64" "amd64" "x64") "amd64"
    ("aarch64" "arm64") "arm64"
    nil))

(defn- uname-machine []
  (nonblank (install-backend/uname-machine)))

(defn architecture
  "Return the release architecture name for the current Jolt process."
  []
  (let [{:keys [os]} (native/platform)
        candidates [(native/nonblank-env "HEGEL_NATIVE_ARCH")
                    (native/nonblank-env "HEGEL_LIBHEGEL_ARCH")
                    (property "os.arch")
                    (native/nonblank-env "RUNNER_ARCH")
                    (native/nonblank-env "PROCESSOR_ARCHITECTURE")
                    (native/nonblank-env "HOSTTYPE")
                    (when-not (= :windows os) (uname-machine))]
        architecture (some normalize-architecture candidates)]
    (or architecture
        (throw
         (ex-info
          (str "jolt-hegel has no native release mapping for architecture "
               (pr-str (first (remove str/blank? candidates))))
          {:type ::unsupported-architecture
           :candidates candidates})))))

(defn- path-exists? [path]
  (install-backend/path-exists? path))

(defn- directory? [path]
  (install-backend/directory? path))

(defn- regular-file? [path]
  (and (path-exists? path) (not (directory? path))))

(defn- ensure-directory! [path]
  (when-not (or (directory? path)
                (install-backend/mkdirs! path)
                ;; Another installer may have created it after our first
                ;; check; mkdirs returning false does not mean it is absent.
                (directory? path))
    (throw
     (ex-info (str "could not create " path)
              {:type ::directory-failed
               :path path})))
  path)

(defn- require-file! [description path]
  (when-not (regular-file? path)
    (throw
     (ex-info (str description " does not exist: " path)
              {:type ::missing-file
               :description description
               :path path})))
  path)

(defn- version-source-path []
  (native/join-path
   (native/join-path native/project-root-path "src")
   "hegel/version.cljc"))

(defn- source-jolt-hegel-version []
  (let [path (require-file! "jolt-hegel version source"
                            (version-source-path))
        ;; The declaration is single-line; avoid inline DOTALL syntax, which
        ;; current jank irregex rejects while compiling this shared namespace.
        match (re-find
               #"\(def\s+jolt-hegel-version\s+\"[^\"]*\"\s+\"([^\"]+)\"\s*\)"
               (install-backend/read-text path))]
    (or (second match)
        (throw
         (ex-info (str "could not read jolt-hegel version from " path)
                  {:type ::invalid-version-source
                   :path path})))))

(defn verify-source-version!
  "On Jolt, fail when AOT code came from a different release than the resolved
  source checkout. Other hosts do not AOT dependency namespaces and therefore
  return the loaded version without assuming the consumer's working directory
  is the dependency checkout."
  []
  (let [loaded version/jolt-hegel-version]
    (if-not jolt?
      loaded
      (let [source (source-jolt-hegel-version)]
        (when-not (= loaded source)
          (throw
           (ex-info
            (str "Jolt loaded jolt-hegel " loaded
                 " from a stale AOT cache, but the resolved source checkout is "
                 source ". Set JOLT_CACHE_DIR to a fresh directory keyed by the "
                 "pinned release SHA and rerun the install and test commands.")
            {:type ::stale-aot-cache
             :loaded-version loaded
             :source-version source
             :source-path (version-source-path)
             :jolt-cache-directory
             (native/nonblank-env "JOLT_CACHE_DIR")})))
        source))))

(defn- delete-if-present! [path]
  (when (and (path-exists? path)
             (not (install-backend/delete-file! path)))
    (throw
     (ex-info (str "could not remove " path)
              {:type ::delete-failed
               :path path}))))

(defn- cleanup-on-error! [path]
  (host/try-catch-all
   (do (delete-if-present! path) nil)
   cleanup-error
   cleanup-error))

(defn- download! [url path]
  (println "native: downloading" url)
  (delete-if-present! path)
  (host/try-catch-all
   (do
     (install-backend/download! (:os (native/platform)) url path)
     (require-file! "download" path))
   cause
   (let [cleanup-error (cleanup-on-error! path)]
     (throw
      (ex-info (str "failed to download " url
                    (when-let [hint (:hegel.install/download-hint (ex-data cause))] (str ". " hint)))
               (cond-> {:type ::download-failed
                        :url url
                        :path path
                        :cause cause}
                 cleanup-error (assoc :cleanup-error cleanup-error)))))))

(defn- file-sha256 [path]
  (when (regular-file? path)
    (install-backend/sha256 (:os (native/platform)) path)))

(defn- checksum-matches? [path expected]
  (let [actual (file-sha256 path)]
    (and (some? actual) (= expected actual))))

(defn- verify-file! [path expected]
  (let [actual (file-sha256 path)]
    (when-not (and (some? actual) (= expected actual))
      (throw
       (ex-info (str "SHA-256 mismatch for " path)
                {:type ::checksum-mismatch
                 :expected expected
                 :actual actual
                 :path path})))
    path))

(defn- replace-file! [source target expected]
  ;; Never remove the target first. Some hosts atomically replace it; others
  ;; refuse an existing destination. A matching concurrent winner is success
  ;; in either case, but a mismatching target must survive a failed publish.
  (let [result (host/try-catch-all
                {:published? (install-backend/rename-file! source target)}
                cause
                {:published? false :cause cause})]
    (when-not (or (:published? result)
                  (checksum-matches? target expected))
      (throw
       (ex-info (str "could not publish verified download to " target
                     "; existing target was not removed")
                (cond-> {:type ::replace-failed
                         :source source
                         :path target}
                  (:cause result) (assoc :cause (:cause result))))))
    target))

(defn- download-verified! [url target expected]
  (let [staged (str target ".download-" (random-uuid))]
    (download! url staged)
    (host/try-catch-all
     (do
       (verify-file! staged expected)
       (replace-file! staged target expected)
       ;; A host that refuses replacement may have accepted another verified
       ;; winner. Its own staging file still belongs to this invocation.
       (delete-if-present! staged))
     cause
     (let [cleanup-error (cleanup-on-error! staged)]
       (when cleanup-error
         (throw (ex-info (ex-message cause)
                         (assoc (or (ex-data cause) {})
                                :cleanup-error cleanup-error)
                         cause)))
       (throw cause)))
    (println "native: verified" target "(sha256" expected ")")
    target))

(defn fetch-libhegel!
  "Fetch and verify the libhegel release pinned by hegel.version."
  []
  (verify-source-version!)
  (if (native/nonblank-env "HEGEL_LIBHEGEL_LIBRARY")
    (do
      (require-file! "HEGEL_LIBHEGEL_LIBRARY" native/library-path)
      (println "libhegel: using" native/library-path
               "(HEGEL_LIBHEGEL_LIBRARY)")
      native/library-path)
    (let [{:keys [os]} (native/platform)
          architecture (architecture)
          asset (get libhegel-assets [os architecture])]
      (when-not asset
        (throw
         (ex-info
          (str "libhegel v" version/libhegel-version
               " has no prebuilt release for " (name os) "/" architecture
               "; set HEGEL_LIBHEGEL_LIBRARY to a local build")
          {:type ::unavailable-libhegel-release
           :os os
           :architecture architecture})))
      (ensure-directory! native/cache-directory-path)
      (let [{:keys [name sha256]} asset
            url (str (or (native/nonblank-env "HEGEL_LIBHEGEL_RELEASE_BASE")
                         libhegel-release-base)
                     "/" name)]
        (if (checksum-matches? native/library-path sha256)
          (do
            (println "libhegel: already verified" native/library-path
                     "(sha256" sha256 ")")
            native/library-path)
          (download-verified! url native/library-path sha256))))))

(defn setup!
  "Install the libhegel release pinned by hegel.version."
  []
  (verify-source-version!)
  {:libhegel (fetch-libhegel!)})

(defn- print-paths! []
  (verify-source-version!)
  (println "project-root:" native/project-root-path)
  (println "cache-directory:" native/cache-directory-path)
  (println "libhegel:" native/library-path)
  nil)

(defn setup-packaged!
  "Materialize verified artifacts at the paths declared by packaging/jolt.
  The package is opt-in; ordinary portable consumers retain their own cache."
  []
  (verify-source-version!)
  (let [{:keys [os library-name]} (native/platform)
        target [os (architecture)]
        directory (native/join-path native/project-root-path ".hegel-lib")
        shared (get libhegel-assets target)
        archive (get libhegel-static-assets target)]
    (when-not shared
      (throw (ex-info "no packaged libhegel for this platform" {:target target})))
    (ensure-directory! directory)
    (doseq [[asset filename] (cond-> [[shared library-name]]
                              archive (conj [archive "libhegel_c.a"]))]
      (let [path (native/join-path directory filename)]
        (when-not (checksum-matches? path (:sha256 asset))
          (download-verified!
           (str (or (native/nonblank-env "HEGEL_LIBHEGEL_RELEASE_BASE") libhegel-release-base)
                "/" (:name asset)) path (:sha256 asset))))))
  nil)

(defn- print-version! []
  (println (verify-source-version!))
  nil)

(defn- usage! []
  (println
   (str "Usage: " (name (host/runtime)) " -m hegel.install "
        "[setup|setup-packaged|fetch-libhegel|verify-source|paths|version]"))
  nil)

(defn- run-cli [arguments]
  (case (first arguments)
    (nil "setup") (setup!)
    "fetch-libhegel" (fetch-libhegel!)
    "setup-packaged" (setup-packaged!)
    "verify-source" (println (verify-source-version!))
    "paths" (print-paths!)
    "version" (print-version!)
    (do
      (usage!)
      (throw
       (ex-info (str "unknown hegel.install command "
                     (pr-str (first arguments)))
                {:type ::unknown-command
                 :command (first arguments)}))))
  nil)

(defn -main [& arguments]
  #?(:cljr (run-cli arguments)
     :jank (run-cli arguments)
     ;; Jolt's JVM compatibility helpers, including shell-backed architecture
     ;; probing, can leave agent-pool threads alive after a CLI invocation.
     :jolt (try (run-cli arguments) (finally (shutdown-agents)))
     :bb (run-cli arguments)
     :clj (try (run-cli arguments) (finally (shutdown-agents)))))
