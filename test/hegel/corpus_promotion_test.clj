(ns hegel.corpus-promotion-test
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.test :refer [deftest is]]
            [hegel.corpus :as corpus]
            [hegel.corpus.promote :as promote]
            [hegel.corpus-test :as fixtures])
  (:import (java.nio.file FileAlreadyExistsException Files)
           (java.nio.file.attribute FileAttribute)))

(deftest promote-into-new-files-only
  (let [dir (.toFile (Files/createTempDirectory "corpus-promotion" (make-array FileAttribute 0)))
        source (io/file dir "candidate.edn")
        target (io/file dir "corpus.edn")
        pin (io/file dir "pin.edn")
        run! #(promote/-main (str source) (str target) (str pin))
        envelope (corpus/seal fixtures/payload)]
    (try
      (spit source (corpus/encode envelope))
      (run!)
      (is (= fixtures/payload (corpus/consume! (edn/read-string (slurp pin))
                                               (corpus/decode (slurp target)))))
      (spit target "keep corpus")
      (is (thrown? FileAlreadyExistsException (run!)))
      (is (= "keep corpus" (slurp target)))
      (io/delete-file target)
      (spit pin "keep pin")
      (is (thrown? FileAlreadyExistsException (run!)))
      (is (= "keep pin" (slurp pin)))
      (is (not (.exists target)))
      (io/delete-file pin)
      (is (thrown? FileAlreadyExistsException (promote/-main (str source) (str target) (str target))))
      (spit source (corpus/encode (assoc envelope :sha256 (apply str (repeat 64 "0")))))
      (is (thrown? clojure.lang.ExceptionInfo (run!)))
      (is (not-any? #(.exists %) [target pin]))
      (finally (doseq [file [pin target source dir]] (io/delete-file file true))))))
