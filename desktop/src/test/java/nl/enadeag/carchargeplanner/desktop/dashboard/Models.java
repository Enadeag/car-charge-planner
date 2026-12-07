package nl.enadeag.carchargeplanner.desktop.dashboard;

import nl.enadeag.carchargeplanner.desktop.dashboard.advice.GridAdviceModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.away.OneOffAwayModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.battery.BatteryModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.outlook.DashboardModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.parts.ChipModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.solar.SolarChartModel;
import nl.enadeag.carchargeplanner.desktop.dashboard.solar.SolarChartModel.TickLabel;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import nl.enadeag.carchargeplanner.engine.dashboard.DayChart;
import nl.enadeag.carchargeplanner.engine.dashboard.DayKind;
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource;
import nl.enadeag.carchargeplanner.engine.forecast.ProviderInfo;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/** Dashboard models as the mapper makes them, for the tests of the screens. */
public final class Models {

    public static final ZoneId BRUSSELS = ZoneId.of("Europe/Brussels");
    /** A Friday. */
    public static final LocalDate TODAY = LocalDate.of(2026, 7, 3);

    public static final DayModel SUNNY_TODAY = new DayModel(TODAY, "Today", "Today", DayKind.SOLAR, "Charge window", "11:15 – 14:30",
            List.of("Set 10 A (2.3 kW)", "about 7.9 kWh"),
            List.of(new ChipModel(EnergySource.SOLAR, "92 % sun"), new ChipModel(EnergySource.CAR, "Battery 50 → 74 %"),
                    new ChipModel(EnergySource.GRID, "0.6 kWh from the grid")),
            "The plan assumes the battery is at 50 %.",
            curve(3.6, List.of(window(11.25, 14.5)), OptionalDouble.of(8.2)),
            new BatteryModel(50, 74, 30, 80, "50 → 74 %", "min 30", "target 80", "", true),
            Optional.empty());

    public static final DayModel CLOUDY_TOMORROW = new DayModel(TODAY.plusDays(1), "Sat", "Tomorrow", DayKind.NONE, "No charge window", "",
            List.of(), List.of(),
            "There is too little solar power while the car is home.",
            curve(0.9, List.of(), OptionalDouble.empty()),
            new BatteryModel(62, 62, 30, 80, "62 → 62 %", "min 30", "target 80", "", false),
            Optional.empty());

    public static final DayModel GRID_SUNDAY = new DayModel(TODAY.plusDays(2), "Sun", "Sunday", DayKind.GRID, "No good window", "01:00 – 04:00",
            List.of("Set 16 A (3.7 kW)"), List.of(new ChipModel(EnergySource.GRID, "11.0 kWh from the grid")),
            "Charge from the grid to stay above the minimum.",
            curve(2.0, List.of(), OptionalDouble.empty()),
            new BatteryModel(20, 20, 30, 80, "20 → 20 %", "min 30", "target 80", "", false),
            Optional.empty());

    public static final GridAdviceModel ADVICE = new GridAdviceModel("Grid advice", "Charge from the grid on Saturday night.",
            "Sunday is cloudy: charge 01:00 – 04:00 at 16 A to stay above 30 %.");

    public static final String FOOTER = "Forecast: Open-Meteo · 08:12";

    public static final OneOffAwayPeriod AWAY_TOMORROW = OneOffAwayPeriod.allDay(TODAY.plusDays(1), BRUSSELS);
    public static final OneOffAwayPeriod AWAY_SUNDAY = OneOffAwayPeriod.on(TODAY.plusDays(2), LocalTime.of(10, 0), LocalTime.of(16, 30),
            BRUSSELS);

    /** An away period tomorrow and one on Sunday. */
    public static final OneOffAwayModel AWAY = new OneOffAwayModel(BRUSSELS, List.of(
            new OneOffAwayModel.Listed(AWAY_TOMORROW, "Tomorrow, all day"),
            new OneOffAwayModel.Listed(AWAY_SUNDAY, "Sun 5 Jul, 10:00 – 16:30")));

    /** A clock that stays at 08:12 today, when the plan of these models was made. */
    public static final InstantSource CLOCK = InstantSource.fixed(TODAY.atTime(8, 12).atZone(BRUSSELS).toInstant());

    private Models() {
    }

    /**
     * A bell of sun from 07:00 to 19:00 in hourly steps, peaking at 13:00, with a baseload of 0.4 kW, shown from 06:00
     * to 20:00 up to 4 kW, with every third clock hour on the time axis.
     */
    public static SolarChartModel curve(double peakKw, List<DayChart.WindowBand> windows, OptionalDouble now) {
        var steps = new ArrayList<DayChart.Step>();
        var readouts = new ArrayList<String>();
        for (int hour = 7; hour < 19; hour++) {
            double kw = peakKw * Math.max(0, Math.sin(Math.PI * (hour + 0.5 - 7) / 12));
            steps.add(new DayChart.Step(hour, hour + 1, kw, at(hour)));
            readouts.add("%02d:00 – %.1f kW sun · 0.4 kW house".formatted(hour, kw));
        }
        var ticks = new ArrayList<DayChart.Tick>();
        var labels = new ArrayList<TickLabel>();
        for (int hour = 6; hour <= 20; hour++) {
            var tick = new DayChart.Tick(hour, hour, at(hour));
            ticks.add(tick);
            if (hour % 3 == 0) {
                labels.add(new TickLabel(tick, "%02d".formatted(hour)));
            }
        }
        var moment = now.isPresent()
                ? Optional.of(new DayChart.Moment(now.getAsDouble(), at(now.getAsDouble())))
                : Optional.<DayChart.Moment>empty();
        var peak = steps.stream().filter(step -> step.kw() > 0).max(Comparator.comparingDouble(DayChart.Step::kw))
                .map(step -> new DayChart.Peak(step.kw(), step.start()));
        var chart = new DayChart(6, 20, 4, steps, 0.4, windows, moment, ticks, peak);
        return new SolarChartModel(chart, "4 kW", readouts, labels);
    }

    /** A charge window today, from and to an hour from the start of the day. */
    public static DayChart.WindowBand window(double startHour, double endHour) {
        return new DayChart.WindowBand(startHour, endHour, at(startHour), at(endHour));
    }

    /** The moment an hour after the start of today in Brussels. */
    private static Instant at(double hour) {
        return TODAY.atStartOfDay(BRUSSELS).toInstant().plus(Duration.ofSeconds(Math.round(hour * 3600)));
    }

    /** The day with this advice on its tab instead of its own. */
    public static DayModel with(DayModel day, Optional<GridAdviceModel> gridAdvice) {
        var without = new DayModel(day.date(), day.tab(), day.title(), day.kind(), day.heading(), day.hero(),
                day.facts(), day.chips(), day.note(), day.curve(), day.battery(), Optional.empty());
        return gridAdvice.map(without::withGridAdvice).orElse(without);
    }

    /** The warning that Open-Meteo refused its API key, as the mapper words it in English. */
    public static final String OPEN_METEO_REFUSED =
            "Open-Meteo refused the API key. Check it under Forecast in Settings.";

    /** The two providers the app knows, whose ids are not their names. */
    public static final List<ProviderInfo> PROVIDERS = List.of(provider("open-meteo", "Open-Meteo"),
            provider("forecast-solar", "Forecast.Solar"));

    private static ProviderInfo provider(String id, String name) {
        return new ProviderInfo(new ProviderId(id), name, "", "https://example.org", "", "", Duration.ofMinutes(15),
                Duration.ofDays(2), Duration.ofHours(6), List.of());
    }

    /** The plan of these days, with the away periods. */
    public static DashboardModel.Plan plan(DayModel... days) {
        return new DashboardModel.Plan(List.of(days), AWAY, FOOTER, List.of());
    }

    /** The same plan, with these warnings that providers refused their API key. */
    public static DashboardModel.Plan withKeyRefused(DashboardModel.Plan plan, String... lines) {
        return new DashboardModel.Plan(plan.days(), plan.away(), plan.footer(), List.of(lines));
    }

    /** The plan of today, tomorrow and Sunday, with this grid advice on today's tab. */
    public static DashboardModel.Plan plan(Optional<GridAdviceModel> advice) {
        return plan(with(SUNNY_TODAY, advice), CLOUDY_TOMORROW, GRID_SUNDAY);
    }
}
