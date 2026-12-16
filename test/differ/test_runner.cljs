(ns differ.test-runner
  "Runs every test namespace when loaded. Build and run on node:
  clojure -M:cljs-test && node target/cljs-test/main.js"
  (:require [cljs.test :as t]
            [differ.core-test]
            [differ.diff-test]
            [differ.gen-test]
            [differ.identical-test]
            [differ.patch-test]))

(defmethod t/report [:cljs.test/default :end-run-tests] [m]
  (when-not (t/successful? m)
    (set! (.-exitCode js/process) 1)))

(t/run-tests 'differ.core-test
             'differ.diff-test
             'differ.gen-test
             'differ.identical-test
             'differ.patch-test)
