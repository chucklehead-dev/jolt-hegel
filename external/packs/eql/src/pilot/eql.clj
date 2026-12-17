(ns pilot.eql
  (:require [clojure.spec.alpha :as s]
            [edn-query-language.core :as eql]
            [edn-query-language.gen :as eql-gen]
            [hegel.check.generators :as gen]
            [pilot.runner :as runner]))

(def default-query
  (eql-gen/make-gen {} ::eql-gen/gen-query))

(def parameterized-query
  (let [env (assoc eql-gen/generators
                   ::eql-gen/gen-params
                   (fn [_]
                     (gen/map gen/keyword gen/string-alphanumeric
                              {:max-elements 3})))
        parameterized-expression ((::eql-gen/gen-param-expr env) env)]
    ;; Specialize only the root. Recursive joins retain EQL's own gen-query,
    ;; which decrements ::gen-max-depth before constructing their children.
    (gen/vector parameterized-expression 1 4)))

(defn normalized-ast [query]
  (-> query eql/query->ast eql/ast->query eql/query->ast))

(defn stable-ast? [query]
  (let [ast (normalized-ast query)]
    (= ast (-> ast eql/ast->query eql/query->ast))))

(defn drop-params [node]
  (cond-> (dissoc node :params)
    (:children node) (update :children #(mapv drop-params %))))

(def properties
  [{:id :valid-generated-query
    :generator default-query
    :labels (constantly ["valid-query"])
    :coverage ["valid-query"]
    :check
    (fn [query mutant?]
      (let [candidate (if mutant? (conj query nil) query)]
        (runner/require! :valid-generated-query
                         (s/valid? ::eql/query candidate)
                         {:query query :candidate candidate})))}
   {:id :parameterized-ast-roundtrip
    :generator parameterized-query
    :labels (constantly ["parameterized-query"])
    :coverage ["parameterized-query"]
    :check
    (fn [query mutant?]
      (let [ast (normalized-ast query)
            candidate (if mutant? (drop-params ast) ast)
            reconstructed (-> candidate eql/ast->query eql/query->ast)]
        (runner/require! :parameterized-ast-roundtrip
                         (= ast reconstructed)
                         {:query query
                          :ast ast
                          :candidate candidate
                          :reconstructed reconstructed}))) }])

(defn -main [& args]
  (runner/main! :eql properties args))
