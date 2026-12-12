package nl.enadeag.carchargeplanner.desktop.dashboard.day;

import nl.enadeag.carchargeplanner.desktop.dashboard.parts.ChipModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.solar.SolarChartMapper;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay;
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource;
import nl.enadeag.carchargeplanner.engine.dashboard.MainCharge;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** The days of one plan as the dashboard's tabs show them, in words, in the time zone of the owner's home. */
public final class DayMapper {

    private static final char NO_BREAK = '\u00A0';

    private final Messages messages;
    private final ZoneId zone;
    private final SolarChartMapper charts;

    /**
     * Makes the mapper for one plan's days.
     *
     * @param messages the texts, in the owner's language; never null
     * @param zone the home's time zone, in which the times are told; never null
     */
    public DayMapper(Messages messages, ZoneId zone) {
        this.messages = messages;
        this.zone = zone;
        this.charts = new SolarChartMapper(zone, messages);
    }

    /**
     * A day in words.
     *
     * @param day one of the engine's days of the plan; never null
     * @return the day model
     */
    public DayModel map(DashboardDay day) {
        return day.main().map(main -> withWindow(day, main)).orElseGet(() -> withoutWindow(day));
    }

    private DayModel withWindow(DashboardDay day, MainCharge main) {
        var window = main.window();
        var title = messages.title(day.name());
        var solarSharePct = messages.whole(window.solarSharePct().value());
        var facts = List.of(
                messages.text(TextKey.DAY_SET, window.amps(), messages.decimal(window.powerKw())),
                messages.text(TextKey.DAY_ENERGY, messages.decimal(window.energyKwh())));
        var chips = new ArrayList<ChipModel>();
        chips.add(new ChipModel(EnergySource.SOLAR, messages.text(TextKey.DAY_SOLAR_SHARE, solarSharePct)));
        main.gridKwh().ifPresent(kwh -> chips.add(new ChipModel(EnergySource.GRID,
                messages.text(TextKey.DAY_FROM_GRID, messages.decimal(kwh)))));
        return new DayModel(day.name().date(), messages.tab(day.name()), title, true,
                messages.text(TextKey.DAY_WINDOW), hero(window), facts, chips, laterWindows(day.later()),
                charts.map(day));
    }

    /** A day without a charge window has too little solar surplus while the car is home. */
    private DayModel withoutWindow(DashboardDay day) {
        return new DayModel(day.name().date(), messages.tab(day.name()), messages.title(day.name()), false,
                messages.text(TextKey.DAY_NONE), "", List.of(), List.of(), messages.text(TextKey.DAY_TOO_LITTLE_SOLAR),
                charts.map(day));
    }

    private String laterWindows(List<Window> later) {
        if (later.isEmpty()) {
            return "";
        }
        return messages.text(TextKey.DAY_LATER_WINDOWS, later.stream()
                .map(window -> messages.text(TextKey.DAY_LATER_WINDOW, span(window), window.amps()))
                .collect(Collectors.joining(", ")));
    }

    /** The span with each time kept whole, so a large hero too wide for the card wraps only between its times. */
    private String hero(Window window) {
        return whole(messages.time(window.start(), zone)) + " – " + whole(messages.time(window.end(), zone));
    }

    private static String whole(String time) {
        return time.replace(' ', NO_BREAK);
    }

    private String span(Window window) {
        return messages.span(window.start(), window.end(), zone);
    }
}
