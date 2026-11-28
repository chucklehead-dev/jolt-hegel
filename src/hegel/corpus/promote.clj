(ns hegel.corpus.promote
  "JVM CLI for preparing a reviewable corpus and proposed consumer pin."
  (:require [clojure.java.io :as io]
            [hegel.corpus :as corpus])
  (:import (java.nio ByteBuffer)
           (java.nio.charset StandardCharsets)
           (java.nio.file Files OpenOption StandardOpenOption)))

(defn- read-envelope [source]
  ;; The outer codec permits 2 Mi UTF-16 units. UTF-8 needs at most three
  ;; bytes per unit. Reject malformed input instead of substituting characters.
  (with-open [input (io/input-stream (io/file source))]
    (let [limit (* 3 2097152)
          bytes (.readNBytes input (inc limit))]
      (when (> (alength bytes) limit)
        (throw (ex-info "candidate corpus exceeds the transport limit" {})))
      (corpus/decode (str (.decode (.newDecoder StandardCharsets/UTF_8)
                                   (ByteBuffer/wrap bytes)))))))

(defn -main [& args]
  (when-not (= 3 (count args))
    (throw (ex-info "Usage: hegel.corpus.promote CANDIDATE NEW-CORPUS NEW-PROPOSED-PIN" {})))
  (let [[source target pin] args
        envelope (read-envelope source)
        proposed (corpus/proposed-pin envelope)
        outputs [[target (corpus/encode envelope)] [pin (str (pr-str proposed) "\n")]]
        created (atom [])]
    (try
      (doseq [[filename contents] outputs]
        (let [path (.toPath (io/file filename))]
          (with-open [out (Files/newOutputStream path (into-array OpenOption [StandardOpenOption/CREATE_NEW
                                                                              StandardOpenOption/WRITE]))]
            (swap! created conj path)
            (.write out (.getBytes ^String contents StandardCharsets/UTF_8)))))
      (catch Throwable e
        (doseq [path (reverse @created)]
          (try (Files/deleteIfExists path)
               (catch Exception cleanup (.addSuppressed e cleanup))))
        (throw e)))))
