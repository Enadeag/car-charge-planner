package nl.enadeag.carchargeplanner.engine.notify;

import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.ZoneId;

/**
 * A charge window the owner is told about shortly before it starts.
 *
 * @param window the window, with the current to set and the energy it brings
 * @param zone the time zone of the owner's home, in which the window's times are meant
 * @param phases the phases the charger charges on
 */
public record Announcement(Window window, ZoneId zone, Phases phases) implements Notice {
}
