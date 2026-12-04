package nl.enadeag.carchargeplanner.desktop.dashboard;

import nl.enadeag.carchargeplanner.desktop.app.Units;
import nl.enadeag.carchargeplanner.desktop.dashboard.outlook.DashboardModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.outlook.OutlookMapper;
import nl.enadeag.carchargeplanner.desktop.system.AppIcon;
import nl.enadeag.carchargeplanner.desktop.system.NotificationTarget;
import nl.enadeag.carchargeplanner.desktop.system.TaskbarHiding;
import nl.enadeag.carchargeplanner.desktop.text.LanguageChoice;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.theme.WindowTheme;
import nl.enadeag.carchargeplanner.engine.Outlook;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.forecast.ProviderInfo;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.InstantSource;
import java.util.List;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Point2D;

/**
 * The one screen that shows the plan: a popup beside the tray icon, or a window. Both show the same
 * {@link DashboardView}; it moves to the window when the popup is detached.
 *
 * <p>When the owner chooses another language, the dashboard is made again in it and shows the same outlook, on the
 * same day, in the popup or window that shows it now.
 *
 * <p>Make it on the JavaFX thread; its public methods may be called from any thread.
 */
public final class Dashboard {

    private final String appName;
    private final ObservableValue<Boolean> reducedMotion;
    private final ObservableValue<Units> units;
    private final InstantSource clock;
    private final DashboardPopup popup;
    private final DashboardWindow window;
    private final DashboardActions actions;
    private final List<ProviderInfo> providers;
    // the fields below belong to the JavaFX thread
    private Messages messages;
    private DashboardView view;
    /** The latest outlook; null until the engine gives one. */
    private Outlook outlook;
    private List<OneOffAwayPeriod> awayPeriods = List.of();
    private List<Trip> trips = List.of();
    /** The change that could not be stored, shown until the owner closes it; null when none shows. */
    private UnsavedChange unsaved;

    /**
     * Makes the dashboard, hidden, showing that the forecast is being fetched until
     * {@link #show(Outlook, List, List)} is called.
     *
     * @param icon the app icon, for the window's title bar and the taskbar
     * @param appName the app's name, for the header and the window's title bar; the same in every language
     * @param theme light or dark and the text size for the popup and the window, followed while the app runs; never
     *     null
     * @param reducedMotion true while the system asks for reduced motion
     *     ({@code Platform.getPreferences().reducedMotionProperty()}); the charts then change without moving; never
     *     null
     * @param units the units distances are shown and typed in, followed while the app runs; never null
     * @param clock tells when the popup closed, so the click on the tray icon that closed it does not open it again,
     *     and when the owner saves an away period or a trip, which must not have ended by then
     * @param taskbarHiding how this system keeps the popup out of its taskbar
     * @param language the language the texts are in, followed while the app runs; never null
     * @param providers the known forecast providers, which name a provider that refused its API key;
     *     never null
     * @param actions what the dashboard's controls do; never null
     */
    public Dashboard(AppIcon icon, String appName, WindowTheme theme,
            ObservableValue<Boolean> reducedMotion, ObservableValue<Units> units, InstantSource clock,
            TaskbarHiding taskbarHiding,
            LanguageChoice language, List<ProviderInfo> providers, DashboardActions actions) {
        if (actions == null) {
            throw new IllegalArgumentException("the dashboard's actions must not be null");
        }
        this.reducedMotion = reducedMotion;
        this.units = units;
        this.clock = clock;
        this.actions = actions;
        this.providers = List.copyOf(providers);
        this.appName = appName;
        this.popup = new DashboardPopup(theme, icon, appName, clock, taskbarHiding);
        this.window = new DashboardWindow(theme, icon, appName);
        this.messages = language.messages();
        this.view = newView();
        language.onChange(chosen -> Platform.runLater(() -> switchLanguage(chosen)));
        units.subscribe((_, _) -> Platform.runLater(this::showAgain));
    }

    /**
     * A click on the tray icon: opens the popup beside it, or closes it when it is open. While the dashboard is shown
     * as a window, brings the window to the front instead.
     *
     * @param icon where the tray says its icon is, in JavaFX's screen coordinates; reported by another process, so
     *     a position off every screen is replaced by the primary screen's bottom right
     */
    public void trayIconClicked(Point2D icon) {
        Platform.runLater(() -> {
            if (window.isShowing()) {
                window.show(view);
            } else {
                popup.toggle(view, icon);
            }
        });
    }

    /** Shows the dashboard as a window, taking it out of the popup if it is open there. */
    public void openWindow() {
        Platform.runLater(this::detach);
    }

    /**
     * A click on one of the app's notifications: shows the dashboard as a window, as {@link #openWindow()} does, and
     * for the battery check opens the entry of today's battery level with the focus in it.
     *
     * @param target what the clicked notification opens
     */
    public void notificationClicked(NotificationTarget target) {
        Platform.runLater(() -> {
            detach();
            if (target == NotificationTarget.BATTERY_LEVEL) {
                view.enterBatteryLevel();
            }
        });
    }

    /**
     * Shows a new outlook from the engine, keeping the selected day.
     *
     * @param outlook the engine's latest plan, or why there is none; never null
     * @param awayPeriods the away periods the owner entered for specific days, as the engine stores them, in order of
     *     their start; may be empty, and those that ended before the plan was made are not listed
     * @param trips the trips the owner entered, as the engine stores them, in order of their departure; may be empty
     */
    public void show(Outlook outlook, List<OneOffAwayPeriod> awayPeriods, List<Trip> trips) {
        var periods = List.copyOf(awayPeriods);
        var entered = List.copyOf(trips);
        Platform.runLater(() -> {
            this.outlook = outlook;
            this.awayPeriods = periods;
            this.trips = entered;
            showAgain();
        });
    }

    /**
     * Shows at the top of the dashboard that a change the owner made could not be stored, and why, until the owner
     * closes it or the next such change replaces it. A change that is stored later does not take it away.
     *
     * @param change the change and what storing it threw; never null
     */
    public void changeNotSaved(UnsavedChange change) {
        Platform.runLater(() -> {
            unsaved = change;
            view.showUnsaved(change, this::unsavedClosed);
        });
    }

    /**
     * Makes closing the window quit the app, with {@link DashboardActions#quit()}, instead of hiding it: without a
     * tray it is the only way to quit.
     */
    public void quitWhenClosed() {
        Platform.runLater(() -> window.onClose(actions.quit()));
    }

    private void switchLanguage(Messages chosen) {
        messages = chosen;
        var before = view;
        view = newView();
        view.selectDay(before.selectedDay());
        popup.replace(before, view);
        window.replace(before, view);
    }

    private void showAgain() {
        view.show(model(new OutlookMapper(messages, providers)));
    }

    private DashboardModel model(OutlookMapper mapper) {
        return outlook == null ? mapper.loading() : mapper.map(outlook, awayPeriods, trips, units.getValue());
    }

    private DashboardView newView() {
        var made = new DashboardView(this::detach, this::fitToContent, reducedMotion, appName, messages);
        made.onBatteryEntered(pct -> actions.batteryEntered().accept(new Percent(pct)));
        made.onOneOffAwayChange(actions.oneOffAdded(), actions.oneOffRemoved(), clock);
        made.onTripChange(actions.tripAdded(), actions.tripChanged(), actions.tripRemoved(), clock);
        made.onWeeklyAway(actions.openWeeklyAway());
        made.onSettings(actions.settings());
        made.onSetUp(actions.setUp());
        made.show(model(new OutlookMapper(messages, providers)));
        if (unsaved != null) {
            made.showUnsaved(unsaved, this::unsavedClosed);
        }
        return made;
    }

    private void unsavedClosed() {
        unsaved = null;
    }

    /** Another day or a new plan: the popup or window takes the height it needs. */
    private void fitToContent() {
        popup.fit();
        window.fit();
    }

    private void detach() {
        popup.close();
        window.show(view);
    }
}
