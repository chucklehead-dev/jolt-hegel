(ns hegel.check.clojure-test
  "Callable `defspec` integration for the portable Hegel test.check façade."
  #?(:cljs (:require-macros [hegel.check.clojure-test]))
  (:require [clojure.test :as ct]
            [hegel.check :as check]))

(def ^:dynamic *default-test-count* 100)

(defn process-options
  "Normalize a defspec count or option map. Public for macro expansions."
  [options]
  (cond
    (nil? options) {:num-tests *default-test-count*}
    (number? options) {:num-tests options}
    (map? options) (merge {:num-tests *default-test-count*} options)
    :else
    (throw (ex-info "invalid defspec options"
                    {:type ::invalid-options
                     :hegel/usage-error? true
                     :options options}))))

(defn run-spec
  "Run a callable defspec. Public only for macro expansions."
  [declared-options property option-arguments]
  (when (odd? (count option-arguments))
    (throw (ex-info "defspec options must be keyword/value pairs"
                    {:type ::invalid-options
                     :hegel/usage-error? true
                     :arguments option-arguments})))
  (let [options (merge (process-options declared-options)
                       (apply hash-map option-arguments))
        num-tests (:num-tests options)]
    (apply check/quick-check num-tests property
           (mapcat identity (dissoc options :num-tests)))))

(defn assert-check
  "Publish one clojure.test assertion for a quick-check compatibility result."
  [result]
  (ct/is (:pass? result)
         (str "Hegel property failed; seed " (:seed result)
              (when-let [smallest (get-in result [:shrunk :smallest])]
                (str ", smallest " (pr-str smallest)))))
  result)

(defmacro defspec
  "Define a callable clojure.test property with test.check defspec syntax.

  The resulting function accepts no arguments, or an overriding test count
  followed by `quick-check` options."
  ([name property]
   `(defspec ~name nil ~property))
  ([name options property]
   `(defn ~(vary-meta name assoc
                      ::defspec true
                      :test `(fn []
                               (hegel.check.clojure-test/assert-check
                                (~name))))
      {:arglists '([] [num-tests & options])}
      ([]
       (hegel.check.clojure-test/run-spec ~options ~property []))
      ([num-tests# & option-arguments#]
       (hegel.check.clojure-test/run-spec
        (assoc (hegel.check.clojure-test/process-options ~options)
               :num-tests num-tests#)
        ~property
        option-arguments#)))))
