(ns hegel-toml-seed-test
  "Verify that an unsafe seed inherited from hegel.toml is rejected in a fresh
  process (libhegel caches config discovery on the first settings call)."
  (:require [hegel.core :as h]
            ["fs" :as fs]
            ["os" :as os]
            ["path" :as path]))

(def ^:private quiet {:test-cases 1 :database "" :verbosity :quiet})

(defn- assert-rejected [label opts calls]
  (let [error-type (try (h/run-test! opts (fn [_] (swap! calls inc) true))
                        nil
                        (catch :default e (:type (ex-data e))))]
    (when-not (= ::h/invalid-option error-type)
      (throw (ex-info (str label " expected :hegel.core/invalid-option, got " (pr-str error-type)) {})))))

(let [^js fs-js fs
      ^js os-js os
      ^js path-js path
      orig-cwd (.cwd js/process)
      env (.-env js/process)
      had-seed? (js/Object.prototype.hasOwnProperty.call env "HEGEL_SEED")
      orig-seed (aget env "HEGEL_SEED")
      tmp (.mkdtempSync fs-js (.join path-js (.tmpdir os-js) "hegel-toml-seed-"))
      calls (atom 0)]
  (try
    (js-delete env "HEGEL_SEED")
    (.writeFileSync fs-js (.join path-js tmp "hegel.toml")
                    "default = \"unsafe\"\n\n[profiles.unsafe]\nseed = 9007199254740993\n")
    (.chdir js/process tmp)
    (assert-rejected "hegel.toml default" quiet calls)
    (assert-rejected "hegel.toml profile" (assoc quiet :profile "unsafe") calls)
    (when-not (zero? @calls)
      (throw (ex-info "property body ran despite unsafe hegel.toml seed" {:calls @calls})))
    (let [result (h/run-test! (assoc quiet :profile "unsafe" :seed 42) (fn [_] true))]
      (when-not (and (= :passed (:status result)) (= "42" (:seed result)))
        (throw (ex-info "explicit safe seed did not override hegel.toml" {:result result}))))
    (println "PASS hegel.toml seed validation")
    (finally
      (.chdir js/process orig-cwd)
      (if had-seed?
        (aset env "HEGEL_SEED" orig-seed)
        (js-delete env "HEGEL_SEED"))
      (.rmSync fs-js tmp #js {:recursive true :force true}))))
