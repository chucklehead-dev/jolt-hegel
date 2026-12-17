(ns pilot.regal
  (:require [hegel.generator :as g]
            [lambdaisland.regal :as regal]
            [lambdaisland.regal.generator :as regal-gen]
            [pilot.runner :as runner]))

(def cases
  [[:alternation [:alt "cat" "dog"]]
   [:anchored-fields
    [:cat :start [:repeat :word 1 8] "=" [:repeat :digit 1 5] :end]]
   [:zero-or-more [:* "x"]]
   [:one-or-more [:+ "y"]]
   [:bounded-class [:repeat [:class [\a \z] [\0 \9]] 2 6]]
   [:optional-capture [:? [:capture [:repeat [:not "/?#"] 1 6]]]]
   [:any-and-negation [:cat :any [:not "x"]]]
   [:line-break-pair [:cat :line-break :line-break]]])

(def generated-match
  (g/bind
   (fn [[case-id form]]
     (g/fmap (fn [value] {:case-id case-id :form form :value value})
             (regal-gen/gen form)))
   (g/sampled-from cases)))

(def properties
  [{:id :generated-match
    :generator generated-match
    :labels (fn [{:keys [case-id value]}]
              (cond-> [(name case-id)]
                (= case-id :alternation) (conj value)
                (= case-id :zero-or-more) (conj (if (empty? value)
                                                  "star-empty"
                                                  "star-nonempty"))
                (= case-id :one-or-more) (conj (if (= 1 (count value))
                                                 "plus-one"
                                                 "plus-many"))
                (= case-id :optional-capture) (conj (if (empty? value)
                                                      "optional-absent"
                                                      "optional-present"))))
    :coverage ["alternation" "anchored-fields" "bounded-class"
               "zero-or-more" "one-or-more" "optional-capture"
               "any-and-negation" "line-break-pair" "cat" "dog"
               "star-nonempty" "plus-many"
               "optional-absent" "optional-present"]
    :check
    (fn [{:keys [case-id form value]} mutant?]
      (let [pattern (if (and mutant? (= case-id :alternation))
                      (regal/regex "cat")
                      (regal/regex form))]
        (runner/require! :generated-match
                         (some? (re-find pattern value))
                         {:case-id case-id
                          :form form
                          :value value
                          :pattern (str pattern)})))}
   {:id :repetition-minimum
    :generator (g/fmap (fn [value] {:value value})
                       (regal-gen/gen [:+ "y"]))
    :labels (constantly ["one-or-more"])
    :coverage ["one-or-more"]
    :check
    (fn [{:keys [value]} mutant?]
      (let [form (if mutant?
                   [:cat :start [:repeat "y" 2] :end]
                   [:+ "y"])
            pattern (regal/regex form)]
        (runner/require! :repetition-minimum
                         (some? (re-find pattern value))
                         {:form form :value value :pattern (str pattern)})))}])

(defn -main [& args]
  (runner/main! :regal properties args))
