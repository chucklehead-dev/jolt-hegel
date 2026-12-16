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

(defn- graph-form? [form]
  (and (seq? form) (= 'graph (first form))))

(defn -main [& [source destination]]
  (when-not (and source destination)
    (throw (ex-info "Expected SOURCE DESTINATION" {})))
  (let [source-forms (forms source)
        graphs (filter graph-form? source-forms)]
    (when-not (= 2 (count graphs))
      (throw (ex-info "Newsroom projection expected exactly two graph forms"
                      {:graphs (count graphs)})))
    (with-open [writer (io/writer destination)]
      (binding [*out* writer]
        (doseq [form (remove graph-form? source-forms)]
          (prn form))))))

(apply -main *command-line-args*)
