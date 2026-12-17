(ns hegel.suites.conformance
  "vibe.check conformance contract scenarios, loaded only when selected.
  See docs/VIBE_CHECK_CONTRACT.md."
  (:require [clojure.test :as t]
            [hegel.characterization-test]
            [hegel.test-support :as support]
            [vibe.check.conformance.corpus-test]
            [vibe.check.conformance.replay-test]
            [vibe.check.conformance.result-test]))

(defn- passed? [result] (zero? (+ (:fail result) (:error result))))

(defn hegel-characterization [context]
  (support/check! context "hegel.core characterization suite"
                  (passed? (t/run-tests 'hegel.characterization-test))))

(defn result-schema [context]
  (support/check! context "vibe.check result schema and property rules"
                  (passed? (t/run-tests 'vibe.check.conformance.result-test))))

(defn shared-corpus [context]
  (support/check! context "vibe.check shared corpus on Hegel and test.check"
                  (passed? (t/run-tests 'vibe.check.conformance.corpus-test))))

(defn replay-identity [context]
  (support/check! context "vibe.check replay identity contract"
                  (passed? (t/run-tests 'vibe.check.conformance.replay-test))))
