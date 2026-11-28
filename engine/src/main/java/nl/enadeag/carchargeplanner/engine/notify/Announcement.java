package nl.enadeag.carchargeplanner.engine.notify;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.ZoneId;
import java.util.Optional;

/**
 * A charge window the owner is told about shortly before it starts.
 *
 * @param kind whether it is a solar window or the grid charge of the grid advice
 * @param window the window, with the current to set and the energy it brings
 * @param zone the time zone of the owner's home, in which the window's times are meant
 * @param phases the phases the charger charges on
 * @param minimumPct the minimum charge level of the battery
 * @param chargeLimitPct the charge limit to set in the car or the charger, present exactly for a grid charge
 * @param fillsBattery whether the grid charge is as much as can be charged for the day it is for, by the room up to a
 *     full battery or by the free time, and still leaves that day more than 1 percentage point below the minimum;
 *     false for a solar window
 */
public record Announcement(AnnouncementKind kind, Window window, ZoneId zone, Phases phases, Percent minimumPct,
        Optional<Percent> chargeLimitPct, boolean fillsBattery) implements Notice {

    /**
     * Checks that a grid charge, and only a grid charge, has a charge limit, and that only a grid charge fills the
     * battery.
     *
     * @throws IllegalArgumentException when a grid charge has no charge limit, or a solar window has one or fills the
     *     battery
     */
    public Announcement {
        if (chargeLimitPct.isPresent() != (kind == AnnouncementKind.GRID_CHARGE)) {
            throw new IllegalArgumentException("an announcement has a charge limit exactly when it is a grid charge");
        }
        if (fillsBattery && kind != AnnouncementKind.GRID_CHARGE) {
            throw new IllegalArgumentException("only a grid charge fills the battery");
        }
    }
}
