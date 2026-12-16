(ns pilot.newsroom
  (:require [clojure.edn :as edn]
            [newsroom.news :as news]
            [newsroom.news-spec]
            [pilot.runner :as runner]
            [writ.hegel :as writ-hegel]))

(def laws
  ['fragments-and-tracking-do-not-make-a-new-story
   'different-stories-keep-different-urls
   'the-first-copy-of-each-story-is-kept-in-order
   'a-calendar-day-is-valid])

(def run-options
  {:test-cases 100
   :seed 20261223
   :database ""
   :verbosity :quiet})

(def coverage
  {'fragments-and-tracking-do-not-make-a-new-story
   {:min-conclusion-checks 100}
   'different-stories-keep-different-urls
   {:min-hypothesis-true 100
    :min-hypothesis-false 1
    :min-conclusion-checks 100}
   'the-first-copy-of-each-story-is-kept-in-order
   {:min-conclusion-checks 100}
   'a-calendar-day-is-valid
   {:min-conclusion-checks 100}})

(defn- check [selected]
  (writ-hegel/check-laws
   'newsroom.news-spec
   {:laws selected
    :law-coverage (select-keys coverage selected)
    :run-options run-options}))

(defn- final-failure [report]
  (let [result (get-in report [:runs 0 :result])]
    (or (first (:final result)) (first (:failures result)))))

(defn- coverage-evidence [report]
  (into (sorted-map)
        (map (fn [{:keys [law law-coverage]}]
               [law (select-keys law-coverage
                                 [:logic :counts :requirements :passed?])]))
        (:runs report)))

(defn- stable-report [good bad]
  (let [failure (final-failure bad)
        data (ex-data (:exception failure))]
    {:good {:ok (:ok good)
            :laws (mapv (juxt :law :ok :status) (:runs good))
            :coverage (coverage-evidence good)
            :generators (get-in good [:provenance :input-generators])}
     :control {:ok (:ok bad)
               :status (:status bad)
               :reproduced? (:reproduced? failure)
               :law (:writ/law data)
               :origin (:hegel/origin data)
               :input (:input data)}}))

(defn- qualify []
  (let [good (check laws)
        bad (with-redefs [news/canonical-url identity]
              (check ['fragments-and-tracking-do-not-make-a-new-story]))
        stable (stable-report good bad)
        generator-laws (get-in good [:provenance :input-generators :laws])]
    (runner/require! :newsroom-laws
                     (and (boolean (re-matches #"[0-9a-f]{64}"
                                                (or (System/getenv
                                                     "PILOT_NEWSROOM_SPEC_SHA256")
                                                    "")))
                          (:ok good)
                          (= laws (mapv :law (:runs good)))
                          (every? :passed? (vals (coverage-evidence good))))
                     {:report good})
    (runner/require! :newsroom-derived-collections
                     (and (every? #(= :derived (:source %))
                                  (vals generator-laws))
                          (= [:list :list]
                             (mapv :kind
                                   (get-in generator-laws
                                           ['the-first-copy-of-each-story-is-kept-in-order
                                            :domains]))))
                     {:generators generator-laws})
    (runner/require! :newsroom-canonical-url-control
                     (and (not (:ok bad))
                          (= :failed (:status bad))
                          (true? (get-in stable [:control :reproduced?]))
                          (= 'fragments-and-tracking-do-not-make-a-new-story
                             (get-in stable [:control :law]))
                          (= "hegel.writ/law-failed/newsroom.news-spec/fragments-and-tracking-do-not-make-a-new-story"
                             (get-in stable [:control :origin])))
                     {:report bad})
    stable))

(defn -main [& args]
  (let [[mode output] args
        _ (runner/check-pins! :newsroom)
        path (str output "/newsroom-law-report.edn")]
    (when-not (#{"run" "replay"} mode)
      (throw (ex-info "Expected: run|replay OUTPUT-DIRECTORY" {:args args})))
    (let [actual (qualify)]
      (if (= mode "run")
        (spit path (pr-str actual))
        (let [expected (edn/read-string (slurp path))]
          (runner/require! :newsroom-fresh-requalification
                           (= expected actual)
                           {:expected expected :actual actual})))
      (println "PASS Newsroom Writ/Hegel laws and canonical-url control"))))
