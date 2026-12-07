package nl.enadeag.carchargeplanner.desktop.dashboard.day;

import nl.enadeag.carchargeplanner.desktop.dashboard.advice.GridAdviceModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.battery.BatteryModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.parts.ChipModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.solar.SolarChartModel;
import nl.enadeag.carchargeplanner.engine.dashboard.DayKind;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * One day of the plan, in words, with the advice its tab shows.
 *
 * @param date the day, in the owner's home
 * @param tab the day's short name: "Today", "Fri"
 * @param title the day's name: "Today", "Tomorrow" or the weekday
 * @param kind where the day's charge comes from
 * @param heading what the day holds: "Charge window", "No charge window", "Charging not needed", "Grid charge needed"
 * @param hero the charge window, such as "11:15 – 14:30"; empty when there is none
 * @param facts what to set and how much it brings: "Set 10 A (2.3 kW)", "about 7.9 kWh"; may be empty
 * @param chips the day's figures by source; may be empty
 * @param note a sentence about the day; may be empty
 * @param curve the day's expected solar power, baseload and charge windows, as the solar chart draws them
 * @param battery the day's battery levels, as the battery bar draws them
 * @param gridAdvice the grid advice the day's tab shows; empty on a day that shows none
 */
public record DayModel(
        LocalDate date,
        String tab,
        String title,
        DayKind kind,
        String heading,
        String hero,
        List<String> facts,
        List<ChipModel> chips,
        String note,
        SolarChartModel curve,
        BatteryModel battery,
        Optional<GridAdviceModel> gridAdvice) {

    /**
     * Keeps copies of the lists, so the day cannot change afterwards.
     */
    public DayModel {
        facts = List.copyOf(facts);
        chips = List.copyOf(chips);
    }

    /**
     * The same day with grid advice on its tab.
     *
     * @param advice the grid advice the day's tab shows; never null
     * @return a copy of the day that shows it, in place of any it showed
     */
    public DayModel withGridAdvice(GridAdviceModel advice) {
        return new DayModel(date, tab, title, kind, heading, hero, facts, chips, note, curve, battery,
                Optional.of(advice));
    }
}
