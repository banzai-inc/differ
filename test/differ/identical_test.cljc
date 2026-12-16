(ns differ.identical-test
  "The diff functions skip subtrees that are `identical?`. These tests show
  the shortcut returns what the full walk returns, in value and in type."
  (:require [differ.core :as core]
            [differ.diff :as diff]
            #?(:clj [clojure.test :refer [deftest is testing]]
               :cljs [cljs.test :refer-macros [deftest is testing]])
            #?(:clj [clojure.test.check.clojure-test :refer [defspec]]
               :cljs [clojure.test.check.clojure-test :refer-macros [defspec]])
            [clojure.test.check.generators :as gen]
            [clojure.test.check.properties :as prop]))

(defrecord Rec [x])

(def ^:private nan (/ 0.0 0.0))

(defn- deep-copy
  "Copy of x that shares no non-empty collection with x. Empty collections
  can be shared singletons, which is harmless."
  [x]
  (cond (record? x) (reduce-kv (fn [r k v] (assoc r k (deep-copy v))) x x)
        (map? x)    (into (empty x) (map (fn [[k v]] [k (deep-copy v)])) x)
        (vector? x) (into [] (map deep-copy) x)
        (set? x)    (into (empty x) (map deep-copy) x)
        (coll? x)   (apply list (map deep-copy x))
        :else       x))

(defn- shared-nodes
  "Count non-empty collections that appear, by identity, in both a and b."
  [a b]
  (cond (and (coll? a) (coll? b) (seq a) (identical? a b)) 1
        (and (map? a) (map? b))
        (reduce + 0 (map (fn [[k v]] (shared-nodes v (get b k))) a))
        (and (sequential? a) (sequential? b))
        (reduce + 0 (map shared-nodes a b))
        :else 0))

(deftest deep-copy-shares-nothing
  (let [x {:a [1 {:b #{1 2}} (list 1 [2])] :c (->Rec [1 2])}
        y (deep-copy x)]
    (is (= x y))
    (is (zero? (shared-nodes x y)))))

(defn- same-type? [a b]
  (and (= a b) (= (type a) (type b))))

;; Expected output for the diff of an input with itself.
(deftest identical-input-matches-baseline
  (let [sorted-map-input (sorted-map :a 1)
        sorted-set-input (sorted-set 1 2)]
    (doseq [[label x alts rems]
            [[:map        {:a {:b 1}}      {}           {}]
             [:sorted-map sorted-map-input {}           {}]
             [:vector     [1 [2]]          []           []]
             [:vector-nil [1 nil]          []           []]
             [:vector-nan [nan]            []           []]
             [:set        #{1 #{2}}        #{}          #{}]
             [:sorted-set sorted-set-input (sorted-set) (sorted-set)]
             [:list       '(1 (2))         '()          '()]
             [:record     (->Rec 1)        (->Rec 1)    {}]
             [:record-in  {:r (->Rec 1)}   {}           {}]
             [:empty-map  {}               {}           {}]
             [:empty-vec  []               []           []]]]
      (testing (name label)
        (is (same-type? alts (diff/alterations x x)))
        (is (same-type? rems (diff/removals x x)))
        (is (= [alts rems] (core/diff x x)))))))

(deftest near-identical-input
  (let [shared {:deep [1 2 {:k #{1 2 3}}] :r (->Rec [1])}
        old {:shared shared :n 1 :v [shared 1 2]}
        new (-> old (assoc :n 2) (update :v conj 3))]
    (is (identical? shared (:shared new)))
    (is (= (core/diff (deep-copy old) (deep-copy new))
           (core/diff old new)))
    (is (= new (core/patch old (core/diff old new))))))

;; A NaN key never matches itself in a lookup, so the full walk reported a
;; small map with a NaN key as different from itself.
(deftest nan-key-map-diffed-against-itself
  (let [m {nan 1}]
    (is (= [{} {}] (core/diff m m)))))

(deftest vector-with-appended-nil
  (is (= [[:+ nil] []] (core/diff [] [nil])))
  (let [v []]
    (is (= [[:+ nil] []] (core/diff v (conj v nil))))))

;; Generative: the shortcut result equals the result on copies that cannot
;; take the shortcut.

(def ^:private key-gen (gen/elements [0 1 :a :b "c" "d" true false nil]))

(def ^:private value-gen
  (gen/recursive-gen gen/container-type
                     (gen/one-of [gen/small-integer gen/boolean gen/keyword gen/string-ascii
                                  (gen/fmap ->Rec gen/small-integer)])))

(def ^:private shared-pair-gen
  (gen/one-of
   [(gen/fmap (fn [[m k v]] [m (assoc m k v)])
              (gen/tuple (gen/map key-gen value-gen) key-gen value-gen))
    (gen/fmap (fn [[m k]] [m (dissoc m k)])
              (gen/tuple (gen/map key-gen value-gen) key-gen))
    (gen/fmap (fn [[v x]] [v (conj v x)])
              (gen/tuple (gen/vector value-gen) value-gen))
    (gen/fmap (fn [[m v]] [{:wrap m :n 1} {:wrap m :n v}])
              (gen/tuple (gen/map key-gen value-gen) value-gen))
    (gen/fmap (fn [[s x]] [s (conj s x)])
              (gen/tuple (gen/set value-gen) value-gen))]))

(defspec shortcut-matches-copies-on-shared-structure
  100
  (prop/for-all [[old new] shared-pair-gen]
                (let [d (core/diff old new)]
                  (and (= d (core/diff (deep-copy old) (deep-copy new)))
                       (= new (core/patch old d))))))

(defspec shortcut-matches-copies-on-unrelated-values
  100
  (prop/for-all [old value-gen
                 new value-gen]
                (= (core/diff old new)
                   (core/diff (deep-copy old) (deep-copy new)))))

(defspec self-diff-is-empty
  100
  (prop/for-all [x (gen/such-that coll? value-gen 100)]
                (let [[a r] (core/diff x x)]
                  (and (or (record? x) (empty? a))
                       (empty? r)
                       (= x (core/patch x [a r]))))))

#?(:clj
   (do
     ;; A collection that is not a map, sequential or set is never walked.
     ;; It must come out as it did before the shortcut existed.
     (deftype Bare [items]
       clojure.lang.IPersistentCollection
       (count [_] (count items))
       (cons [_ x] (Bare. (conj items x)))
       (empty [_] (Bare. []))
       (equiv [this o] (identical? this o))
       clojure.lang.Seqable
       (seq [_] (seq items)))

     (deftest other-collection-types-are-unchanged
       (let [x (Bare. [1 2])]
         (is (identical? x (diff/alterations x x)))
         (is (zero? (count (.-items ^Bare (diff/removals x x)))))))))
