(ns pilot.writ.malli-domain)

;; This is the sole value-domain definition used by both generated runners.
(def user-schema
  [:map {:closed true}
   [:id [:int {:min -20 :max 20}]]
   [:name [:string {:min 1 :max 12}]]
   [:active :boolean]])
