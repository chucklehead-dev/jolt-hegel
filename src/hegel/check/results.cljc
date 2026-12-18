(ns hegel.check.results
  "Portable test.check-style trial verdicts with structured evidence.")

(defprotocol Result
  (pass? [result] "A boolean indicating whether the trial passed.")
  (result-data [result] "Structured diagnostic data for the trial, or nil."))

(extend-protocol Result
  ;; ClojureScript's catch-all also covers JavaScript booleans and numbers.
  #?(:cljs default :default Object)
  (pass? [value] (boolean value))
  (result-data [_] nil)

  nil
  (pass? [_] false)
  (result-data [_] nil))
