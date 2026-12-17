(ns vibe.check.conformance.identity
  "Replay identity: which property a replay reference belongs to.

  An identity is {:origin :fingerprint} plus :revision when the property has
  one. :origin is the stable, author-chosen property id. :fingerprint is a
  SHA-256 over a canonical text of the property's binding structure and
  requirements, so a reference recorded against one shape of a property is
  refused by a property with the same id but different inputs."
  (:require [clojure.string :as str]
            [hegel.corpus.digest :as digest]
            [vibe.check.conformance.gen :as gen]))

(def identity-version 1)

(defn canonical-text
  "Deterministic text for plain data: map entries and set members are sorted by
  their own canonical text, so the result does not depend on host hash order."
  [x]
  (cond
    (map? x) (str "{" (str/join " " (sort (map (fn [[k v]] (str (canonical-text k) " " (canonical-text v))) x))) "}")
    (set? x) (str "#{" (str/join " " (sort (map canonical-text x))) "}")
    (vector? x) (str "[" (str/join " " (map canonical-text x)) "]")
    (sequential? x) (str "(" (str/join " " (map canonical-text x)) ")")
    (string? x) (pr-str x)
    (or (keyword? x) (symbol? x) (number? x) (boolean? x) (nil? x)) (pr-str x)
    :else (throw (ex-info "value has no canonical text" {:type ::uncanonical :value (pr-str x)}))))

(defn fingerprint-input
  [{:keys [bindings requires]}]
  {:identity identity-version
   :bindings (mapv (fn [[k d]] [k (gen/structure d)]) bindings)
   :requires (set requires)})

(defn fingerprint [prop]
  (digest/sha256 (canonical-text (fingerprint-input prop))))

(defn of
  "The replay identity of a property map."
  [prop]
  (cond-> {:origin (:id prop) :fingerprint (fingerprint prop)}
    (:revision prop) (assoc :revision (:revision prop))))

(defn mismatches
  "Differences between the identity stored in a replay reference and the
  property offered for replay. Empty when they match."
  [recorded prop]
  (let [current (of prop)]
    (vec (for [k [:origin :fingerprint :revision]
               :when (not= (get recorded k) (get current k))]
           {:path [:property k] :expected (get recorded k) :actual (get current k)}))))
