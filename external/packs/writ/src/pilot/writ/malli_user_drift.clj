(ns pilot.writ.malli-user-drift)

(defn roundtrip-user [user]
  (update user :active not))
