(ns run
  "nbb entry point. nbb finds test-runner beside this script, so the
  classpath holds only jolt-hegel's src, with no platform path separator."
  (:require [test-runner]))

(test-runner/main)
