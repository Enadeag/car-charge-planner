package nl.enadeag.carchargeplanner.desktop.dashboard.battery;

import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels;
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay;
import nl.enadeag.carchargeplanner.engine.dashboard.DayName;

/**
 * The days of a plan as the battery bar draws them, in words: the levels, with the minimum and the target.
 */
public final class BatteryMapper {

    private final Messages messages;

    /**
     * Makes the mapper.
     *
     * @param messages the texts and numbers, in the owner's language
     */
    public BatteryMapper(Messages messages) {
        this.messages = messages;
    }

    /**
     * A day's battery: its level at the start and after charging, with the minimum and target.
     *
     * @param day one of the dashboard's days, with its name and battery levels
     * @param levels the plan's minimum and target charge levels
     * @return the bar's data; only today's level can be entered
     */
    public BatteryModel map(DashboardDay day, ChargeLevels levels) {
        var battery = day.battery();
        double level = battery.startPct().value();
        double after = battery.afterPct().value();
        double minimum = levels.minimumPct().value();
        double target = levels.targetPct().value();
        return new BatteryModel(level, after, minimum, target,
                messages.text(TextKey.BATTERY_LEVELS, pct(level), pct(after)),
                messages.text(TextKey.BATTERY_MINIMUM, pct(minimum)), messages.text(TextKey.BATTERY_TARGET, pct(target)),
                battery.departurePct().map(departure -> messages.text(TextKey.BATTERY_DEPARTURE, pct(departure.value())))
                        .orElse(""),
                day.name() instanceof DayName.Today);
    }

    private String pct(double value) {
        return messages.whole(value);
    }
}
