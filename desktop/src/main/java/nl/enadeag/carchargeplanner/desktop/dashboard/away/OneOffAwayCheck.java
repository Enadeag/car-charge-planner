package nl.enadeag.carchargeplanner.desktop.dashboard.away;

import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayEntryRules;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Whether what the owner entered for an away period on one day can be saved, and as which period: the times must be
 * times, the optional distance must be a whole number the engine accepts, and the rest are the engine's
 * {@link OneOffAwayEntryRules}, each problem in the owner's words.
 */
final class OneOffAwayCheck {

    private final LocalDate day;
    private final ZoneId zone;
    private final InstantSource clock;
    private final Messages messages;

    /**
     * Makes the check for one day.
     *
     * @param day the day the car is away
     * @param zone the time zone of the owner's home, in which the times are read
     * @param clock tells the time at which a period must not have ended yet
     * @param messages reads the times, on either clock and with the language's own marker
     */
    OneOffAwayCheck(LocalDate day, ZoneId zone, InstantSource clock, Messages messages) {
        this.day = day;
        this.zone = zone;
        this.clock = clock;
        this.messages = messages;
    }

    /**
     * The whole day.
     *
     * @param distance the distance there and back in km as typed; empty or blank for none
     * @return the period of the day, or why the day has passed or the distance is refused
     */
    Checked wholeDay(String distance) {
        return of(OneOffAwayEntryRules.allDay(day, clock.instant(), zone), distance);
    }

    /**
     * Part of the day.
     *
     * @param start the start as typed, such as "9:00", "09:00" or "9:00 am"; spaces around it are ignored
     * @param end the end as typed, in the same way
     * @param distance the distance there and back in km as typed; empty or blank for none
     * @return the period from the start to the end, or why it cannot be saved
     */
    Checked partOfDay(String start, String end, String distance) {
        var from = messages.readTime(start);
        var to = messages.readTime(end);
        if (from.isEmpty() || to.isEmpty()) {
            return new Checked.Refused(TextKey.PROBLEM_NOT_A_TIME);
        }
        return of(OneOffAwayEntryRules.partOfDay(day, from.get(), to.get(), clock.instant(), zone), distance);
    }

    private static Checked of(OneOffAwayEntryRules.Checked checked, String distance) {
        return switch (checked) {
            case OneOffAwayEntryRules.Checked.Valid(var period) -> withDistance(period, distance);
            case OneOffAwayEntryRules.Checked.Refused(var problem) -> new Checked.Refused(switch (problem) {
                case END_NOT_AFTER_START -> TextKey.ONE_OFF_END_BEFORE_START;
                case PASSED -> TextKey.ONE_OFF_PASSED;
            });
        };
    }

    /** The period with the distance as typed, which may be empty for none; digits only, so a sign or separator is not. */
    private static Checked withDistance(OneOffAwayPeriod period, String typed) {
        var text = typed.strip();
        if (text.isEmpty()) {
            return new Checked.Valid(period);
        }
        if (!text.matches("[0-9]+")) {
            return new Checked.Refused(TextKey.ONE_OFF_DISTANCE_NOT_WHOLE);
        }
        // more digits than the longest distance has are far above it; this also keeps parseInt from overflowing
        int km = text.length() > 9 ? Integer.MAX_VALUE : Integer.parseInt(text);
        if (km == 0 || km > OneOffAwayPeriod.MAX_DISTANCE_KM) {
            return new Checked.Refused(TextKey.ONE_OFF_DISTANCE_OUT_OF_RANGE);
        }
        return new Checked.Valid(period.withDistance(km));
    }

    /** What the entry holds: a period that can be saved, or why it cannot. */
    sealed interface Checked {

        /**
         * A period that can be saved.
         *
         * @param period the period entered
         */
        record Valid(OneOffAwayPeriod period) implements Checked {
        }

        /**
         * Why the entered period cannot be saved.
         *
         * @param why the text of the problem
         */
        record Refused(TextKey why) implements Checked {
        }
    }
}
