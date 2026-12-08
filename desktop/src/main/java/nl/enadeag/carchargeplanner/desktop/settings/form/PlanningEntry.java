package nl.enadeag.carchargeplanner.desktop.settings.form;

import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.config.ChargingHours;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting;
import java.time.Duration;
import java.util.function.Function;

/**
 * The planning preferences as their page shows them: the margin as a percentage, the shortest window in minutes, the
 * lead as one of its choices, the charging hours as typed.
 *
 * @param minimumPct the minimum charge level, in %
 * @param targetPct the target charge level, in %
 * @param marginPct the share of the forecast surplus to count on, in %
 * @param importToleranceKwh the grid energy a charge window may take, in kWh
 * @param minWindowMinutes the shortest charge window, in whole minutes
 * @param notifyLead how long before a charge window the owner is told, in whole minutes, 0 or more
 * @param chargingStart the start of the charging hours as typed, such as "07:00"
 * @param chargingEnd the end of the charging hours as typed, such as "22:00"
 */
public record PlanningEntry(double minimumPct, double targetPct, double marginPct, double importToleranceKwh,
        long minWindowMinutes, Duration notifyLead, String chargingStart, String chargingEnd) {

    /**
     * Checks the lead, which comes from a choice and so never has a problem to show.
     *
     * @throws IllegalArgumentException when {@code notifyLead} is negative or not whole minutes
     */
    public PlanningEntry {
        if (notifyLead.isNegative() || notifyLead.toSecondsPart() != 0 || notifyLead.toNanosPart() != 0) {
            throw new IllegalArgumentException("notifyLead must be whole minutes, 0 or more, not " + notifyLead);
        }
    }

    /** The preferences as entered, or what is wrong with them. */
    public sealed interface Checked {

        /**
         * The preferences' record accepted them.
         *
         * @param planning the preferences
         */
        record Accepted(PlanningPreferences planning) implements Checked {
        }

        /**
         * A time is not a time, or a record refused a value.
         *
         * @param setting the setting whose field shows the problem
         * @param problem what the field says, in the owner's language
         */
        record Refused(ConfigSetting setting, String problem) implements Checked {
        }
    }

    /**
     * What the page shows for the planning preferences.
     *
     * @param planning the preferences as the engine keeps them
     * @param messages the owner's language and the time locale's clock, which the charging hours are shown on
     * @return their values as the fields show them
     */
    public static PlanningEntry of(PlanningPreferences planning, Messages messages) {
        var hours = planning.chargingHours();
        return new PlanningEntry(planning.minimumPct().value(), planning.targetPct().value(), planning.margin() * 100,
                planning.importToleranceKwh(), planning.minWindow().toMinutes(), planning.notifyLead(),
                TimeText.write(hours.start(), messages), TimeText.write(hours.end(), messages));
    }

    /**
     * Has the preferences' records check the entry.
     *
     * @param messages the texts, in the owner's language
     * @param say what a field says about a value the records refuse, in the owner's language
     * @return the preferences, or the problem and the field that shows it
     */
    public Checked check(Messages messages, Function<InvalidSetting, String> say) {
        var start = TimeText.read(chargingStart, messages);
        var end = TimeText.read(chargingEnd, messages);
        if (start.isEmpty() || end.isEmpty()) {
            return new Checked.Refused(ConfigSetting.CHARGING_HOURS, messages.text(TextKey.PROBLEM_NOT_A_TIME));
        }
        try {
            return new Checked.Accepted(new PlanningPreferences(Percent.of(ConfigSetting.MINIMUM_CHARGE, minimumPct),
                    Percent.of(ConfigSetting.TARGET_CHARGE, targetPct), marginPct / 100, importToleranceKwh,
                    Duration.ofMinutes(minWindowMinutes), notifyLead, new ChargingHours(start.get(), end.get())));
        } catch (InvalidSetting e) {
            return new Checked.Refused(e.setting(), say.apply(e));
        }
    }
}
