(ns pilot.project-laws
  "Create a law-only source projection without interpreting Writ forms."
  (:require [clojure.java.io :as io]))

(defn- forms [path]
  (with-open [reader (java.io.PushbackReader. (io/reader path))]
    (loop [result []]
      (let [form (read {:eof ::eof} reader)]
        (if (= ::eof form)
          result
          (recur (conj result form)))))))

(defn- behaviour-form? [form]
  (and (seq? form) (contains? '#{graph flow calls} (first form))))

(defn -main [& [source destination]]
  (when-not (and source destination)
    (throw (ex-info "Expected SOURCE DESTINATION" {})))
  (let [source-forms (forms source)
        removed (frequencies (map first (filter behaviour-form? source-forms)))]
    (when-not (= {'graph 2 'flow 1 'calls 2} removed)
      (throw (ex-info "Newsroom projection found unexpected behaviour forms"
                      {:removed removed})))
    (with-open [writer (io/writer destination)]
      (binding [*out* writer]
        (doseq [form (remove behaviour-form? source-forms)]
          (prn form))))))

(apply -main *command-line-args*)
