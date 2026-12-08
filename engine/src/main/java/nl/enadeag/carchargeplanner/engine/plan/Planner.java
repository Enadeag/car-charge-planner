package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.Percent;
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
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Plans the solar charge windows for each day of the forecast, outside the times the car is away, and the level at
 * each departure with a distance; the {@link GridAdvisor} advises the grid for what that leaves short.
 */
public final class Planner {

    /**
     * The most days a plan holds, today included. A forecast spans no more
     * ({@link nl.enadeag.carchargeplanner.engine.forecast.StepRules#MAX_SPAN}), so with a right clock this holds back
     * only the last hours of a forecast that reaches beyond the horizon, which no provider gives. A clock that was put
     * back would otherwise have every day planned from its date to the forecast's.
     */
    public static final int MAX_DAYS = 16;

    /**
     * What a drive with a distance uses above the car's consumption, in percent: long drives on motorways and in
     * winter use more (ADR 0012).
     */
    public static final double DRIVE_SURCHARGE_PCT = 15;

    private final HomeSystem system;
    private final PlanningPreferences preferences;
    private final AwayTimes away;
    private final ZoneId zone;
    private final WindowFinder finder;

    /**
     * Makes a planner for one home, one set of preferences and the times the car is away.
     *
     * @param system the home and equipment
     * @param preferences the owner's choices the plan follows: the minimum and target level, the margin on the surplus,
     *     the shortest window and the grid energy a window may take
     * @param away when the car is not at home, with the departures with a distance it plans for; no window is planned
     *     in that time, {@link AwayTimes#NONE} for none
     */
    public Planner(HomeSystem system, PlanningPreferences preferences, AwayTimes away) {
        this.system = system;
        this.preferences = preferences;
        this.away = away;
        this.zone = system.timezone();
        this.finder = new WindowFinder(system, preferences);
    }

    /**
     * Day by day from today, assuming the owner follows the plan.
     *
     * @param forecast the forecast to plan on, in any order; empty gives an empty plan
     * @param levelPct the battery level now
     * @param now the current moment; nothing is planned before it
     * @param announced the windows the owner has been told about, possibly none
     * @return one plan for each day from today to the last day of the forecast, at most {@link #MAX_DAYS}, in date
     *     order
     * @see #planWithDepartures(List, Percent, Instant, List)
     */
    public List<DayPlan> plan(List<ForecastStep> forecast, Percent levelPct, Instant now, List<Window> announced) {
        return planWithDepartures(forecast, levelPct, now, announced).days();
    }

    /**
     * Day by day from today, assuming the owner follows the plan, and the level at each departure with a distance.
     *
     * <p>Driving is taken off at the end of each day, so a day's charging starts from the level the day before left.
     * Today only loses the part of a day's driving that is still ahead. The daily distance counts on every day, away or
     * not; a drive with a distance is taken off at its departure, on top of it, with the {@link #DRIVE_SURCHARGE_PCT}.
     *
     * <p>Solar power charges up to the target charge level; on a departure's day and the day before, up to what the
     * departure needs when that is more, at most 100%. Grid charging is the {@link GridAdvisor}'s, which takes the
     * departure as a deadline.
     *
     * <p>An announced window that is running now is kept as it was announced, so the advice does not change while the
     * owner charges. Its remaining grid charge counts in full, so the same dip is not advised again; its sun only up
     * to the target or a higher level, as the target is the car's limit for a solar window. One that started before
     * today counts in today's start level and is carried, so the grid advice stays clear of it.
     *
     * @param forecast the forecast to plan on, in any order; empty gives an empty plan
     * @param levelPct the battery level now
     * @param now the current moment; nothing is planned before it; a moment outside the engine's
     *     {@linkplain Moments range of moments} gives an empty plan, as a date cannot always be made from it
     * @param announced the windows the owner has been told about, possibly none
     * @return the days from today to the last day of the forecast, at most {@link #MAX_DAYS}, and each departure with a
     *     distance after now and before the last of those days ends
     * @see #planWithDepartures(List, Percent, Optional, Instant, List)
     */
    public Plan planWithDepartures(List<ForecastStep> forecast, Percent levelPct, Instant now,
            List<Window> announced) {
        return planWithDepartures(forecast, levelPct, Optional.empty(), now, announced);
    }

    /**
     * As {@link #planWithDepartures(List, Percent, Instant, List)}, from a level the owner entered at a moment: a
     * departure with a distance that left after that moment, up to now, keeps counting (#624). Its drive, and the daily
     * distance of its days from that moment up to now, come off the level, not below 0, so the plan keeps the car at
     * the level it is back with. The daily distance from now on is the plan's own, as for every day.
     *
     * @param forecast the forecast to plan on, in any order; empty gives an empty plan
     * @param levelPct the battery level the owner entered
     * @param enteredAt the moment the level was entered; empty for an assumed level, which is taken as the level now
     * @param now the current moment; nothing is planned before it
     * @param announced the windows the owner has been told about, possibly none
     * @return the plan, as {@link #planWithDepartures(List, Percent, Instant, List)} gives it
     */
    public Plan planWithDepartures(List<ForecastStep> forecast, Percent levelPct, Optional<Instant> enteredAt,
            Instant now, List<Window> announced) {
        if (forecast.isEmpty() || !Moments.within(now)) {
            return new Plan(List.of(), List.of());
        }
        var end = planEnd(forecast, now);
        var steps = forecast.stream().filter(step -> step.start().isBefore(end)).toList();
        if (steps.isEmpty()) {
            return new Plan(List.of(), List.of());
        }
        var running = announced.stream()
                .filter(window -> window.isRunningAt(now))
                .map(window -> window.remainingAfter(now))
                .toList();
        var todayStart = today(now).atStartOfDay(zone).toInstant();
        var carried = running.stream().filter(window -> window.start().isBefore(todayStart)).toList();
        // not a solar window of today: its remaining charge is in the battery before today's charging
        double levelNowPct = enteredAt.map(entered -> Math.max(0, levelPct.value() - departedPct(entered, now)))
                .orElse(levelPct.value());
        double startPct = withRunning(levelNowPct, preferences.targetPct().value(), carried);
        var input = new Input(steps, startPct, now, running,
                WindowFinder.byDay(runsBeside(steps, now, running), zone), stepsByDay(steps),
                end.minusNanos(1).atZone(zone).toLocalDate());
        var ahead = departuresAhead(end, now);
        var days = new ArrayList<DayPlan>();
        var levels = new ArrayList<Percent>();
        double level = input.levelPct();
        for (var date = today(now); !date.isAfter(input.lastDay()); date = date.plusDays(1)) {
            var day = planDay(date, level, input, ahead, levels);
            days.add(day);
            level = day.endLevelPct().value();
        }
        var departures = new ArrayList<Departure>();
        for (int i = 0; i < ahead.size(); i++) {
            var leaving = ahead.get(i);
            departures.add(new Departure(leaving.away(), leaving.drivePct(), leaving.requiredPct(), levels.get(i)));
        }
        return new Plan(days, departures, carried);
    }

    private record Input(List<ForecastStep> forecast, double levelPct, Instant now, List<Window> running,
            Map<LocalDate, List<SurplusRun>> runsByDay, Map<LocalDate, List<ForecastStep>> stepsByDay,
            LocalDate lastDay) {
    }

    /**
     * A departure the plan charges for, before its level is known.
     *
     * @param drivePct the part of the battery the drive there and back takes
     * @param requiredPct the level it needs at its departure; above 100 when even a full battery is not enough
     */
    private record Leaving(OneOffAwayPeriod away, double drivePct, double requiredPct) {

        Instant departure() {
            return away.start();
        }
    }

    /** The away periods with a distance that depart after now and before the plan ends, in time order. */
    private List<Leaving> departuresAhead(Instant end, Instant now) {
        return away.oneOff().stream()
                .filter(period -> period.distanceKm().isPresent())
                .filter(period -> period.start().isAfter(now) && period.start().isBefore(end))
                .sorted(Comparator.comparing(OneOffAwayPeriod::start))
                .map(period -> {
                    double drivePct = drivePct(period.distanceKm().getAsInt());
                    return new Leaving(period, drivePct,
                            preferences.minimumPct().value() + drivePct + daysAwayDrivingPct(period, now));
                })
                .toList();
    }

    /**
     * What the departures with a distance that left after a level was entered, up to now, took since: their drive, and
     * the daily distance of their days from that moment up to now.
     */
    private double departedPct(Instant entered, Instant now) {
        return away.oneOff().stream()
                .distinct()
                .filter(period -> period.distanceKm().isPresent())
                .filter(period -> period.start().isAfter(entered) && !period.start().isAfter(now))
                .mapToDouble(period -> drivePct(period.distanceKm().getAsInt())
                        + daysAwayDrivenPct(period, entered, now))
                .sum();
    }

    /**
     * The daily distance of the days an away period lasts, for the part of them between two moments; only the days
     * from the later of its start and {@code from} to the earlier of its end and {@code to} are visited.
     */
    private double daysAwayDrivenPct(OneOffAwayPeriod period, Instant from, Instant to) {
        if (!period.end().isAfter(from)) {
            return 0;
        }
        var first = Hours.latest(period.start(), from).atZone(zone).toLocalDate();
        var last = Hours.earliest(period.end().minusNanos(1), to).atZone(zone).toLocalDate();
        double days = 0;
        for (var date = first; !date.isAfter(last); date = date.plusDays(1)) {
            var dayStart = date.atStartOfDay(zone).toInstant();
            var dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();
            double hours = Hours.between(Hours.latest(dayStart, from), Hours.earliest(dayEnd, to));
            days += Math.max(0, hours) / Hours.between(dayStart, dayEnd);
        }
        return days * dailyDrivingPct();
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
                .collect(Collectors.groupingBy(step -> step.start().atZone(zone).toLocalDate(), Collectors.toList()));
    }

    /**
     * One day, in parts cut at its departures. Each part charges on solar power up to the target level, or up to what
     * the next departure needs on its day and the day before. The day's solar charging aims at the highest of its
     * parts' levels. The level after charging is the one {@link DayPlan#levelAfterChargingPct()} describes.
     *
     * @param levels the level at each departure, in the order of {@code ahead}, to which this day's are added
     */
    private DayPlan planDay(LocalDate date, double startPct, Input input, List<Leaving> ahead, List<Percent> levels) {
        var dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();
        var runs = input.runsByDay().getOrDefault(date, List.of());
        var windows = new ArrayList<Window>();
        var departureLevels = new ArrayList<Percent>();
        double level = startPct;
        // charging only raises the level, so the first departure's level, or without one the level after the day's
        // charging, is at least the start
        double highestPct = 0;
        double drivesPct = 0;
        double shortPct = 0;
        double chargeToPct = 0;
        var partStart = date.atStartOfDay(zone).toInstant();
        for (var leaving : ahead) {
            var departure = leaving.departure();
            if (!departure.atZone(zone).toLocalDate().equals(date)) {
                continue;
            }
            double capPct = capPct(date, departure, ahead);
            chargeToPct = Math.max(chargeToPct, capPct);
            level = chargePart(partStart, departure, level, capPct, runs, input.running(), windows);
            highestPct = Math.max(highestPct, level);
            departureLevels.add(new Percent(level));
            levels.add(new Percent(level));
            shortPct += Math.max(0, leaving.drivePct() - level);
            drivesPct += leaving.drivePct();
            level = Math.max(0, level - leaving.drivePct());
            partStart = departure;
        }
        double capPct = capPct(date, dayEnd, ahead);
        chargeToPct = Math.max(chargeToPct, capPct);
        level = chargePart(partStart, dayEnd, level, capPct, runs, input.running(), windows);

        double otherPct = otherDrivingPct(date, input.now());
        shortPct += Math.max(0, otherPct - level);
        double end = Math.max(0, level - otherPct);
        double after = Math.max(Math.max(highestPct, level), end);
        return new DayPlan(date, new Percent(startPct), departureLevels, windows, new Percent(after),
                new Percent(chargeToPct), new Percent(end), otherPct + drivesPct, shortPct,
                input.stepsByDay().getOrDefault(date, List.of()));
    }

    /**
     * Charges on solar power in one part of a day, up to {@code capPct}, after the running windows that start in it;
     * the windows go to {@code windows} in time order, the level after comes back.
     */
    private double chargePart(Instant from, Instant to, double levelPct, double capPct, List<SurplusRun> dayRuns,
            List<Window> running, List<Window> windows) {
        var kept = running.stream().filter(window -> within(window.start(), from, to)).toList();
        var runs = dayRuns.stream().filter(run -> within(run.start(), from, to)).toList();
        double keptPct = withRunning(levelPct, capPct, kept);
        var found = finder.windows(runs, energyToReachKwh(capPct, keptPct));
        windows.addAll(kept);
        windows.addAll(found);
        return Math.min(keptPct + batteryPct(solarKwh(found)), Math.max(keptPct, capPct));
    }

    /**
     * The level after running windows: their grid charge in full, up to a full battery, then their solar charge up to
     * {@code capPct}, or the level after the grid charge when that is higher.
     */
    private double withRunning(double levelPct, double capPct, List<Window> running) {
        double gridPct = Math.min(100, levelPct + batteryPct(running.stream().mapToDouble(Window::importKwh).sum()));
        return Math.min(gridPct + batteryPct(solarKwh(running)), Math.max(gridPct, capPct));
    }

    /** The part of the battery that this much energy from the wall fills. */
    private double batteryPct(double kwh) {
        return kwh * system.charger().efficiency() / system.car().usableBatteryKwh() * 100;
    }

    private static boolean within(Instant moment, Instant from, Instant to) {
        return !moment.isBefore(from) && moment.isBefore(to);
    }

    /**
     * The target level, or what the next departure needs, at most 100, on its day and the day before when that is
     * more.
     */
    private double capPct(LocalDate date, Instant partEnd, List<Leaving> ahead) {
        double targetPct = preferences.targetPct().value();
        return ahead.stream()
                .filter(leaving -> !leaving.departure().isBefore(partEnd))
                .findFirst()
                .filter(leaving -> !date.isBefore(leaving.departure().atZone(zone).toLocalDate().minusDays(1)))
                .map(leaving -> Math.max(targetPct, Math.min(100, leaving.requiredPct())))
                .orElse(targetPct);
    }

    /**
     * @return the wall-side energy in kWh, 0 when the level is at or above the target
     */
    double energyNeededKwh(Percent levelPct) {
        return energyToReachKwh(preferences.targetPct().value(), levelPct.value());
    }

    private double energyToReachKwh(double capPct, double levelPct) {
        double missingPct = Math.max(0, capPct - levelPct);
        double batteryKwh = missingPct / 100 * system.car().usableBatteryKwh();
        return batteryKwh / system.charger().efficiency();
    }

    /** The part of the battery a drive takes, with the drive surcharge. */
    private double drivePct(int km) {
        return km * driveKwhPerKm(system.car()) / system.car().usableBatteryKwh() * 100;
    }

    /**
     * The energy a km of a drive with a distance takes from the battery: the consumption with the
     * {@link #DRIVE_SURCHARGE_PCT}.
     *
     * @param car the car
     * @return kWh per km, more than 0
     */
    static double driveKwhPerKm(Car car) {
        return car.consumptionKwhPer100km() / 100 * (1 + DRIVE_SURCHARGE_PCT / 100);
    }

    /** The daily distance of the days an away period lasts, from the day it starts to the day it ends. */
    private double daysAwayDrivingPct(OneOffAwayPeriod period, Instant now) {
        var last = period.end().minusNanos(1).atZone(zone).toLocalDate();
        double pct = 0;
        for (var date = period.start().atZone(zone).toLocalDate(); !date.isAfter(last); date = date.plusDays(1)) {
            pct += otherDrivingPct(date, now);
        }
        return pct;
    }

    /** The daily distance of a day; today only the share still to come. */
    private double otherDrivingPct(LocalDate date, Instant now) {
        return dailyDrivingPct() * (date.equals(today(now)) ? shareOfDayLeft(now) : 1);
    }

    private double dailyDrivingPct() {
        var car = system.car();
        return car.kmPerDay() * car.consumptionKwhPer100km() / 100 / car.usableBatteryKwh() * 100;
    }

    private static double solarKwh(List<Window> windows) {
        return windows.stream().mapToDouble(Window::solarKwh).sum();
    }

    private LocalDate today(Instant now) {
        return now.atZone(zone).toLocalDate();
    }

    /**
     * The end of the forecast, or the start of the day {@link #MAX_DAYS} after today when that comes first. A step that
     * ends exactly at midnight belongs to the day before.
     */
    private Instant planEnd(List<ForecastStep> forecast, Instant now) {
        var end = forecast.stream().map(ForecastStep::end).max(Comparator.naturalOrder()).orElseThrow();
        return Hours.earliest(end, today(now).plusDays(MAX_DAYS).atStartOfDay(zone).toInstant());
    }

    /** The share of today still to come: the driving already done is in the battery level. */
    private double shareOfDayLeft(Instant now) {
        var today = today(now);
        var start = today.atStartOfDay(zone).toInstant();
        var end = today.plusDays(1).atStartOfDay(zone).toInstant();
        return Math.min(Math.max(Hours.between(now, end) / Hours.between(start, end), 0.0), 1.0);
    }
}
