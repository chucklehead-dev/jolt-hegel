(ns hooks.hegel
  (:require [clj-kondo.hooks-api :as api]))

(defn clojure-test-with
  "Expose hegel.clojure-test/with bindings to clj-kondo as an ordinary let."
  [{:keys [node]}]
  (let [[_ _options bindings & body] (:children node)]
    {:node (api/list-node
            (list* (api/token-node 'let) bindings body))}))

(defn defspec
  "Expose a callable defspec as its two public function arities."
  [{:keys [node]}]
  (let [[_ name & declarations] (:children node)
        property (last declarations)
        no-arguments (api/vector-node [])
        num-tests (api/token-node 'num-tests)
        options (api/token-node 'options)
        override-arguments
        (api/vector-node [num-tests (api/token-node '&) options])
        override-body
        (api/list-node [(api/token-node 'do) num-tests options property])]
    {:node
     (api/list-node
      [(api/token-node 'defn)
       name
       (api/list-node [no-arguments property])
       (api/list-node [override-arguments override-body])])}))

(defn try-catch-all
  "Expose the portable catch binding to clj-kondo as an ordinary catch."
  [{:keys [node]}]
  (let [[_ try-form binding & catch-forms] (:children node)]
    {:node
     (api/list-node
      [(api/token-node 'try)
       try-form
       (api/list-node
        (list* (api/token-node 'catch)
               (api/token-node 'Throwable)
               binding
               catch-forms))])}))

(defn typed-declaration
  "Treat dev-only Typed Clojure declarations as data for lint purposes.
  Typed Clojure itself validates their syntax and meaning in the typed-check
  job; ignoring their children here lets clj-kondo analyze the surrounding
  ordinary Clojure definitions without interpreting type syntax as code."
  [_]
  {:node (api/list-node [(api/token-node 'comment)])})

(defn vibe-for-all
  "Expose (for-all opts [binding generator ...] body) to clj-kondo as the
  function over a keyword binding map that the real macro builds."
  [{:keys [node]}]
  (let [[_ opts bindings & body] (:children node)
        pairs (partition 2 (:children bindings))
        property (api/list-node
                  (list* (api/token-node 'fn)
                         (api/vector-node
                          [(api/map-node [(api/keyword-node :keys)
                                          (api/vector-node (map first pairs))])])
                         ;; A property may ignore some generated inputs.
                         [(api/list-node
                           (list* (api/token-node 'let)
                                  (api/vector-node [(api/token-node '_)
                                                    (api/vector-node (map first pairs))])
                                  body))]))]
    {:node
     (api/list-node
      (list* (api/list-node
              [(api/token-node 'fn)
               (api/vector-node [(api/token-node '_opts) (api/token-node '&)
                                 (api/token-node '_generators)])
               property])
             opts
             (map second pairs)))}))
