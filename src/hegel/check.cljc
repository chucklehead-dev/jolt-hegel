(ns hegel.check
  "A conservative test.check-shaped runner for native Hegel properties."
  (:require [hegel.core :as h]
            [hegel.report :as report]))

(defn- usage! [type message data]
  (throw (ex-info message
                  (merge {:type type :hegel/usage-error? true} data))))

(defn- parse-options [arguments]
  (when (odd? (count arguments))
    (usage! ::invalid-options
            "quick-check options must be keyword/value pairs"
            {:arguments arguments}))
  (let [options (apply hash-map arguments)
        unknown (seq (remove #{:seed :max-size :reporter-fn} (keys options)))]
    (when unknown
      (usage! ::unsupported-option
              "quick-check received unsupported options"
              {:options (vec unknown)}))
    (doseq [option [:max-size :reporter-fn]]
      (when (contains? options option)
        (usage! ::unsupported-option
                (str option " has test.check engine semantics that Hegel cannot preserve")
                {:option option :value (get options option)})))
    (when (and (contains? options :seed) (not (integer? (:seed options))))
      (usage! ::invalid-seed "quick-check seed must be an integer"
              {:seed (:seed options)}))
    options))

(defn- numeric-seed [requested native]
  (or requested (parse-long (:seed native))))

(defn- failure-projection [native seed]
  (let [observed-data (get-in native [:observed-failures 0 :first :data])
        failure (or (first (:failures native)) (first (:final native)))
        error (:exception failure)
        data (ex-data error)
        facade-failure? (= :hegel.check.properties/property-failed (:type data))
        facade-exception? (= :hegel.check.properties/property-threw (:type data))
        facade-result? (or facade-failure? facade-exception?)
        original-result (if facade-result?
                          (:legacy-result observed-data)
                          (or error false))
        minimal-result (if facade-result?
                         (:legacy-result data)
                         (or error false))
        original (:input observed-data)
        fixture (first (report/failure-fixtures native))]
    (cond-> {:pass? false
             :result original-result
             :num-tests (:valid-test-cases native)
             :seed seed
             :hegel/result native}
      facade-result? (assoc :result-data (:result-data observed-data))
      (some? original) (assoc :fail original)
      fixture (assoc :shrunk {:pass? false
                              :result minimal-result
                              :result-data (:result-data data)
                              :smallest (:input fixture)}))))

(defn quick-check
  "Run a test.check-style Hegel property.

  Supports only `:seed`. The compatibility result contains `:pass?`,
  `:result`, numeric `:seed`, `:num-tests`, original arguments at `:fail`,
  minimized arguments under `[:shrunk :smallest]`, structured evidence at
  `:result-data` and `[:shrunk :result-data]`, and the complete native result
  at `:hegel/result` when that evidence exists. It deliberately omits
  test.check size, RNG, reporter, and rose-tree metadata that Hegel cannot
  reproduce faithfully."
  [num-tests property & option-arguments]
  (when-not (and (integer? num-tests) (pos? num-tests))
    (usage! ::invalid-test-count
            "quick-check requires a positive integer test count"
            {:num-tests num-tests}))
  (when-not (fn? property)
    (usage! ::invalid-property "quick-check requires a Hegel property function"
            {:property property}))
  (let [options (parse-options option-arguments)
        native (h/run-test! (cond-> {:test-cases num-tests
                                     :database ""
                                     :verbosity :quiet}
                              (contains? options :seed)
                              (assoc :seed (:seed options)))
                            property)
        seed (numeric-seed (:seed options) native)]
    (if (:passed? native)
      {:pass? true
       :result true
       :num-tests num-tests
       :seed seed
       :hegel/result native}
      (failure-projection native seed))))
