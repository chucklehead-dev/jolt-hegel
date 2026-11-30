#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/src"
cp "$root/test/jolt-consumer/property.clj" "$work/src/"
cd "$work"
echo '{:paths ["src"]}' > deps.edn
# Supply the library paths separately so reload watches only the consumer.
classpath="src:$root/src:$root/resources"
jolt -Scp "$classpath" "$root/test/jolt-consumer/session.clj"
cat > src/broken.clj <<'CLJ'
(ns broken (:require [hegel.clojure-test :as ht]))
(defn invalid-sum []
  (+ "wrong" 1))
(ht/with {} [] (invalid-sum))
CLJ
if jolt -Scp "$classpath" src/broken.clj >compile.log 2>&1; then
  echo "the invalid consumer property unexpectedly compiled"
  exit 1
fi
grep -F 'error[analyze/type-error]' compile.log
grep -F 'broken.clj:3' compile.log || { cat compile.log; exit 1; }
