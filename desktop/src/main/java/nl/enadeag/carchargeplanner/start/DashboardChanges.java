package nl.enadeag.carchargeplanner.start;

import nl.enadeag.carchargeplanner.desktop.app.Background;
import nl.enadeag.carchargeplanner.desktop.dashboard.UnsavedChange;
import nl.enadeag.carchargeplanner.desktop.dashboard.UnsavedChange.Kind;
import nl.enadeag.carchargeplanner.engine.Engine;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Consumer;

/**
 * The changes the owner makes on the dashboard, handed to the engine away from the JavaFX thread, one at a time and in
 * the order they were made. The desktop's planning, told through the engine's change listener, plans again after
 * each, and the dashboard shows that plan; a change that could not be saved is logged and reported, and the next plan
 * shows the stored data as it was.
 */
final class DashboardChanges {

    @FunctionalInterface
    private interface Change {
        void save() throws IOException;
    }

    private final Engine engine;
    private final Background saving;
    private final Consumer<UnsavedChange> unsaved;

    /**
     * @param unsaved gets each change that could not be saved, on the JavaFX thread
     */
    DashboardChanges(Engine engine, Background saving, Consumer<UnsavedChange> unsaved) {
        this.engine = engine;
        this.saving = saving;
        this.unsaved = unsaved;
    }

    void setBatteryLevel(Percent level) {
        save("the battery level", Kind.BATTERY_LEVEL, () -> engine.setBatteryLevel(level));
    }

    void addAwayPeriod(OneOffAwayPeriod period) {
        save("the away period", Kind.AWAY_PERIOD, () -> engine.addAwayPeriod(period));
    }

    /**
     * Forgets an away period the owner removed.
     *
     * @param period the period as the dashboard showed it
     */
    void removeAwayPeriod(OneOffAwayPeriod period) {
        save("the removal of the away period", Kind.AWAY_PERIOD_REMOVAL, () -> engine.removeAwayPeriod(period));
    }

    void addTrip(Trip trip) {
        save("the trip", Kind.TRIP, () -> engine.addTrip(trip));
    }

    /** The trip is as the dashboard showed it, changed is as the owner changed it. */
    void changeTrip(Trip trip, Trip changed) {
        save("the change to the trip", Kind.TRIP, () -> engine.changeTrip(trip, changed));
    }

    /**
     * Forgets a trip the owner removed.
     *
     * @param trip the trip as the dashboard showed it
     */
    void removeTrip(Trip trip) {
        save("the removal of the trip", Kind.TRIP_REMOVAL, () -> engine.removeTrip(trip));
    }

    private void save(String what, Kind kind, Change change) {
        saving.run("saving " + what, () -> {
            try {
                change.save();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return null;
        }, done -> { }, failed -> unsaved.accept(new UnsavedChange(kind, failed)));
    }
}
