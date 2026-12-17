(ns vibe.check.conformance.result
  "Version 1 of the vibe.check trial and run result contract.

  Results are plain maps. Nothing here extends a protocol to Object; callers use
  the predicates below. `explain-run` and `explain-trial` return a vector of
  problems, empty when the value conforms. See docs/VIBE_CHECK_CONTRACT.md.")

(def result-version 1)

;; ---------------------------------------------------------------------------
;; Vocabulary

(def trial-outcomes
  "A single evaluation of a property against one set of inputs."
  #{:pass :fail :discard})

(def run-statuses
  "The outcome of a whole run. Exactly one applies.

  :pass         the requested number of valid trials passed, or the engine
                proved there are no other inputs (see :completion)
  :fail         a trial failed; :failure carries original and minimal evidence
  :exhausted    the engine could not produce enough valid trials (discards)
  :unsupported  the property needs a capability the engine lacks
  :error        the engine or the property definition is broken; not a verdict"
  #{:pass :fail :exhausted :unsupported :error})

(def failure-kinds
  ":falsified when the property returned a falsy value, :thrown when it threw."
  #{:falsified :thrown})

(def discard-classes
  ":assumption when the property called assume!, :generator when a filtering
  generator (such-that / filter) could not find a value."
  #{:assumption :generator})

(def discard-behaviours
  "The discard class of a run, compared across engines instead of counts:
  :none (no trial discarded), :some (some discarded, run finished), :all (the
  run was exhausted)."
  #{:none :some :all})

(def capabilities
  "Capabilities an engine may offer and a property may require.

  Trial-context operations (each needs its own capability):
    :draw-during-trial  draw! inside the property body
    :target             target! a numeric score for guided search
    :events             event! a categorical label
    :observations       observe! a numeric value
  Assumptions:
    :assume             assume! inside the property body
  Run and replay:
    :shrinking          minimise a failing example
    :native-replay      reproduce a failure from an engine-specific reference
    :portable-replay    re-run a concrete example (always engine-independent)"
  #{:draw-during-trial :target :events :observations :assume
    :shrinking :native-replay :portable-replay})

(def trial-capabilities
  "Capabilities that a property body can exercise through the trial context."
  #{:draw-during-trial :target :events :observations :assume})

(def unsupported-phases
  ":preflight  refused from the declared :requires before any trial ran
  :compile    a generator description cannot be compiled faithfully
  :trial      an undeclared operation reached an incapable engine mid-run"
  #{:preflight :compile :trial})

(def error-phases #{:compile :run})

(def completions
  "How a :pass run ended.
  :trials        at least :requested valid trials passed
  :search-space  fewer valid trials passed because the engine proved it had
                 tried every distinct input (e.g. a property with no inputs)"
  #{:trials :search-space})

(def count-keys #{:requested :trials :passed :discarded})

;; ---------------------------------------------------------------------------
;; Predicates

(defn- problem [path message] {:path path :message message})

(defn- nonneg-int? [x] (and (integer? x) (not (neg? x))))

(defn explain-cause [path cause]
  (cond
    (not (map? cause)) [(problem path "cause must be a map")]
    (not (failure-kinds (:kind cause)))
    [(problem (conj path :kind) "cause :kind must be :falsified or :thrown")]
    (and (= :thrown (:kind cause)) (not (string? (:type cause))))
    [(problem (conj path :type) "thrown cause needs a :type string")]
    :else []))

(defn explain-trial
  "Problems with a trial outcome map, or [] when it conforms."
  ([trial] (explain-trial [] trial))
  ([path trial]
   (cond
     (not (map? trial)) [(problem path "trial must be a map")]
     (not (trial-outcomes (:outcome trial)))
     [(problem (conj path :outcome) "unknown trial outcome")]
     :else
     (cond-> []
       (not (map? (:bindings trial)))
       (conj (problem (conj path :bindings) "trial :bindings must be a keyword-keyed map"))

       (and (map? (:bindings trial)) (not (every? keyword? (keys (:bindings trial)))))
       (conj (problem (conj path :bindings) "binding keys must be keywords"))

       (= :fail (:outcome trial))
       (into (explain-cause (conj path :cause) (:cause trial)))

       (and (not= :fail (:outcome trial)) (contains? trial :cause))
       (conj (problem (conj path :cause) "only failing trials carry a :cause"))

       (and (= :discard (:outcome trial)) (not (discard-classes (:discard trial))))
       (conj (problem (conj path :discard) "discarded trial needs a :discard class"))))))

(defn trial? [x] (empty? (explain-trial x)))

(def ^:private status-keys
  "Status-specific keys. A key belongs to exactly one status."
  {:pass #{:completion}
   :fail #{:failure}
   :exhausted #{:exhausted}
   :unsupported #{:unsupported}
   :error #{:error}})

(defn- explain-status-payload [run]
  (let [status (:status run)]
    (case status
      :pass
      (let [{:keys [requested passed]} (:counts run)]
        (cond-> []
          (not (completions (:completion run)))
          (conj (problem [:completion] ":pass needs :completion :trials or :search-space"))
          (and (= :trials (:completion run)) (integer? requested) (integer? passed)
               (< passed requested))
          (conj (problem [:counts :passed] ":completion :trials needs at least :requested valid trials"))))

      :fail
      (let [{:keys [original minimal]} (:failure run)]
        (cond-> []
          (not (map? (:failure run)))
          (conj (problem [:failure] ":fail needs :failure"))
          (map? (:failure run))
          (-> (into (explain-trial [:failure :original] original))
              (into (explain-trial [:failure :minimal] minimal)))
          (and original (not= :fail (:outcome original)))
          (conj (problem [:failure :original :outcome] "original evidence must be a failing trial"))
          (and minimal (not= :fail (:outcome minimal)))
          (conj (problem [:failure :minimal :outcome] "minimal evidence must be a failing trial"))))

      :exhausted
      (cond-> []
        (not (discard-classes (get-in run [:exhausted :discard])))
        (conj (problem [:exhausted :discard] ":exhausted needs a discard class")))

      :unsupported
      (let [{caps :capabilities phase :phase} (:unsupported run)]
        (cond-> []
          (not (unsupported-phases phase))
          (conj (problem [:unsupported :phase] "unknown unsupported phase"))
          (and (not= :compile phase)
               (not (and (set? caps) (seq caps) (every? capabilities caps))))
          (conj (problem [:unsupported :capabilities] "needs a non-empty set of known capabilities"))
          (and (= :compile phase) (not (vector? (get-in run [:unsupported :generator]))))
          (conj (problem [:unsupported :generator] "compile refusal names the generator description"))))

      :error
      (cond-> []
        (not (string? (get-in run [:error :message])))
        (conj (problem [:error :message] ":error needs a message"))
        (not (error-phases (get-in run [:error :phase])))
        (conj (problem [:error :phase] "unknown error phase")))

      [])))

(defn explain-run
  "Problems with a run result map, or [] when it conforms to version 1."
  [run]
  (if-not (map? run)
    [(problem [] "run result must be a map")]
    (let [status (:status run)
          counts (:counts run)
          foreign (for [[s ks] status-keys
                        :when (not= s status)
                        k ks
                        :when (contains? run k)]
                    (problem [k] (str k " is only allowed when :status is " s)))]
      (cond-> (vec foreign)
        (not= result-version (:vibe.check/result run))
        (conj (problem [:vibe.check/result] "unsupported result version"))

        (not (run-statuses status))
        (conj (problem [:status] "unknown run status"))

        (not (keyword? (get-in run [:engine :id])))
        (conj (problem [:engine :id] "engine identity is required"))

        (not (and (set? (:requires run)) (every? capabilities (:requires run))))
        (conj (problem [:requires] ":requires must be a set of known capabilities"))

        (not (and (set? (:capabilities-used run)) (every? capabilities (:capabilities-used run))))
        (conj (problem [:capabilities-used] ":capabilities-used must be a set of known capabilities"))

        (not (and (map? counts) (= count-keys (set (keys counts)))
                  (every? nonneg-int? (vals counts))))
        (conj (problem [:counts] ":counts needs non-negative :requested :trials :passed :discarded"))

        (not (discard-behaviours (:discards run)))
        (conj (problem [:discards] ":discards must be :none, :some or :all"))

        (not (and (map? (:property run))
                  (string? (get-in run [:property :origin]))
                  (string? (get-in run [:property :fingerprint]))))
        (conj (problem [:property] "property identity needs :origin and :fingerprint"))

        (run-statuses status)
        (into (explain-status-payload run))))))

(defn run? [x] (empty? (explain-run x)))

(defn pass? [run] (= :pass (:status run)))
(defn fail? [run] (= :fail (:status run)))
(defn exhausted? [run] (= :exhausted (:status run)))
(defn unsupported? [run] (= :unsupported (:status run)))
(defn error? [run] (= :error (:status run)))

(defn verdict?
  "True when the run says something about the property: pass, fail or
  exhausted. :unsupported and :error are never verdicts."
  [run]
  (contains? #{:pass :fail :exhausted} (:status run)))

(defn semantic-outcome
  "The engine-independent projection that the shared corpus compares. Seeds,
  counts, exact minima and engine data are deliberately excluded."
  [run]
  (cond-> {:status (:status run) :discards (:discards run)}
    (fail? run) (assoc :failure-kind (get-in run [:failure :minimal :cause :kind]))
    (exhausted? run) (assoc :discard-class (get-in run [:exhausted :discard]))
    (unsupported? run) (assoc :unsupported (:unsupported run))))
