(ns hegel.transducer-program-smoke
  "Portable generated transducer programs shared by every host smoke."
  (:require [hegel.check.generators :as gen]
            [hegel.core :as h]
            [hegel.host :as host]))

(defn- increment-number [value]
  (if (number? value) (inc value) value))

(defn- decrement-number [value]
  (if (number? value) (dec value) value))

(defn- odd-number? [value]
  (and (number? value) (odd? value)))

(defn- positive-number? [value]
  (and (number? value) (pos? value)))

(defn- action->xf [[operation argument]]
  (case operation
    :take (take argument)
    :drop (drop argument)
    :map-inc (map increment-number)
    :map-dec (map decrement-number)
    :filter-odd (filter odd-number?)
    :filter-pos (filter positive-number?)
    :mapcat-duplicate (mapcat #(vector % %))
    :partition-all (partition-all argument)
    :take-nth (take-nth argument)
    :take-while-pos (take-while positive-number?)
    :partition-by-odd (partition-by odd-number?)
    :keep-indexed (keep-indexed (fn [index _] index))
    :map-indexed (map-indexed (fn [index item]
                                (if (number? item) (+ index item) index)))
    :distinct (distinct)
    :dedupe (dedupe)
    :interpose (interpose argument)))

(defn- action->seq [values [operation argument]]
  (case operation
    :take (take argument values)
    :drop (drop argument values)
    :map-inc (map increment-number values)
    :map-dec (map decrement-number values)
    :filter-odd (filter odd-number? values)
    :filter-pos (filter positive-number? values)
    :mapcat-duplicate (mapcat #(vector % %) values)
    :partition-all (partition-all argument values)
    :take-nth (take-nth argument values)
    :take-while-pos (take-while positive-number? values)
    :partition-by-odd (partition-by odd-number? values)
    :keep-indexed (keep-indexed (fn [index _] index) values)
    :map-indexed (map-indexed (fn [index item]
                                (if (number? item) (+ index item) index))
                              values)
    :distinct (distinct values)
    :dedupe (dedupe values)
    :interpose (interpose argument values)))

(defn- program-generator []
  (let [strict-count gen/s-pos-int
        action
        (gen/one-of
         [(gen/fmap #(vector :take %) strict-count)
          (gen/fmap #(vector :drop %) gen/pos-int)
          (gen/return [:map-inc nil])
          (gen/return [:map-dec nil])
          (gen/return [:filter-odd nil])
          (gen/return [:filter-pos nil])
          (gen/return [:mapcat-duplicate nil])
          (gen/fmap #(vector :partition-all %) strict-count)
          (gen/fmap #(vector :take-nth %) strict-count)
          (gen/return [:take-while-pos nil])
          (gen/return [:partition-by-odd nil])
          (gen/return [:keep-indexed nil])
          (gen/return [:map-indexed nil])
          (gen/return [:distinct nil])
          (gen/return [:dedupe nil])
          (gen/fmap #(vector :interpose %) gen/small-integer)])
        risky-prefix
        (gen/one-of
         [(gen/let [size strict-count]
            [[:partition-all size] [:map-indexed nil]])
          (gen/return [[:mapcat-duplicate nil] [:keep-indexed nil]])
          (gen/let [size strict-count]
            [[:map-indexed nil] [:take size]])
          (gen/let [size strict-count]
            [[:partition-all size] [:take size]])
          (gen/return [[:dedupe nil] [:map-indexed nil]])])]
    (gen/let [values (gen/vector gen/small-integer 0 20)
              prefix risky-prefix
              tail (gen/vector action 0 3)]
      {:values values :actions (into prefix tail)})))

(def ^:private operation-labels
  ["transducer/take" "transducer/drop" "transducer/map-inc"
   "transducer/map-dec" "transducer/filter-odd" "transducer/filter-pos"
   "transducer/mapcat-duplicate" "transducer/partition-all"
   "transducer/take-nth" "transducer/take-while-pos"
   "transducer/partition-by-odd" "transducer/keep-indexed"
   "transducer/map-indexed" "transducer/distinct" "transducer/dedupe"
   "transducer/interpose"])

(def ^:private risky-pair-labels
  #{"transducer/pair/partition-all->map-indexed"
    "transducer/pair/mapcat-duplicate->keep-indexed"
    "transducer/pair/map-indexed->take"
    "transducer/pair/partition-all->take"
    "transducer/pair/dedupe->map-indexed"})

(defn- broken-action->xf [[operation :as action]]
  (if (= :map-indexed operation)
    (map-indexed (fn [_ item] item))
    (action->xf action)))

(defn- evaluate-route [route values actions thunk]
  (host/try-catch-all
   (thunk)
   _error
   (throw (ex-info "portable transducer route failed"
                   {:type ::route-error
                    :hegel/origin "transducer-program/route-error"
                    :route route
                    :values values
                    :actions actions}))))

(defn- route-results [values actions xf]
  (let [routes
        {:transduce (evaluate-route :transduce values actions
                                    #(transduce xf conj [] values))
         :into (evaluate-route :into values actions
                               #(into [] xf values))}]
    ;; jank does not yet implement clojure.core/sequence or expose eduction.
    ;; Its qualification still compares the direct sequence program with two
    ;; independent transducer execution paths; other hosts qualify both APIs.
    #?(:jank routes
       :default
       (assoc routes
              :sequence (evaluate-route :sequence values actions
                                        #(vec (sequence xf values)))
              :eduction (evaluate-route :eduction values actions
                                        #(vec (eduction xf values)))))))

(defn- require-agreement! [values actions xf-for-action]
  (let [xf (apply comp (map xf-for-action actions))
        expected (evaluate-route :direct-sequence values actions
                                 #(vec (reduce action->seq values actions)))
        results (route-results values actions xf)]
    (when-not (every? #(= expected %) (vals results))
      (throw (ex-info "generated transducer program disagrees"
                      {:values values :actions actions
                       :expected expected :routes results})))))

(defn qualify!
  "Run the portable semantic property and its planted indexed-transform control."
  []
  (let [generator (program-generator)
        requirements
        (into {} (map #(vector % {:min-count 1})
                      (into operation-labels risky-pair-labels)))
        result
        (h/run-test!
         {:test-cases 150
          :seed 20261217
          :database ""
          :verbosity :quiet
          :phases [:generate]
          :coverage {:scope :generation-only :requirements requirements}}
         (fn [_]
           (let [{:keys [values actions]} (h/draw! generator)]
             (doseq [[operation] actions]
               (h/event! (str "transducer/" (name operation))))
             (doseq [[[left] [right]] (partition 2 1 actions)
                     :let [label (str "transducer/pair/" (name left)
                                      "->" (name right))]
                     :when (contains? risky-pair-labels label)]
               (h/event! label))
             (require-agreement! values actions action->xf))))
        control
        (h/run-test!
         {:test-cases 80
          :seed 20261217
          :database ""
          :verbosity :quiet}
         (fn [_]
           (let [{:keys [values actions]} (h/draw! generator)]
             (require-agreement! values actions broken-action->xf))))]
    {:result result :control control :requirements requirements}))

(defn passed?
  "True when the semantic property passed with every required coverage label."
  [{:keys [result requirements]}]
  (let [checks (get-in result [:coverage :checks])]
    (and (:passed? result)
         (= (count requirements) (count checks))
         (every? :passed? checks))))

(defn control-detected?
  "True when the planted defect failed and reproduced after shrinking."
  [{:keys [control]}]
  (and (not (:passed? control))
       (true? (get-in control [:failures 0 :reproduced?]))))
