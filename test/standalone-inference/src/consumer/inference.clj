(ns consumer.inference)

(defprotocol Scaled
  (scaled [cell]))

(defrecord Cell [value]
  Scaled
  (scaled [_] (* value 2.0)))

(def ^:dynamic *operation* (fn [value] (* value 2.0)))

(defn- throws? [class f]
  (try
    (f)
    false
    (catch Throwable error
      (instance? class error))))

(defn- rewritten-records []
  [(scaled (assoc (->Cell 1.5) :value 3))
   (throws? ClassCastException #(scaled (update (->Cell 1.5) :value str)))
   (scaled (merge (->Cell 1.5) {:value 4}))
   (scaled (map->Cell {:value 2.5}))])

(defn- absent-vector-values []
  [(let [value (first (filterv pos? [-1.0]))]
     (if (nil? value) :missing value))
   (let [value (second [1.0])]
     (if (nil? value) :missing value))
   (let [value (nth [1.0 2.0] 4 nil)]
     (if (nil? value) :missing value))
   (throws? NullPointerException #(* 2.0 (peek (filterv pos? [-1.0]))))])

(defn- guarded-arithmetic [cell]
  (let [value (:value cell)]
    (if (some? value)
      (* value 2.0)
      0.0)))

(defn -main [& _]
  (assert (= [6.0 true 8.0 5.0] (rewritten-records)))
  (assert (= [:missing :missing :missing true] (absent-vector-values)))
  (assert (= "3" (binding [*operation* str] (*operation* 3))))
  (assert (= 5.0 (guarded-arithmetic (->Cell 2.5))))
  (assert (= 0.0 (guarded-arithmetic (->Cell nil))))
  (println "PASS standalone inference contracts"))
