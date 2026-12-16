(ns pilot.relatum.malli-domain)

;; One application-owned domain shared by both generated-law backends.
(def row-id-schema [:int {:min -1000 :max 1000}])
