(ns pilot.writ.malli-domain)

;; This is the sole value-domain definition used by both generated runners.
(def user-schema
  [:map {:closed true}
   [:id [:int {:min -20 :max 20}]]
   [:name [:string {:min 1 :max 12}]]
   [:active :boolean]])

;; Same shape, but deliberately makes the implication's false path unreachable.
(def active-only-user-schema
  [:map {:closed true}
   [:id [:int {:min -20 :max 20}]]
   [:name [:string {:min 1 :max 12}]]
   [:active [:= true]]])

;; Malli views of Ensemble's real finite Writ data declarations.
(def life-schema
  [:enum [:Running] [:Hibernated] [:Passivated] [:Dead]])

(def event-schema
  [:enum [:Hibernate] [:Passivate] [:Mail] [:Signal] [:Exit]])

;; A deliberately small but heterogeneous shared domain for Ensemble's real
;; repeated-name matcher law.  Both engines must exercise equal and unequal
;; pairs from this same schema.
(def match-value-schema
  [:enum nil false true -1 0 1 :x :y "x"])
