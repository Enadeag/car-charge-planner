package nl.enadeag.carchargeplanner.desktop.dashboard;

import nl.enadeag.carchargeplanner.desktop.app.Background;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import java.io.UncheckedIOException;

/**
 * A change the owner made on the dashboard that could not be stored, and what storing it threw.
 *
 * @param kind what the owner changed
 * @param failure what storing it threw; an {@link UncheckedIOException} for a file that could not be written
 */
public record UnsavedChange(Kind kind, RuntimeException failure) {

    /** What the owner changed. */
    public enum Kind {
        /** The battery level. */
        BATTERY_LEVEL,
        /** A one-off away period, added. */
        AWAY_PERIOD,
        /** A one-off away period, removed. */
        AWAY_PERIOD_REMOVAL,
        /** A trip, added or changed. */
        TRIP,
        /** A trip, removed. */
        TRIP_REMOVAL
    }

    /**
     * Makes the record.
     *
     * @param kind what the owner changed; never null
     * @param failure what storing it threw; never null
     * @throws IllegalArgumentException when either is null
     */
    public UnsavedChange {
        if (kind == null || failure == null) {
            throw new IllegalArgumentException("an unsaved change needs its kind and its failure");
        }
    }

    /**
     * Why the change was not stored, as the owner is shown it: the system's own message, in English, for a file that
     * could not be written, and otherwise the failure's kind, never its message.
     *
     * @param messages the texts, for a failure that is not about a file
     * @return such as "/home/owner/.local/share/car-charge-planner/battery.json: Permission denied"
     */
    public String reason(Messages messages) {
        if (failure instanceof UncheckedIOException io) {
            return String.valueOf(io.getCause().getMessage());
        }
        return Background.describe(failure, messages);
    }
}
