(ns hegel.suites.conformance
  "hegel.core characterization, loaded only when selected. The vibe.check
  contract and its conformance suite now live in chucklehead-dev/vibe.check,
  whose Hegel engine module runs them against this library."
  (:require [clojure.test :as t]
            [hegel.characterization-test]
            [hegel.test-support :as support]))

(defn- passed? [result] (zero? (+ (:fail result) (:error result))))

(defn hegel-characterization [context]
  (support/check! context "hegel.core characterization suite"
                  (passed? (t/run-tests 'hegel.characterization-test))))
