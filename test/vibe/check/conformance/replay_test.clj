(ns vibe.check.conformance.replay-test
  "Replay identity: a reference names its property by origin, fingerprint and
  revision, and its engine by id and version. Anything else is refused before
  the property runs."
  (:require [clojure.test :refer [deftest is testing]]
            [hegel.generator :as g]
            [vibe.check.conformance.engine :as engine]
            [vibe.check.conformance.engines :as engines]
            [vibe.check.conformance.gen :as gen]
            [vibe.check.conformance.identity :as identity]
            [vibe.check.conformance.property :as p :refer [for-all]]))

(def calls (atom 0))

(defn- threshold [opts]
  (for-all (merge {:id "replay/threshold"} opts)
    [x (gen/integer 0 1000)]
    (swap! calls inc)
    (< x 500)))

(def recorded (engine/check engines/hegel (threshold {}) engines/run-opts))
(def reference (get-in recorded [:replay :native]))

(deftest hegel-failure-exports-a-native-reference
  (is (= {:id :hegel :version (:version engines/hegel)} (:engine reference)))
  (is (= (identity/of (threshold {})) (:property reference)))
  (is (= :hegel/replay-bundle (get-in reference [:bundle :format]))))

(deftest native-replay-reproduces-the-minimal-trial
  (reset! calls 0)
  (let [replayed (engine/replay-native engines/hegel (threshold {}) reference)]
    (is (= :reproduced (:status replayed)))
    (is (= (get-in recorded [:failure :minimal :bindings]) (get-in replayed [:trial :bindings])))
    (is (pos? @calls))))

(deftest native-replay-rejects-the-wrong-property-before-running-it
  (doseq [[label prop path]
          [["different origin" (threshold {:id "replay/other"}) [:property :origin]]
           ["different inputs, same origin"
            (for-all {:id "replay/threshold"} [x (gen/integer 0 999)] (swap! calls inc) (< x 500))
            [:property :fingerprint]]
           ["new requirement, same origin"
            (threshold {:requires #{:target}}) [:property :fingerprint]]
           ["bumped revision" (threshold {:revision "2"}) [:property :revision]]]]
    (testing label
      (reset! calls 0)
      (let [replayed (engine/replay-native engines/hegel prop reference)]
        (is (= :incompatible (:status replayed)))
        (is (some #(= path (:path %)) (:mismatches replayed)))
        (is (zero? @calls))))))

(deftest native-replay-rejects-another-engine-version-or-engine
  (reset! calls 0)
  (let [stale (assoc-in reference [:engine :version] "jolt-hegel/0.0.0 libhegel/0.0.0")
        foreign (assoc-in reference [:engine :id] :test-check)]
    (is (= [{:path [:engine :version] :expected "jolt-hegel/0.0.0 libhegel/0.0.0"
             :actual (:version engines/hegel)}]
           (:mismatches (engine/replay-native engines/hegel (threshold {}) stale))))
    (is (= :incompatible (:status (engine/replay-native engines/hegel (threshold {}) foreign))))
    (is (zero? @calls))))

(deftest replay-rejects-missing-or-unknown-envelope-versions-before-running
  (let [example (engine/portable-example recorded)]
    (doseq [[replay version-key envelope]
            [[#(engine/replay-native engines/hegel (threshold {}) %)
              :vibe.check/native-reference reference]
             [#(engine/replay-portable (threshold {}) %)
              :vibe.check/example example]]
            candidate [(dissoc envelope version-key)
                       (assoc envelope version-key 2)]]
      (reset! calls 0)
      (let [result (replay candidate)]
        (is (= :incompatible (:status result)))
        (is (= [version-key] (get-in result [:mismatches 0 :path])))
        (is (= 1 (get-in result [:mismatches 0 :expected])))
        (is (zero? @calls))))))

(deftest engines-without-native-replay-say-so
  (let [ref (assoc reference :engine {:id :test-check :version nil})]
    (is (= {:status :unsupported :capabilities #{:native-replay}}
           (engine/replay-native engines/test-check (threshold {}) ref)))))

(deftest portable-examples-carry-and-check-identity
  (let [example (engine/portable-example recorded)]
    (is (= (identity/of (threshold {})) (:property example)))
    (is (= :incompatible (:status (engine/replay-portable (threshold {:id "replay/other"}) example))))))

(deftest portable-replay-of-a-draw-is-unsupported-not-a-failure
  (let [prop (for-all {:id "replay/draws" :requires #{:draw-during-trial}} [x (gen/integer 0 3)]
               (< (+ x (p/draw! (gen/integer 0 3))) 0))
        result (engine/check engines/hegel prop engines/run-opts)]
    (is (= :fail (:status result)))
    (is (= {:status :unsupported :capabilities #{:draw-during-trial}}
           (engine/replay-portable prop (engine/portable-example result))))))

(deftest fingerprints-are-canonical-and-host-independent
  (let [a (for-all {:id "fp"} [m (gen/hash-map {:a (gen/integer 0 1) :b gen/boolean})] true)
        b (for-all {:id "fp"} [m (gen/hash-map {:b gen/boolean :a (gen/integer 0 1)})] true)
        f1 (for-all {:id "fp2"} [x (gen/fmap inc (gen/integer 0 1))] true)
        f2 (for-all {:id "fp2"} [x (gen/fmap dec (gen/integer 0 1))] true)
        n1 (for-all {:id "fp3"} [x (gen/native :hegel (g/integer 0 1))] true)
        n2 (for-all {:id "fp3"} [x (gen/native :hegel (g/integer 0 2))] true)]
    (testing "map order does not matter"
      (is (= (identity/fingerprint a) (identity/fingerprint b))))
    (testing "functions and native generators are opaque: bump :revision instead"
      (is (= (identity/fingerprint f1) (identity/fingerprint f2)))
      (is (= (identity/fingerprint n1) (identity/fingerprint n2))))
    (testing "the canonical text is pinned, so every host computes the same digest"
      (is (= "{:bindings [[:m [:hash-map {:a [:integer 0 1] :b [:boolean]}]]] :identity 1 :requires #{}}"
             (identity/canonical-text (identity/fingerprint-input a))))
      (is (= "bff014bf98f9cb469340888a2d3bbd9e5835fa65baf00b7a4b9794bd19ba289e"
             (identity/fingerprint a))))))
