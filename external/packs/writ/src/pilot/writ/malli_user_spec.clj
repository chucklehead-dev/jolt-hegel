(ns pilot.writ.malli-user-spec
  (:require [pilot.writ.malli-user :refer [roundtrip-user]]
            [writ.spec :refer [ann law spec]]))

(spec pilot.writ.malli-user)

(ann roundtrip-user [Any -> Any])

(law a-user-roundtrips
  ;; The value domain deliberately lives only in the Malli schema used by the
  ;; selected generator backend. Writ owns the law, not a duplicate schema.
  (forall [user Any]
    (= user (roundtrip-user user))))

(law an-active-user-roundtrips
  (forall [user Any]
    (=> (= true (:active user))
        (= user (roundtrip-user user)))))
