(ns test-runner
  "Runs the JavaScript smoke tests and sets the process exit code: `main` is
  called by nbb (through run.cljs) and by shadow-cljs builds."
  (:require [clojure.test :as t]
            [smoke-test]))

;; Async tests finish after run-tests returns, so take the verdict from the
;; summary cljs.test reports at the end of the whole run.
(defonce ^:private finished? (atom false))

(defmethod t/report [::t/default :end-run-tests] [{:keys [test fail error]}]
  (reset! finished? true)
  (when (zero? test)
    ;; A build that dropped its tests must not pass.
    (println "FAIL: no tests ran"))
  (when (or (zero? test) (pos? (+ fail error)))
    (set! (.-exitCode js/process) 1)))

(defn main [& _]
  ;; A test whose promise never settles leaves nothing for Node to wait on,
  ;; so the process would exit quietly with status 0.
  (.on js/process "exit"
       (fn [_]
         (when-not @finished?
           (println "FAIL: the test run never finished; an async test did not settle")
           (set! (.-exitCode js/process) 1))))
  (t/run-tests 'smoke-test))

