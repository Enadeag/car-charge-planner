package nl.enadeag.carchargeplanner.desktop.dashboard;

import nl.enadeag.carchargeplanner.desktop.dashboard.advice.GridAdviceCard;
import nl.enadeag.carchargeplanner.desktop.dashboard.away.OneOffAwayModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.away.OneOffAwayCard;
import nl.enadeag.carchargeplanner.desktop.dashboard.battery.BatteryCard;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayScroll;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayTabs;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayCard;
import nl.enadeag.carchargeplanner.desktop.dashboard.outlook.DashboardModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.parts.Glyphs;
import nl.enadeag.carchargeplanner.desktop.dashboard.solar.SolarCard;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import java.time.InstantSource;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.value.ObservableValue;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

final class DashboardView extends VBox {

    private final Messages messages;
    private final DayTabs tabs;
    private final DayScroll body = new DayScroll();
    private final DashboardFooter footer;
    private final Button detach = new Button();
    private final Runnable contentChanged;
    private final SolarCard solar;
    private final BatteryCard battery;
    private final OneOffAwayCard away;
    private final String appName;
    private List<DayModel> days = List.of();
    /** The warnings that providers refused their API key, above every day of the plan. */
    private List<String> keyRefused = List.of();
    private boolean showsKeyRefused = true;
    /** The away periods for specific days; null until a plan shows. */
    private OneOffAwayModel awayPeriods;
    /** The plan shown; measured for the tallest day when {@link #tallestHeight} needs it. */
    private DashboardModel shown;
    /** The tallest day at {@code measuredWidth}; stale after a new plan. */
    private double tallest;
    private double measuredWidth = -1;
    private boolean batteryEnters;
    /** Tells the clock once the away card accepts changes; null before. */
    private InstantSource awayClock;
    private Runnable setUp = () -> { };
    /** True once {@link #onSetUp(Runnable)} was called: only then does a card without a plan offer set-up. */
    private boolean canOpenSetUp;
    /** The warning that a change could not be stored, above the day; null when none shows. */
    private VBox unsaved;

    /**
     * @param contentChanged called when a new plan shows or a card changes its height, so the popup or window can fit
     *     it; not for another day, as the dashboard keeps one height
     * @param reducedMotion true while the system asks for reduced motion
     *     ({@code Platform.getPreferences().reducedMotionProperty()}); the charts then change without moving
     */
    DashboardView(Runnable detachAction, Runnable contentChanged, ObservableValue<Boolean> reducedMotion,
            String appName, Messages messages) {
        this.messages = messages;
        this.appName = appName;
        this.tabs = new DayTabs(this::showDay);
        this.footer = new DashboardFooter(messages);
        this.contentChanged = contentChanged;
        this.solar = new SolarCard(reducedMotion, messages);
        this.battery = new BatteryCard(reducedMotion, messages);
        this.away = new OneOffAwayCard(contentChanged, messages);
        var title = new Label(appName);
        title.getStyleClass().add("app-title");
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        detach.setGraphic(Glyphs.detach());
        detach.setTooltip(new Tooltip(messages.text(TextKey.DASHBOARD_DETACH)));
        detach.setAccessibleText(messages.text(TextKey.DASHBOARD_DETACH));
        detach.getStyleClass().addAll("flat", "detach");
        detach.setOnAction(_ -> detachAction.run());

        var header = new HBox(title, spacer, detach);
        header.getStyleClass().add("dashboard-header");
        // header, tabs and footer keep their height; only the day below the tabs gives way, by scrolling
        for (Region fixed : List.of(header, tabs, footer)) {
            fixed.setMinHeight(USE_PREF_SIZE);
        }
        VBox.setVgrow(body, Priority.ALWAYS);
        getChildren().setAll(header, tabs, body, footer);
        getStyleClass().add("dashboard");
    }

    /**
     * Shows a plan, keeping the selected day, or why there is none.
     *
     * @param model what to show; never null
     */
    void show(DashboardModel model) {
        shown = model;
        measuredWidth = -1;
        switch (model) {
            case DashboardModel.Plan plan -> {
                days = plan.days();
                keyRefused = plan.keyRefused();
                awayPeriods = plan.away();
                int before = selectedDay();
                double scrolled = body.getVvalue();
                var focused = getScene() == null ? null : getScene().getFocusOwner();
                tabs.show(days);
                showDay(tabs.getSelectionModel().getSelectedIndex());
                // the same day again, as after a refresh of the plan: where the owner was reading or typing stays
                if (selectedDay() == before) {
                    body.setVvalue(scrolled);
                    if (focused != null && focused.getScene() == getScene() && getScene().getFocusOwner() == null) {
                        focused.requestFocus();
                    }
                }
            }
            case DashboardModel.NoPlan noPlan -> {
                days = List.of();
                keyRefused = noPlan.keyRefused();
                tabs.show(days);
                body.show(page(new NoPlanCard(noPlan, canOpenSetUp, setUp, messages)));
            }
        }
        footer.show(model.footer());
        // after the footer, which is part of the height
        contentChanged.run();
    }

    /**
     * @return the selected day's index, from 0 for today; 0 while no plan shows
     */
    int selectedDay() {
        return Math.max(0, tabs.getSelectionModel().getSelectedIndex());
    }

    /**
     * @param index the day's index, from 0 for today; an index past the last day selects the last day and one below
     *     0 selects today, and without a plan nothing happens
     */
    void selectDay(int index) {
        if (!days.isEmpty()) {
            tabs.getSelectionModel().select(Math.clamp(index, 0, days.size() - 1));
        }
    }

    /**
     * Shows or hides the header's detach button, which only makes sense in the popup.
     *
     * @param detachable true in the popup, false in the window
     */
    void setDetachable(boolean detachable) {
        detach.setVisible(detachable);
        detach.setManaged(detachable);
    }

    /**
     * @param handler gets the level the owner saved, in percent from 0 to 100, on the JavaFX thread
     */
    void onBatteryEntered(IntConsumer handler) {
        batteryEnters = true;
        battery.onEntered(handler);
    }

    /**
     * Lets the owner add and remove away periods for specific days, on the away card below each day; without this
     * the card is not shown.
     *
     * @param added gets a period the owner entered, on the JavaFX thread
     * @param removed gets a period the owner removed, as the plan listed it, on the JavaFX thread
     * @param clock tells the time when the owner saves a period, which must not have ended by then
     */
    void onOneOffAwayChange(Consumer<OneOffAwayPeriod> added, Consumer<OneOffAwayPeriod> removed, InstantSource clock) {
        away.onChange(added, removed, clock);
        awayClock = clock;
        if (!days.isEmpty()) {
            showDay(selectedDay());
            contentChanged.run();
        }
    }

    /**
     * @param action called on the JavaFX thread
     */
    void onWeeklyAway(Runnable action) {
        footer.onWeeklyAway(action);
    }

    /**
     * @param action called on the JavaFX thread
     */
    void onSettings(Runnable action) {
        footer.onSettings(action);
    }

    /**
     * Lets the card shown without a plan offer a button that opens set-up when it asks for set-up; a card shown
     * already keeps its buttons until the next one.
     *
     * @param action opens set-up; called on the JavaFX thread
     */
    void onSetUp(Runnable action) {
        setUp = action;
        canOpenSetUp = true;
    }

    /**
     * Shows, between the tabs and the day, that a change could not be stored, in place of such a warning shown
     * already; it stays while other days and plans show, until the owner presses its Close.
     *
     * @param closed called on the JavaFX thread when the owner closed it
     */
    void showUnsaved(UnsavedChange change, Runnable closed) {
        getChildren().remove(unsaved);
        // the card has its own ground, so a wrapper gives it the day's side margins, in em as the day's are
        var shown = new VBox(new UnsavedChangeCard(change, messages, () -> {
            getChildren().remove(unsaved);
            unsaved = null;
            // the Close button that had the focus is gone: the focus goes to the day tabs
            tabs.requestFocus();
            contentChanged.run();
            closed.run();
        }));
        shown.getStyleClass().add("unsaved-change");
        shown.setMinHeight(USE_PREF_SIZE);
        unsaved = shown;
        getChildren().add(getChildren().indexOf(body), shown);
        contentChanged.run();
    }

    /**
     * Takes the footer's Away and Settings buttons away, for a dashboard that only shows, such as set-up's preview.
     */
    void hideFooterButtons() {
        footer.hideButtons();
    }

    /** Leaves the warnings about refused API keys out, as in set-up's preview, where they would point to Settings. */
    void hideKeyRefused() {
        showsKeyRefused = false;
    }

    /**
     * Above the day card come the warnings about refused API keys, if any. Below the day card comes the grid advice
     * the day carries. The charts follow, and the away periods last. Another day does not resize the popup or window:
     * see {@link #tallestHeight}.
     */
    private void showDay(int index) {
        if (days.isEmpty()) {
            body.show(null);
            contentChanged.run();
            return;
        }
        var day = days.get(Math.clamp(index, 0, days.size() - 1));
        var page = page(new DayCard(day));
        day.gridAdvice().ifPresent(grid -> page.getChildren().add(new GridAdviceCard(grid)));
        solar.show(day.curve());
        battery.show(day.battery());
        page.getChildren().addAll(solar, battery);
        if (away.acceptsChanges() && awayPeriods != null) {
            away.show(day, awayPeriods);
            page.getChildren().add(away);
        }
        body.show(page);
    }

    /**
     * The height the dashboard needs at a width for its tallest day, so that one height holds every day. The days
     * are measured on a copy of the dashboard in a scene of its own, once for each plan and width, so the shown day,
     * its scroll position and an open entry are not touched. Call while shown, as the styles are not resolved before.
     *
     * @param width the width the dashboard gets, in pixels
     * @return the height of the tallest day with the header, tabs and footer, and at least the height now needed
     */
    double tallestHeight(double width) {
        if (days.isEmpty() || getScene() == null) {
            return prefHeight(width);
        }
        if (measuredWidth != width) {
            tallest = measureDays(width);
            measuredWidth = width;
        }
        return Math.max(tallest, prefHeight(width));
    }

    private double measureDays(double width) {
        var copy = new DashboardView(() -> { }, () -> { }, new SimpleBooleanProperty(true), appName, messages);
        if (batteryEnters) {
            copy.onBatteryEntered(_ -> { });
        }
        if (awayClock != null) {
            copy.onOneOffAwayChange(_ -> { }, _ -> { }, awayClock);
        }
        copy.showsKeyRefused = showsKeyRefused;
        // the dashboard's surroundings give it its look, such as the popup's border
        var surround = new StackPane(copy);
        surround.getStyleClass().addAll(getParent().getStyleClass());
        var scene = new Scene(surround);
        scene.getStylesheets().setAll(getScene().getStylesheets());
        copy.show(shown);
        double most = 0;
        for (int day = 0; day < days.size(); day++) {
            copy.selectDay(day);
            surround.applyCss();
            most = Math.max(most, copy.prefHeight(width));
        }
        return most;
    }

    /**
     * Shows today with the entry of the battery level open and the focus in it; only today, as the level is today's.
     * Nothing opens while the dashboard cannot send the level anywhere, or shows no plan.
     */
    void enterBatteryLevel() {
        selectDay(0);
        battery.enterLevel();
    }

    /** The day's or the message's page: the warnings about refused API keys first, if any, then the card. */
    private VBox page(Region card) {
        var page = new VBox();
        if (showsKeyRefused && !keyRefused.isEmpty()) {
            page.getChildren().add(new KeyRefusedCard(keyRefused));
        }
        page.getChildren().add(card);
        page.getStyleClass().add("dashboard-content");
        return page;
    }
}
