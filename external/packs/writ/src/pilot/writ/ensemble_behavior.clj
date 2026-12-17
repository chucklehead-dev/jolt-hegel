(ns pilot.writ.ensemble-behavior
  "A thin Writ-owned workflow over Ensemble's real gen-server API."
  (:require [ensemble.actor :as actor]
            [ensemble.gen-server :as server]
            [writ.run :as run]))

(defrecord Sleeper [initial]
  server/Server
  (init [_] [:ok initial])
  (handle-call [_ request _ state]
    (case request
      :nap [:reply :ok (inc state) :hibernate]
      :get [:reply state state]))
  (handle-cast [_ _ state] [:noreply state])
  (handle-info [_ _ state] [:noreply state])
  (handle-timeout [_ state] [:noreply state])
  (handle-continue [_ _ state] [:noreply state])
  (terminate [_ _ _] nil))

(defn- actor-cell []
  (:actor run/*resources*))

(defn start-server [input]
  (reset! (actor-cell) (server/start (->Sleeper (:initial input))))
  [:started input])

(defn- eventually [predicate]
  (loop [remaining 200]
    (cond
      (predicate) true
      (zero? remaining) false
      ;; Match Ensemble's own cross-host hibernation tests. A one-second
      ;; window proved too short on a loaded macOS CI runner even though the
      ;; actor subsequently reached the expected state.
      :else (do (Thread/sleep 10) (recur (dec remaining))))))

(defn nap [input]
  (let [process @(actor-cell)]
    (when-not (= :ok (server/call! process :nap))
      (throw (ex-info "Ensemble nap did not reply" {})))
    (when-not (eventually #(actor/hibernating? process))
      (throw (ex-info "Ensemble server did not hibernate" {})))
    [:slept input]))

(defn wake [input]
  [:woke (assoc input :observed (server/call! @(actor-cell) :get))])

(defn stop-server [input]
  (server/stop! @(actor-cell))
  (reset! (actor-cell) nil)
  [:stopped input])

(defn fixture [] {:actor (atom nil)})

(defn teardown! [{:keys [actor]}]
  (when-let [process @actor]
    (when (actor/alive? process)
      (server/stop! process :normal 1000))
    (reset! actor nil)))

(defn trace! [target fixture input]
  (run/trace-of
   (run/run target fixture input)))
