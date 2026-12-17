(ns pilot.relatum.incremental
  "Bounded differential qualification for Relatum's incremental dataflow."
  (:refer-clojure :exclude [run!])
  (:require [clojure.edn :as edn]
            [hegel.core :as h]
            [hegel.generator :as g]
            [hegel.replay-bundle.codec :as codec]
            [hegel.stateful :as hs]
            [hegel.stateful.journal :as journal]
            [hegel.version :as version]
            [jolt.host :as jolt-host]
            [relatum.engine :as rel]))

(def query
  [[:from :a]
   [:join :b {:id :id}]
   [:select :id :av :bv]])

(def watch-query [[:from :a]])

(defn- provenance []
  {:hegel-sha (System/getenv "PILOT_HEGEL_SHA")
   :libhegel-version version/libhegel-version
   :runtime {:host :jolt
             :version (jolt-host/build-id)
             :os (System/getProperty "os.name")
             :arch (System/getProperty "os.arch")}
   :property-id "relatum/incremental-join"
   :generator-revision (System/getenv "PILOT_REVISION")
   :model-revision "bounded-two-table-join-v1"})

(defn- canonical [rows]
  (frequencies rows))

(defn- pure-result [{:keys [a b]}]
  (canonical
   (for [left a
         right b
         :when (= (:id left) (:id right))]
     (select-keys (merge left right) [:id :av :bv]))))

(defn- comparison-error
  [{:keys [db tables explicitly-materialized? change-check]}]
  (let [pure (pure-result tables)
        rebuilt (canonical (rel/what-if {} query tables))
        incremental (canonical (rel/q db query))
        ;; Relatum's public predicate reports explicit materialization only;
        ;; watches retain a separate ephemeral materialization internally.
        expected-materialized? explicitly-materialized?
        actual-materialized? (rel/materialized? db query)]
    (cond
      (and change-check
           (not= (:expected change-check) (:actual change-check)))
      (ex-info "Relatum watched-query changes diverged from the model delta"
               {:hegel/origin "pilot.relatum/watched-change-differential"
                :expected (:expected change-check)
                :actual (:actual change-check)})

      (not= pure rebuilt)
      (ex-info "fresh Relatum query disagreed with the pure join oracle"
               {:hegel/origin "pilot.relatum/fresh-query-semantics"
                :expected pure :actual rebuilt})

      (not= pure incremental)
      (ex-info "incremental Relatum query diverged from fresh recomputation"
               {:hegel/origin "pilot.relatum/incremental-differential"
                :expected pure :actual incremental})

      (not= expected-materialized? actual-materialized?)
      (ex-info "Relatum materialization lifecycle diverged"
               {:hegel/origin "pilot.relatum/materialization-lifecycle"
                :expected expected-materialized? :actual actual-materialized?})

      :else nil)))

(defn- assert-equivalent! [state]
  (when-let [error (comparison-error state)] (throw error))
  true)

(defn- counts [state]
  {:a (count (get-in state [:tables :a]))
   :b (count (get-in state [:tables :b]))})

(defn- change-frequencies [before after]
  (reduce-kv
   (fn [result row n]
     (let [delta (- n (get before row 0))]
       (cond-> result (pos? delta) (assoc row delta))))
   {}
   after))

(defn- canonical-changes [changes]
  (into {}
        (map (fn [[changed-query {:keys [added deleted]}]]
               [changed-query {:added (canonical added)
                               :deleted (canonical deleted)}]))
        changes))

(defn- expected-changes [before-tables after-tables watched?]
  (if watched?
    (let [before (canonical (:a before-tables))
          after (canonical (:a after-tables))]
      {watch-query {:added (change-frequencies before after)
                    :deleted (change-frequencies after before)}})
    {}))

(defn- transact-model [before after tx]
  (let [{next-db :db changes :changes}
        (apply rel/track-transact (:db before) tx)]
    (assoc after
           :db next-db
           :change-check
           {:expected (expected-changes (:tables before)
                                        (:tables after)
                                        (:watched? before))
            :actual (canonical-changes changes)})))

(defn- finish-command [before after input]
  (let [error (comparison-error after)]
    (journal/entry!
     (fn [] {:input input
             :outcome (if error :mismatch :matched)
             :model-before (counts before)
             :model-after (counts after)}))
    (when error (throw error))
    after))

(defn- note-insert-witness [before after joined-row]
  (if (and (:explicitly-materialized? before)
           (not (contains? (pure-result (:tables before)) joined-row))
           (contains? (pure-result (:tables after)) joined-row))
    (assoc after :scenario-row joined-row)
    after))

(defn- note-delete-witness [before after deleted-row]
  (let [joined-row (:scenario-row before)
        relevant? (and joined-row
                       (= (select-keys joined-row [:id :av]) deleted-row)
                       (contains? (pure-result (:tables before)) joined-row)
                       (not (contains? (pure-result (:tables after)) joined-row)))]
    (cond-> after
      relevant? (update :witnesses conj "relatum/materialize-insert-delete")
      relevant? (assoc :scenario-row nil))))

(defn- nonempty-change? [change]
  (or (seq (:added change)) (seq (:deleted change))))

(defn- note-watch-witness [before after]
  (let [a-changed? (not= (get-in before [:tables :a])
                          (get-in after [:tables :a]))
        watched-delta? (nonempty-change?
                        (get-in after [:change-check :expected watch-query]))
        stage (:watch-scenario-stage before)]
    (cond
      (and (:watched? before) (= 1 stage) watched-delta?)
      (assoc after :watch-scenario-stage 2)

      (and (not (:watched? before)) (= 3 stage) a-changed?)
      (-> after
          (assoc :watch-scenario-stage 0)
          (update :witnesses conj "relatum/watch-mutate-unwatch-mutate"))

      :else after)))

(defn- insert-pair-rule []
  (hs/rule
   :insert-pair
   (fn [state]
     (let [id (h/draw! (g/integer -2 2))
           av (h/draw! (g/integer -2 2))
           bv (h/draw! (g/integer -2 2))
           a-row {:id id :av av}
           b-row {:id id :bv bv}
           joined-row {:id id :av av :bv bv}
           model-after (-> state
                           (update-in [:tables :a] conj a-row)
                           (update-in [:tables :b] conj b-row))
           transacted (transact-model state model-after
                                      [[:insert :a a-row]
                                       [:insert :b b-row]])
           witnessed (note-insert-witness state transacted joined-row)
           after (note-watch-witness state witnessed)]
       (finish-command state after {:op :insert-pair :id id :av av :bv bv})))))

(defn- delete-rule [table mutant?]
  (let [rule-name (keyword (str "delete-" (name table)))]
    (hs/rule
     rule-name
     {:precondition #(seq (get-in % [:tables table]))}
     (fn [state]
       (let [rows (vec (sort-by pr-str (get-in state [:tables table])))
             row (h/draw! (g/sampled-from rows))
             skip? (and mutant? (= :a table))
             model-after (update-in state [:tables table] disj row)
             after (if skip?
                     (assoc model-after :change-check nil)
                     (transact-model state model-after
                                     [[:delete-exact table row]]))
             after (if (= :a table)
                     (note-watch-witness
                      state (note-delete-witness state after row))
                     after)]
         (finish-command state after
                         (cond-> {:op rule-name :id (:id row)}
                           (= :a table) (assoc :av (:av row)))))))))

(defn- lifecycle-rule [name precondition update-db update-state]
  (hs/rule
   name {:precondition precondition}
   (fn [state]
     (let [after (-> state
                     (update :db update-db query)
                     update-state
                     (assoc :change-check nil)
                     (cond-> (contains? #{:materialize :dematerialize} name)
                       (assoc :scenario-row nil)))]
       (finish-command state after {:op name})))))

(defn- initial-state []
  {:db {}
   :tables {:a #{} :b #{}}
   :explicitly-materialized? false
   :watched? false
   :scenario-row nil
   :watch-scenario-stage 0
   :change-check nil
   :witnesses #{}})

(defn- machine [mutant?]
  {:initial-state (initial-state)
   :rules
   (if mutant?
     [(insert-pair-rule) (delete-rule :a true)]
     [(insert-pair-rule)
      (delete-rule :a false)
      (delete-rule :b false)
      (lifecycle-rule :materialize
                      #(and (not (:explicitly-materialized? %))
                            (not (:watched? %)))
                      rel/mat
                      #(assoc % :explicitly-materialized? true))
      (lifecycle-rule :dematerialize
                      #(true? (:explicitly-materialized? %))
                      rel/demat
                      #(assoc % :explicitly-materialized? false))
      (lifecycle-rule :watch
                      #(and (not (:watched? %))
                            (not (:explicitly-materialized? %)))
                      (fn [db _] (rel/watch db watch-query))
                      #(assoc % :watched? true :watch-scenario-stage 1))
      (lifecycle-rule :unwatch
                      #(true? (:watched? %))
                      (fn [db _] (rel/unwatch db watch-query))
                      #(assoc %
                              :watched? false
                              :watch-scenario-stage
                              (if (= 2 (:watch-scenario-stage %)) 3 0)))])
   :invariants []})

(defn- watch-dematerialize-control! []
  (let [a-row {:id 0 :av 0}
        b-row {:id 0 :bv 0}
        watched-db (-> {}
                       (rel/watch query)
                       (rel/mat query)
                       (rel/demat query))
        {:keys [changes]}
        (rel/track-transact watched-db
                            [:insert :a a-row]
                            [:insert :b b-row])
        expected {query {:added {{:id 0 :av 0 :bv 0} 1}
                         :deleted {}}}
        actual (canonical-changes changes)]
    (when-not (= {query {:added {} :deleted {}}} actual)
      (throw (ex-info "pinned Relatum watch/demat characterization changed"
                      {:expected-empty-change-set true :actual actual})))
    {:status :reproduced
     :sequence [:watch :materialize :dematerialize :track-transact]
     :expected expected
     :actual actual}))

(def journal-options
  {:max-entries 64
   :max-bytes 16384
   :final-check-id :relatum/differential
   :final-check assert-equivalent!})

(def positive-options
  {:test-cases 120
   :seed 271828
   :database ""
   :verbosity :quiet
   :phases [:generate]
   :stateful-step-count 20
   :coverage
   {:scope :exploration
    :requirements
    {"relatum/materialize-insert-delete" {:min-count 1}
     "relatum/watch-mutate-unwatch-mutate" {:min-count 1}}}
   :stateful-coverage
   {:census? true
    :rules
    {:insert-pair {:min-applied-cases 10 :min-eligible 20}
     :delete-a {:min-applied-cases 5 :min-eligible 10}
     :delete-b {:min-applied-cases 5 :min-eligible 10}
     :materialize {:min-applied-cases 3}
     :dematerialize {:min-applied-cases 2}
     :watch {:min-applied-cases 3}
     :unwatch {:min-applied-cases 2}}
    :final-checks {:relatum/differential 10}}})

(def control-options
  {:test-cases 80
   :seed 314159
   :database ""
   :verbosity :quiet
   :stateful-step-count 8})

(defn- property [mutant?]
  (fn [_]
    (let [state (journal/run! journal-options (machine mutant?))]
      (doseq [witness (:witnesses state)] (h/event! witness)))))

(defn run! [output]
  (let [positive (h/run-test! positive-options (property false))
        control (h/run-test! control-options (property true))
        failure (first (:failures control))
        upstream-control (watch-dematerialize-control!)]
    (when-not (:passed? positive)
      (throw (ex-info "Relatum incremental differential failed"
                      {:result positive})))
    (when-not (and (= :failed (:status control))
                   (= "pilot.relatum/incremental-differential"
                      (:origin failure))
                   (:reproduced? failure)
                   (not (:caveat failure)))
      (throw (ex-info "Relatum skipped-delete control was not confirmed"
                      {:result control})))
    (let [fixture (journal/fixture failure)
          same-row?
          (journal/covers-by?
           {:events fixture}
           [{:rule :insert-pair :outcome :matched}
            {:rule :delete-a :outcome :mismatch}]
           #(select-keys (:input %) [:id :av]))]
      (when-not (and (= 2 (count fixture)) same-row?)
        (throw (ex-info "Relatum control did not minimize to one inserted row"
                        {:fixture fixture :same-row? same-row?})))
      (spit (str output "/incremental-fixture.edn")
            (str (pr-str fixture) "\n"))
      (spit (str output "/incremental.replay.edn")
            (codec/encode
             (journal/to-bundle (provenance) control
                                "pilot.relatum/incremental-differential")))
      {:positive {:status (:status positive)
                  :coverage (:coverage positive)
                  :stateful-coverage (:stateful-coverage positive)}
       :control {:status (:status control)
                 :origin (:origin failure)
                 :commands (count fixture)
                 :same-row-witness? same-row?}
       :upstream-watch-dematerialize upstream-control})))

(defn replay! [output]
  (let [fixture (edn/read-string (slurp (str output "/incremental-fixture.edn")))
        artifact (codec/decode (slurp (str output "/incremental.replay.edn")))
        _ (watch-dematerialize-control!)
        replay (h/replay-bundle! (provenance) artifact (property true))
        failure (first (:failures replay))]
    (when-not (and (= :reproduced (:status replay))
                   (= "pilot.relatum/incremental-differential"
                      (:origin failure)))
      (throw (ex-info "Relatum incremental replay did not reproduce"
                      {:result replay})))
    (let [reproduced (journal/fixture failure)]
      (when-not (= fixture reproduced)
        (throw (ex-info "Relatum incremental replay changed its fixture"
                        {:result replay :expected fixture :actual reproduced})))
      {:status :reproduced
       :origin (:origin failure)
       :commands (count reproduced)})))
