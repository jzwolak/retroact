(ns retroact.scroll-pane-test
  "Tests for the attributes of :scroll-pane that hold a component.

   Each test renders through Retroact. The root of the view is a :panel, not a
   :frame, so the tests also run in a headless JVM."
  (:require [clojure.test :refer :all]
            [retroact.core :as r]
            [retroact.swing.util :as su])
  (:import (javax.swing JLabel JPanel JScrollPane JTextArea SwingUtilities)))

(defn- scroll-pane-view
  "The view of the scroll pane. The view has :row-header-view only when the app
   state has a view for the row header."
  [app-val]
  (cond-> {:class         :scroll-pane
           :id            ::scroll-pane
           :viewport-view {:class :text-area :text "line 1\nline 2"}}
    (:row-header app-val) (assoc :row-header-view (:row-header app-val))))

(defn- scroll-pane-render [app-ref app-val]
  {:class    :panel
   :contents [(scroll-pane-view app-val)]})

(defn- on-edt
  "Run f on the EDT and return the result of f."
  [f]
  (let [result (promise)]
    (SwingUtilities/invokeAndWait (fn deliver-result [] (deliver result (f))))
    @result))

(defn- render-scroll-pane!
  "Merge changes into the app state and wait until Retroact rendered the scroll
   pane for the new state. Return the JScrollPane. Retroact stores the view of a
   component on that component after Retroact applied all attributes of the
   view. Thus the stored view shows that the render is complete."
  [app-ref changes]
  (let [expected-view (scroll-pane-view (swap! app-ref merge changes))
        deadline (+ (System/currentTimeMillis) 5000)]
    (loop []
      (let [scroll-pane (r/get-comp ::scroll-pane)]
        (cond
          (and scroll-pane (= expected-view (on-edt (fn stored-view [] (su/get-view scroll-pane))))) scroll-pane
          (< deadline (System/currentTimeMillis))
          (throw (ex-info "Retroact did not render the scroll pane" {:view expected-view}))
          :else (do (Thread/sleep 10) (recur)))))))

(defn- create-scroll-pane!
  "Create a Retroact app that shows one scroll pane and return the app-ref."
  [app-val]
  (let [app-ref (r/init-app-ref (atom app-val))]
    (r/create-comp app-ref {:render scroll-pane-render})
    app-ref))

(defn- row-header-view
  "The component in the row header of the scroll pane, or nil."
  [^JScrollPane scroll-pane]
  (on-edt (fn get-row-header-view [] (some-> (.getRowHeader scroll-pane) (.getView)))))

(defn- label-text [^JLabel label]
  (on-edt (fn get-label-text [] (.getText label))))

(deftest scroll-pane-has-no-row-header-view-when-the-view-has-none
  (let [app-ref (create-scroll-pane! {})
        ^JScrollPane scroll-pane (render-scroll-pane! app-ref {})]
    (is (nil? (row-header-view scroll-pane)))
    (is (instance? JTextArea (on-edt (fn get-viewport-view [] (.getView (.getViewport scroll-pane)))))
        "Precondition: the scroll pane shows the viewport view.")))

(deftest row-header-view-is-built-from-the-view
  (let [app-ref (create-scroll-pane! {:row-header {:class :label :text "1"}})
        scroll-pane (render-scroll-pane! app-ref {})
        header (row-header-view scroll-pane)]
    (is (instance? JLabel header) "The row header holds the component of :row-header-view.")
    (is (= "1" (label-text header)))))

(deftest row-header-view-is-added-to-a-scroll-pane-that-had-none
  (let [app-ref (create-scroll-pane! {})
        scroll-pane (render-scroll-pane! app-ref {})]
    (is (nil? (row-header-view scroll-pane)) "Precondition: the scroll pane has no row header view.")
    (render-scroll-pane! app-ref {:row-header {:class :label :text "1"}})
    (is (= "1" (label-text (row-header-view scroll-pane))))))

(deftest row-header-view-is-updated-in-place
  (let [app-ref (create-scroll-pane! {:row-header {:class :label :text "1"}})
        scroll-pane (render-scroll-pane! app-ref {})
        header (row-header-view scroll-pane)]
    (render-scroll-pane! app-ref {:row-header {:class :label :text "2"}})
    (is (identical? header (row-header-view scroll-pane))
        "The class of the row header view did not change. Retroact must keep the component.")
    (is (= "2" (label-text header)) "Retroact must apply the changed attribute to the kept component.")))

(deftest row-header-view-is-replaced-when-its-class-changes
  (let [app-ref (create-scroll-pane! {:row-header {:class :label :text "1"}})
        scroll-pane (render-scroll-pane! app-ref {})]
    (is (instance? JLabel (row-header-view scroll-pane)) "Precondition: the row header view is a label.")
    (render-scroll-pane! app-ref {:row-header {:class :panel}})
    (is (instance? JPanel (row-header-view scroll-pane)))))

(deftest row-header-view-is-removed-when-the-view-drops-it
  (let [app-ref (create-scroll-pane! {:row-header {:class :label :text "1"}})
        scroll-pane (render-scroll-pane! app-ref {})]
    (is (some? (row-header-view scroll-pane)) "Precondition: the scroll pane has a row header view.")
    (render-scroll-pane! app-ref {:row-header nil})
    (is (nil? (row-header-view scroll-pane)))))
