(ns hegel.check.properties
  "A small source-compatible property-authoring subset of
  `clojure.test.check.properties`, backed by Hegel draws and verdicts."
  #?(:cljs (:require-macros [hegel.check.properties]))
  (:require [hegel.core :as h]
            [hegel.generator :as g]
            [hegel.host :as host]
            [hegel.internal.runner-signal :as signal]
            [hegel.check.results :as results]))

(defn- fail! [arguments result legacy-result result-data returned-error?]
  (throw (ex-info "test.check-style property returned a failing result"
                  {:type ::property-failed
                   :hegel/origin "hegel.check.properties/false"
                   :input arguments
                   :result result
                   :legacy-result legacy-result
                   :result-data result-data}
                  (when returned-error? result))))

(defn for-all*
  "Build a Hegel property from independent generators and a predicate.

  Truthy results pass. False, nil, and returned throwable values become
  ordinary, shrinkable Hegel failures whose `:input` is the vector of
  generated arguments. Predicate exceptions retain their cause and generated
  arguments. Hegel control and infrastructure signals still propagate."
  [generators property-fn]
  (when-not (and (sequential? generators)
                 (every? g/generator? generators))
    (throw (ex-info "for-all* requires a sequence of Hegel generators"
                    {:type ::invalid-generators
                     :hegel/usage-error? true})))
  (when-not (fn? property-fn)
    (throw (ex-info "for-all* requires a predicate function"
                    {:type ::invalid-property
                     :hegel/usage-error? true})))
  (fn [_test-case]
    (let [arguments (mapv h/draw! generators)
          result (host/try-catch-all
                  (apply property-fn arguments)
                  error
                  (if (signal/propagate? error)
                    (throw error)
                    (throw (ex-info "test.check-style property threw"
                                    {:type ::property-threw
                                     :hegel/origin "hegel.check.properties/exception"
                                     :input arguments
                                     :result error
                                     :legacy-result error
                                     :result-data
                                     {:clojure.test.check.properties/error error}}
                                    error))))
          returned-error? (host/throwable? result)
          passed? (and (not returned-error?) (results/pass? result))
          result-data (if returned-error?
                        {:clojure.test.check.properties/error result}
                        (results/result-data result))]
      (if passed?
        result
        (fail! arguments result
               (if returned-error? result passed?)
               result-data
               returned-error?)))))

(defmacro for-all
  "Build a Hegel property with test.check `for-all` binding syntax.

  Bindings are independent, as in test.check. Use native Hegel composition
  when a later generator must depend on an earlier value."
  [bindings & body]
  (when-not (vector? bindings)
    (throw (ex-info "for-all bindings must be a vector"
                    {:type ::invalid-bindings})))
  (when-not (even? (count bindings))
    (throw (ex-info "for-all requires binding/generator pairs"
                    {:type ::invalid-bindings})))
  (let [names (vec (take-nth 2 bindings))
        generators (vec (take-nth 2 (next bindings)))]
    `(hegel.check.properties/for-all*
      [~@generators]
      (fn [~@names]
        ~@body))))
