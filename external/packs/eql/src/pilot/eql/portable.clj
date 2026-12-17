(ns pilot.eql.portable
  "Explicitly bounded EDN profiles for the EQL qualification.

  These are deliberately not published as test.check's broad printable-value
  generators: that API also promises floats, ratios, UUIDs, size behavior,
  and recursive domains that are outside this pilot's portable claim."
  (:require [hegel.check.generators :as gen]))

(def simple-type-printable
  (gen/one-of [gen/small-integer
               gen/boolean
               gen/string-ascii
               gen/keyword
               gen/keyword-ns
               gen/symbol
               gen/symbol-ns]))

(def any-printable
  (gen/recursive-gen
   (fn [child]
     (gen/one-of [(gen/vector child 0 3)
                  (gen/set child {:max-elements 3})
                  (gen/map child child {:max-elements 3})]))
   simple-type-printable))

(def params
  (gen/map any-printable any-printable {:max-elements 3}))
