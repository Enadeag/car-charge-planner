package nl.enadeag.carchargeplanner.desktop.dashboard.day;

import nl.enadeag.carchargeplanner.desktop.dashboard.parts.ChipModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.solar.SolarChartModel;
import java.time.LocalDate;
import java.util.List;

/**
 * One day of the plan, in words.
 *
 * @param date the day, in the owner's home
 * @param tab the day's short name: "Today", "Fri"
 * @param title the day's name: "Today", "Tomorrow" or the weekday
 * @param hasWindow true when the day has a charge window
 * @param heading what the day holds: "Charge window", "No charge window"
 * @param hero the charge window, such as "11:15 – 14:30"; empty when there is none
 * @param facts what to set and how much it brings: "Set 10 A (2.3 kW)", "about 7.9 kWh"; may be empty
 * @param chips the day's figures by source; may be empty
 * @param note a sentence about the day; may be empty
 * @param curve the day's expected solar power, baseload and charge windows, as the solar chart draws them
 */
public record DayModel(
        LocalDate date,
        String tab,
        String title,
        boolean hasWindow,
        String heading,
        String hero,
        List<String> facts,
        List<ChipModel> chips,
        String note,
        SolarChartModel curve) {

    /**
     * Keeps copies of the lists, so the day cannot change afterwards.
     */
    public DayModel {
        facts = List.copyOf(facts);
        chips = List.copyOf(chips);
    }
}
