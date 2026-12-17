(ns pilot.persistent-sorted-set
  (:require [hegel.check :as check]
            [hegel.check.generators :as gen]
            [hegel.check.properties :as prop]
            [org.replikativ.persistent-sorted-set :as set]
            [org.replikativ.persistent-sorted-set.test.invariants :as invariants]))

(def selected-specs
  [[:structural invariants/structural-invariants-after-ops]
   [:transient invariants/structural-invariants-after-transient]
   [:every-operation invariants/invariants-after-every-op]
   [:subtree-counts invariants/subtree-counts-correct-after-ops]
   [:structural-sharing invariants/structural-sharing-preserves-invariants]
   [:transient-isolation invariants/transient-does-not-corrupt-persistent]
   [:compact invariants/compact-preserves-elements]
   [:navigation invariants/navigation-valid-after-ops]])

(defn apply-operation [collection [operation value]]
  ((case operation :add conj :remove disj) collection value))

(def planted-remove-as-add
  (prop/for-all
   [elements (gen/vector invariants/gen-int 0 30)
    operations (gen/vector invariants/gen-operation 0 30)
    value invariants/gen-int]
   (let [expected (reduce apply-operation (into (sorted-set) elements) operations)
         actual (reduce apply-operation
                        (into (set/sorted-set* {:branching-factor 4}) elements)
                        operations)
         expected (disj (conj expected value) value)
         actual (conj (conj actual value) value)]
     (and (invariants/validate-tree actual)
          (= (vec expected) (vec actual))))))

(defn require! [condition message data]
  (when-not condition
    (throw (ex-info message data))))

(defn run-specs! []
  (mapv
   (fn [index [id spec]]
     (let [result (spec 20 :seed (+ 20260910 index))]
       (require! (and (:pass? result)
                      (= 20 (:num-tests result))
                      (integer? (:seed result)))
                 "persistent-sorted-set invariant failed"
                 {:spec id :result result})
       {:spec id :pass? true :num-tests (:num-tests result)
        :seed (:seed result)}))
   (range)
   selected-specs))

(defn run-control! []
  (let [first-run (check/quick-check 60 planted-remove-as-add :seed 20260920)
        replay (check/quick-check 60 planted-remove-as-add :seed 20260920)
        smallest (get-in first-run [:shrunk :smallest])]
    (require! (and (false? (:pass? first-run))
                   (= 3 (count (:fail first-run)))
                   (= [[] [] 0] smallest)
                   (= (:fail first-run) (:fail replay))
                   (= smallest (get-in replay [:shrunk :smallest])))
              "persistent-sorted-set planted control did not shrink and replay"
              {:first (select-keys first-run [:pass? :num-tests :seed :fail :shrunk])
               :replay (select-keys replay [:pass? :num-tests :seed :fail :shrunk])})
    {:pass? false :seed (:seed first-run) :fail (:fail first-run)
     :smallest smallest :reproduced? true}))

(defn -main [& [output]]
  (let [report {:pack :persistent-sorted-set
                :source-sha256 (System/getenv "PILOT_PSS_SOURCE_SHA256")
                :specs (run-specs!)
                :control (run-control!)}]
    (when output
      (spit output (pr-str report)))
    (println "PASS persistent-sorted-set façade qualification")
    report))
