(ns hegel.check.properties
  "A small source-compatible property-authoring subset of
  `clojure.test.check.properties`, backed by Hegel draws and verdicts."
  (:require [hegel.core :as h]
            [hegel.generator :as g]))

(defn for-all*
  "Build a Hegel property from independent generators and a predicate.

  Truthy results pass. False and nil become ordinary, shrinkable Hegel
  failures whose `:input` is the vector of generated arguments. Exceptions
  from the predicate propagate unchanged so Hegel control flow and caller
  evidence are preserved."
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
          result (apply property-fn arguments)]
      (when-not result
        (throw (ex-info "test.check-style property returned false"
                        {:type ::property-failed
                         :hegel/origin "hegel.check.properties/false"
                         :input arguments
                         :result result})))
      result)))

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
