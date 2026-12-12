package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import nl.enadeag.carchargeplanner.engine.store.Moments;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Plans the solar charge windows for each day of the forecast, outside the times the car is away: a window covers the
 * surplus while the car is home, however full the car is (ADR 0013).
 */
public final class Planner {

    /**
     * The most days a plan holds, today included. A forecast spans no more
     * ({@link nl.enadeag.carchargeplanner.engine.forecast.StepRules#MAX_SPAN}), so with a right clock this holds back
     * only the last hours of a forecast that reaches beyond the horizon, which no provider gives. A clock that was put
     * back would otherwise have every day planned from its date to the forecast's.
     */
    public static final int MAX_DAYS = 16;

    private final AwayTimes away;
    private final ZoneId zone;
    private final WindowFinder finder;

    /**
     * Makes a planner for one home, one set of preferences and the times the car is away.
     *
     * @param system the home and equipment
     * @param preferences the owner's choices the plan follows: the margin on the surplus, the shortest window and the
     *     grid energy a window may take
     * @param away when the car is not at home; no window is planned in that time, {@link AwayTimes#NONE} for none
     */
    public Planner(HomeSystem system, PlanningPreferences preferences, AwayTimes away) {
        this.away = away;
        this.zone = system.timezone();
        this.finder = new WindowFinder(system, preferences);
    }

    /**
     * Day by day from today: on each day, a window in each run of surplus that reaches the charger's lowest current
     * while the car is home.
     *
     * <p>An announced window that is running now is kept as it was announced, with only the energy still to come, so
     * the advice does not change while the owner charges; the surplus just before or after it belongs to it, not to a
     * second window. One that started before today is in no day.
     *
     * @param forecast the forecast to plan on, in any order; empty gives an empty plan
     * @param now the current moment; nothing is planned before it; a moment outside the engine's
     *     {@linkplain Moments range of moments} gives an empty plan, as a date cannot always be made from it
     * @param announced the windows the owner has been told about, possibly none
     * @return one plan for each day from today to the last day of the forecast, at most {@link #MAX_DAYS}, in date
     *     order
     */
    public List<DayPlan> plan(List<ForecastStep> forecast, Instant now, List<Window> announced) {
        if (forecast.isEmpty() || !Moments.within(now)) {
            return List.of();
        }
        var end = planEnd(forecast, now);
        var steps = forecast.stream().filter(step -> step.start().isBefore(end)).toList();
        if (steps.isEmpty()) {
            return List.of();
        }
        var running = announced.stream()
                .filter(window -> window.isRunningAt(now))
                .map(window -> window.remainingAfter(now))
                .toList();
        var runsByDay = WindowFinder.byDay(runsBeside(steps, now, running), zone);
        var stepsByDay = stepsByDay(steps);
        var lastDay = end.minusNanos(1).atZone(zone).toLocalDate();
        var days = new ArrayList<DayPlan>();
        for (var date = today(now); !date.isAfter(lastDay); date = date.plusDays(1)) {
            var day = date;
            var windows = new ArrayList<>(running.stream().filter(window -> dateOf(window.start()).equals(day))
                    .toList());
            windows.addAll(finder.windows(runsByDay.getOrDefault(date, List.of())));
            windows.sort(Comparator.comparing(Window::start));
            days.add(new DayPlan(date, windows, stepsByDay.getOrDefault(date, List.of())));
        }
        return days;
    }

    /**
     * The runs outside the away time and the running windows; the surplus just before or after a running window belongs
     * to it, not to a second window.
     */
    private List<SurplusRun> runsBeside(List<ForecastStep> forecast, Instant now, List<Window> running) {
        var unavailable = new ArrayList<>(away.during(forecast, zone));
        running.forEach(window -> unavailable.add(new BlockedTime(window.start(), window.end())));
        return finder.runs(forecast, now, unavailable).stream()
                .filter(run -> running.stream().noneMatch(window -> touches(run, window)))
                .toList();
    }

    private static boolean touches(SurplusRun run, Window window) {
        return run.start().equals(window.end()) || run.end().equals(window.start());
    }

    private Map<LocalDate, List<ForecastStep>> stepsByDay(List<ForecastStep> forecast) {
        return forecast.stream()
                .sorted(Comparator.comparing(ForecastStep::start))
                .collect(Collectors.groupingBy(step -> dateOf(step.start()), Collectors.toList()));
    }

    private LocalDate dateOf(Instant moment) {
        return moment.atZone(zone).toLocalDate();
    }

    private LocalDate today(Instant now) {
        return dateOf(now);
    }

    /**
     * The end of the forecast, or the start of the day {@link #MAX_DAYS} after today when that comes first. A step that
     * ends exactly at midnight belongs to the day before.
     */
    private Instant planEnd(List<ForecastStep> forecast, Instant now) {
        var end = forecast.stream().map(ForecastStep::end).max(Comparator.naturalOrder()).orElseThrow();
        return Hours.earliest(end, today(now).plusDays(MAX_DAYS).atStartOfDay(zone).toInstant());
    }
}
