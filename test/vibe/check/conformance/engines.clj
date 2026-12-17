(ns vibe.check.conformance.engines
  "The engines the conformance suites run, configured for tests."
  (:require [vibe.check.conformance.engine.hegel :as hegel]
            [vibe.check.conformance.engine.test-check :as test-check]))

;; Hegel replay bundles carry a caller-supplied deployment identity. Tests use a
;; fixed one, as hegel.replay-bundle-native-test does.
(def hegel-config
  {:hegel-sha "0123456789abcdef0123456789abcdef01234567"
   :runtime {:version "conformance" :os "conformance" :arch "conformance"}})

(def hegel (hegel/engine hegel-config))
(def test-check test-check/engine)

(def all [hegel test-check])

(def run-opts {:trials 100 :seed 7})
