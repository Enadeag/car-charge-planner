package nl.enadeag.carchargeplanner.engine.notify;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import java.time.ZoneId;

/**
 * The evening before a departure with a distance, the plan starts from a battery level the owner did not enter that
 * day: is it right?
 *
 * @param departure the away period with a distance that leaves the next day
 * @param levelPct the battery level the plan starts from
 * @param zone the time zone of the owner's home, in which the times are meant
 */
public record BatteryCheck(OneOffAwayPeriod departure, Percent levelPct, ZoneId zone) implements Notice {
}
