(ns bench
  "Run: clojure -M -i bench/bench.clj  (from the repo root)"
  (:require [differ.core :as core]))

(defn- event [i]
  {:id i :type :answer :at (* i 1000)
   :payload {:text (str "answer " i) :tags #{:a :b} :scores [i (inc i) (+ i 2)]}})

(defn- step [state i]
  (-> state
      (update :history conj (event i))
      (assoc :turn i)))

(defn- initial []
  {:history [] :turn 0 :flags {:a true :b false}
   :profile {:name "x" :prefs {:lang "en" :level 3}}})

(defn- replay
  "Diff twice per update, as a state machine that records alterations and
  removals separately would."
  [n]
  (loop [s (initial) i 0 sink 0]
    (if (= i n)
      sink
      (let [s' (step s i)]
        (recur s' (inc i)
               (+ sink (count (first (core/diff s s'))) (count (second (core/diff s s')))))))))

(defn- time-ms [f]
  (let [t0 (System/nanoTime)] (f) (/ (- (System/nanoTime) t0) 1e6)))

(dotimes [_ 30] (replay 400))               ; warmup
(let [runs (vec (sort (repeatedly 15 #(time-ms (fn [] (replay 400))))))]
  (println "replay of 400 updates, ms: median" (nth runs 7) "min" (first runs) "max" (peek runs)))
(shutdown-agents)
