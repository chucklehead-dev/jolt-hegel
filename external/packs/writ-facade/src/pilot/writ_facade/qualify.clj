(ns pilot.writ-facade.qualify
  "Engine-independent semantic qualification of Writ's rewrite checks."
  (:require [writ.prove.rewrite :as rewrite]
            [writ.prove.rewrite.rules :as rules]
            [writ.prove.term :as term]))

(def correct-rule
  (first (filter #(= 'count-cons (first %)) rules/pattern-rules)))

(def broken-rule
  (assoc correct-rule 0 'bad-count-cons 2 [:lit 0]))

(defn- broken-semantics [counterexample]
  (let [[head-term tail-term] (map second counterexample)
        left (rules/returns
              #(term/evaluate
                [:call 'count [:sq [:econs head-term tail-term]]]))
        right (rules/returns #(term/evaluate [:lit 0]))]
    {:left (second left) :right (second right)}))

(defn- require! [condition evidence]
  (when-not condition
    (throw (ex-info "Writ backend qualification failed" evidence))))

(defn qualify!
  "Run identical Writ checks and return only cross-engine semantic outcomes."
  []
  (let [correct (rules/check-rule correct-rule 80 20260930)
        broken (rules/check-rule broken-rule 80 20260931)
        ground (rewrite/ground-check 80 20260932)
        model (rewrite/model-check 80 20260933)
        report {:backend (:backend correct)
                :correct-rule-pass? (:ok correct)
                :broken-rule-detected? (false? (:ok broken))
                :broken-rule (:rule broken)
                :broken-minimum (broken-semantics (:counterexample broken))
                :ground-pass? (:ok ground)
                :model-pass? (:ok model)}]
    (require! (and (#{:test-check :hegel} (:backend report))
                   (= (:backend report) (:backend broken)
                      (:backend ground) (:backend model))
                   (:correct-rule-pass? report)
                   (:broken-rule-detected? report)
                   (= 'bad-count-cons (:broken-rule report))
                   (= {:left 1 :right 0} (:broken-minimum report))
                   (:ground-pass? report)
                   (:model-pass? report))
              {:report report :correct correct :broken broken
               :ground ground :model model})
    report))
