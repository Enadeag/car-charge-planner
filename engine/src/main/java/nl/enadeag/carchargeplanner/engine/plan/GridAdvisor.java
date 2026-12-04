package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Advises a grid charge when the battery would end a day below the minimum charge level, on a day that is not a trip's,
 * and a grid charge can help.
 *
 * <p>A window ends by the midnight of the day it starts on when one that does takes the whole charge. Otherwise it may
 * run on into the next day, as a trip's grid charge does: it then counts after its day's driving and stops before the
 * next day's absences and solar windows, and an hour before a trip's departure.
 */
public final class GridAdvisor {

    /** A shortfall smaller than this is forecast noise, not worth advice; so is room for a charge smaller than this. */
    static final double MIN_DEFICIT_PCT = 1.0;

    private final HomeSystem system;
    private final PlanningPreferences preferences;
    private final AwayTimes away;
    private final ZoneId zone;
    private final GridPlacements placements;

    /**
     * Makes an advisor for one home, one set of preferences and the times the car is away.
     *
     * @param system the home and equipment
     * @param preferences the planning preferences, for the minimum charge level, the margin and the charging hours
     * @param away when the car is not at home; no grid charge is advised in that time, {@link AwayTimes#NONE} for
     *     none. The same times the {@link Planner} was given.
     */
    public GridAdvisor(HomeSystem system, PlanningPreferences preferences, AwayTimes away) {
        this.system = system;
        this.preferences = preferences;
        this.away = away;
        this.zone = system.timezone();
        this.placements = new GridPlacements(system, preferences);
    }

    /**
     * Advice for the worst day that ends below the minimum after its planned solar charging and driving, so a dip that
     * solar charging fixes in time gives no advice, or whose driving runs the car out, even when a trip's grid charge
     * that evening brings it back. The dips count from the first up to the first day after it that keeps nothing of an
     * earlier charge, as its solar charging reaches what it aims at, the battery is full or a trip's grid charge
     * charges to its own limit that day, and up to and including the first day that runs the car out, a trip's day
     * too, as the plan starts the day after it from 0; the later dips are left to the advice that follows once these
     * are behind. The worst is the one of them furthest below the minimum, on a tie the earlier. Its window goes on or
     * before the first dip's day whenever a window fits there, with the most one there brings, so it lifts every dip
     * up to the worst; only without one there does it go where the worst day's own placement puts it. The days of a
     * trip are left to its advice, and the window is placed after the return of the trips that leave before the first
     * day it covers, and clear of their grid charges.
     *
     * @param plan the plan the {@link Planner} made from this forecast, with its trips and the windows it carries over
     *     from before today, which no window overlaps
     * @param forecast the forecast the plan was made from, in time order
     * @param now the current moment; no window is placed before it
     * @return the advice, or empty when no day ends more than 1 percentage point below the minimum, as less is
     *     forecast noise, when the worst day's driving runs the car out and no day up to it has room for a charge of 1
     *     percentage point or more, as a grid charge cannot help, or when the forecast is empty
     */
    public Optional<GridAdvice> advise(Plan plan, List<ForecastStep> forecast, Instant now) {
        var days = plan.days();
        var dips = days.stream()
                .filter(day -> plan.trips().stream().noneMatch(trip -> trip.trip().covers(day.date(), zone)))
                .filter(this::endsBelowMinimum)
                .toList();
        if (dips.isEmpty() || forecast.isEmpty()) {
            return Optional.empty();
        }
        var planned = new ArrayList<BlockedTime>();
        plan.trips().stream()
                .flatMap(trip -> trip.grid().stream())
                .forEach(grid -> planned.add(new BlockedTime(grid.window().start(), grid.window().end())));
        days.forEach(day -> day.windows()
                .forEach(window -> planned.add(new BlockedTime(window.start(), window.end()))));
        plan.carried().forEach(window -> planned.add(new BlockedTime(window.start(), window.end())));
        var firstDip = dips.get(0).date();
        var split = days.stream()
                .filter(day -> day.date().isAfter(firstDip))
                .filter(day -> keptPct(day, plan.trips()) < MIN_DEFICIT_PCT)
                .map(DayPlan::date)
                .findFirst();
        var runOut = days.stream()
                .filter(day -> !day.date().isBefore(firstDip))
                .filter(GridAdvisor::runsOut)
                .map(DayPlan::date)
                .findFirst();
        var group = dips.stream()
                .filter(dip -> split.isEmpty() || dip.date().isBefore(split.get()))
                .filter(dip -> runOut.isEmpty() || !dip.date().isAfter(runOut.get()))
                .toList();
        return advice(days, plan.trips(), firstDip, worst(group), forecast, now, planned);
    }

    /** The moment the trips that leave before a day are all back, and not before now. */
    private static Instant notBefore(List<TripAdvice> trips, LocalDate day, ZoneId zone, Instant now) {
        var dayStart = day.atStartOfDay(zone).toInstant();
        return trips.stream()
                .map(TripAdvice::trip)
                .filter(trip -> trip.departure().isBefore(dayStart))
                .map(Trip::returnTime)
                .reduce(now, Hours::latest);
    }

    /**
     * Advice for a plan without trips.
     *
     * @param days the plan the {@link Planner} made from this forecast, for a car without trips
     * @param forecast the forecast the plan was made from, in time order
     * @param now the current moment; no window is placed before it
     * @return the advice, as {@link #advise(Plan, List, Instant)} gives it
     */
    Optional<GridAdvice> advise(List<DayPlan> days, List<ForecastStep> forecast, Instant now) {
        return advise(new Plan(days, List.of()), forecast, now);
    }

    private boolean endsBelowMinimum(DayPlan day) {
        return endLevelPct(day) < preferences.minimumPct().value() - MIN_DEFICIT_PCT;
    }

    /** The dip furthest below the minimum, to a millionth of a kWh, on a tie the earlier. */
    private DayPlan worst(List<DayPlan> dips) {
        DayPlan worst = dips.get(0);
        for (var dip : dips) {
            if (Charging.roundKwh(energyKwh(deficitPct(dip))) > Charging.roundKwh(energyKwh(deficitPct(worst)))) {
                worst = dip;
            }
        }
        return worst;
    }

    private double deficitPct(DayPlan day) {
        return preferences.minimumPct().value() - endLevelPct(day);
    }

    /**
     * The level at the end of the day less the driving the battery cannot hold: below 0 when the driving exceeds the
     * battery. A day whose driving runs the car out by more than the noise is read by that run-out, whatever a trip's
     * grid charge brings that evening, as the car cannot drive on an empty battery; on any other day a trip's grid
     * charge after the driving counts.
     */
    private static double endLevelPct(DayPlan day) {
        double shortPct = day.drivingShortPct();
        return runsOut(day) ? -shortPct : day.endLevelPct().value() - shortPct;
    }

    private static boolean runsOut(DayPlan day) {
        return day.drivingShortPct() > MIN_DEFICIT_PCT;
    }

    /**
     * The advice for the dip: a window on or before the first dip's day when there is one, with the most such a
     * window brings and after the return of the trips that leave before the first dip, so it lifts every dip up to
     * this one; otherwise the dip's own placement over the days up to it.
     */
    private Optional<GridAdvice> advice(List<DayPlan> days, List<TripAdvice> trips, LocalDate firstDip, DayPlan dip,
            List<ForecastStep> forecast, Instant now, List<BlockedTime> planned) {
        double endLevelPct = endLevelPct(dip);
        double deficitPct = deficitPct(dip);
        var daysUpToDip = days.subList(0, days.indexOf(dip) + 1);
        var early = Optional.<Charge>empty();
        if (firstDip.isBefore(dip.date())) {
            early = placement(daysUpToDip, firstDip, trips, deficitPct, runsOut(dip), forecast,
                    notBefore(trips, firstDip, zone, now), planned).filter(charge -> charge.window().isPresent());
        }
        var placed = early.isPresent() ? early : placement(daysUpToDip, dip.date(), trips, deficitPct, runsOut(dip),
                forecast, notBefore(trips, dip.date(), zone, now), planned);
        return placed
                .map(charge -> new GridAdvice(dip.date(), endLevelPct, deficitPct, energyKwh(charge.chargePct()),
                        endLevelPct + charge.chargePct(), charge.window(),
                        charge.window().map(found -> chargeLimit(charge.fromPct(), found))));
    }

    private double energyKwh(double pct) {
        return pct / 100 * system.car().usableBatteryKwh() / system.charger().efficiency();
    }

    /**
     * The battery level the window brings the battery to from a level, rounded up to a whole percentage, so a charge
     * limit set to it stops the charge only once the window's energy is in; at most 100.
     */
    private Percent chargeLimit(double fromPct, Window window) {
        return Charging.chargeLimit(fromPct + percentOf(window.energyKwh()));
    }

    /**
     * The battery level at a moment of a day before its driving: the level at the start of the day, or on the return
     * of a trip that day, with the charging done since.
     */
    private double levelAtPct(DayPlan day, List<TripAdvice> trips, Instant moment) {
        var from = day.date().atStartOfDay(zone).toInstant();
        double level = day.startLevelPct().value();
        for (var trip : trips) {
            var returned = trip.trip().returnTime();
            if (!returned.isBefore(from) && !returned.isAfter(moment)) {
                from = returned;
                level = trip.returnLevelPct().value();
            }
        }
        // as the plan counts them: a solar window for its solar energy, a trip's grid charge for all of it
        for (var solar : day.windows()) {
            if (within(solar, from, moment)) {
                level += percentOf(solar.solarKwh());
            }
        }
        for (var trip : trips) {
            var grid = trip.grid().map(TripGridCharge::window);
            if (grid.isPresent() && within(grid.get(), from, moment)) {
                level += percentOf(grid.get().energyKwh());
            }
        }
        return level;
    }

    private static boolean within(Window window, Instant from, Instant to) {
        return !window.start().isBefore(from) && !window.end().isAfter(to);
    }

    private double percentOf(double wallKwh) {
        return wallKwh * system.charger().efficiency() / system.car().usableBatteryKwh() * 100;
    }

    /**
     * What the advice charges, in percentage points of the battery, and the window to charge it in.
     *
     * @param window empty when no day has room for the charge
     * @param fromPct the battery level the window starts from, as the plan counts it, which its charge limit adds the
     *     window's charge to; 0 without a window
     */
    private record Charge(double chargePct, Optional<Window> window, double fromPct) {
    }

    /**
     * The room up to a full battery for a charge on one day. Before the day's driving it is 100 less the level at a
     * quarter's start; after the driving, as a charge in the evening or the night, 100 less the level the day ends at.
     *
     * @param beforePct the room before the driving at the start of each quarter it is measured at
     * @param afterPct the room after the driving; 0 on a day the car runs out on, whose charge must come before its
     *     driving
     * @param anyPct the larger of the two at the start of each quarter a charge may start at, the room after the
     *     driving only from {@code afterFrom} on
     * @param afterFrom the earliest start of a charge after the driving: the end of the day's last solar window, so
     *     it starts after the day's solar charging, and the end of the day's last absence, so it does not lie before
     *     driving the car is away for
     * @param sunEnd the end of the day's last solar window, or {@code notBefore} when that is later
     * @param sunLeavesPct the most a charge that starts before {@code sunEnd} may be, so the day's sun after it still
     *     has room for what the plan charges
     */
    private record Rooms(Map<Instant, Double> beforePct, double afterPct, Map<Instant, Double> anyPct,
            Instant afterFrom, Instant sunEnd, double sunLeavesPct) {

        /** Whether a charge before the driving fits at a start: in the room there, and beside the sun after it. */
        boolean fitsBefore(Instant start, double chargePct) {
            return beforePct.getOrDefault(start, 0.0) >= chargePct
                    && (!start.isBefore(sunEnd) || sunLeavesPct >= chargePct);
        }
    }

    /**
     * The charge and its window, on one of the days up to {@code lastDay}. It counts before its day's driving when the
     * room at its start holds the charge; otherwise after it, where it starts as late as it can within the charging
     * hours, so the charge limit is the level the day ends at plus the charge, and not before the end of the day's
     * last absence. A day the car runs out on needs its charge before its driving, after the solar charging the plan
     * still puts in that day, so the charge limit never stops that sun. The charge is the deficit, or less when the
     * room, what the free time can deliver, what the day's own sun after the window leaves room for, or what the days
     * after the window's day up to the dip keep of it is less: of the days, the one whose window brings the most, on a
     * tie the latest; a charge smaller than the noise is none. Without a window the charge is the deficit for an
     * ordinary dip and the largest room of the last day with room for a run-out; empty when the car runs out and no
     * day has room.
     *
     * <p>A window ends by its day's midnight unless a window that runs on after it brings more: that one starts on
     * the day, counts after the day's driving, and stops before the next day's absences, solar windows and an hour
     * before a trip's departure.
     *
     * @param days the days up to and including the dip
     * @param lastDay the last day a window may lie on
     * @param planned where no window may go: the windows of every day, a running announced one among them, the
     *     trips' grid charges and the running windows carried over from before today
     */
    private Optional<Charge> placement(List<DayPlan> days, LocalDate lastDay, List<TripAdvice> trips,
            double deficitPct, boolean runsOut, List<ForecastStep> forecast, Instant notBefore,
            List<BlockedTime> planned) {
        var awayTime = away.during(forecast, zone);
        var unavailable = new ArrayList<>(awayTime);
        unavailable.addAll(planned);
        var beforeDepartures = new ArrayList<>(unavailable);
        trips.forEach(trip -> beforeDepartures.add(new BlockedTime(
                trip.trip().departure().minus(Planner.GRID_DONE_BEFORE_DEPARTURE), trip.trip().departure())));
        var dipDate = days.get(days.size() - 1).date();
        var latestFirst = new ArrayList<>(days);
        Collections.reverse(latestFirst);
        Charge most = null;
        Charge withoutWindow = null;
        double keptPct = deficitPct;
        DayPlan next = null;
        for (var day : latestFirst) {
            if (next != null) {
                keptPct = Math.min(keptPct, keptPct(next, trips));
            }
            next = day;
            if (day.date().isAfter(lastDay)) {
                continue;
            }
            var quarters = placements.quarterHours(day.date(), day.date(), forecast, unavailable);
            var rooms = rooms(day, trips, quarters, notBefore, runsOut, runsOut && day.date().equals(dipDate),
                    awayTime);
            Charge dayCharge = null;
            for (double chargePct : chargesWithRoom(quarters, rooms.anyPct(), keptPct)) {
                var charge = place(quarters, rooms, chargePct, notBefore);
                if (charge.isPresent()) {
                    dayCharge = charge.get();
                    break;
                }
            }
            var throughNight = new ArrayList<>(quarters);
            throughNight.addAll(placements.quarterHours(day.date().plusDays(1), day.date().plusDays(1), forecast,
                    beforeDepartures));
            var crossing = crossing(throughNight, rooms, keptPct, day.date().plusDays(1).atStartOfDay(zone)
                    .toInstant());
            if (crossing.isPresent() && (dayCharge == null || bringsMore(crossing.get(), dayCharge))) {
                dayCharge = crossing.get();
            }
            if (dayCharge != null && (most == null || bringsMore(dayCharge, most))) {
                most = dayCharge;
            }
            if (withoutWindow == null) {
                withoutWindow = (runsOut ? largestRoom(rooms.anyPct(), keptPct) : Optional.of(deficitPct))
                        .map(chargePct -> new Charge(chargePct, Optional.empty(), 0))
                        .orElse(null);
            }
        }
        return Optional.ofNullable(most != null ? most : withoutWindow);
    }

    /**
     * How much of a charge on an earlier day a day keeps: nothing on a day a trip's grid charge starts, as it charges
     * to its own limit, and otherwise what {@link #keptThroughPct(DayPlan)} gives.
     */
    private double keptPct(DayPlan day, List<TripAdvice> trips) {
        boolean tripGridCharge = trips.stream()
                .flatMap(trip -> trip.grid().stream())
                .anyMatch(grid -> grid.window().start().atZone(zone).toLocalDate().equals(day.date()));
        return tripGridCharge ? 0 : keptThroughPct(day);
    }

    /**
     * How much of a charge before its solar charging or on an earlier day a day keeps: up to a full battery at its
     * highest level, and on a day with solar charging up to the level that charging aims at, as the plan takes less
     * sun from a higher level.
     */
    private static double keptThroughPct(DayPlan day) {
        double upToPct = day.windows().isEmpty() ? 100 : day.chargeToPct().value();
        return Math.max(0, upToPct - day.levelAfterChargingPct().value());
    }

    /**
     * The window for a charge: before the day's driving where the room holds it, else after it, the latest, from
     * the earliest start a charge after the driving may have.
     */
    private Optional<Charge> place(List<GridPlacements.QuarterHour> quarters, Rooms rooms, double chargePct,
            Instant notBefore) {
        var before = bestPlacement(quarters, energyKwh(chargePct), notBefore,
                candidate -> rooms.fitsBefore(candidate.start(), chargePct));
        if (before.isPresent()) {
            return Optional.of(new Charge(chargePct, before, 100 - rooms.beforePct().get(before.get().start())));
        }
        if (rooms.afterPct() < chargePct) {
            return Optional.empty();
        }
        return latestPlacement(quarters, energyKwh(chargePct), rooms.afterFrom(), Instant.MAX)
                .map(window -> new Charge(chargePct, Optional.of(window), 100 - rooms.afterPct()));
    }

    /**
     * The charge after the day's driving in a window that may run on past the day's midnight: the largest one with a
     * window that starts on the day, the latest such window.
     *
     * @param quarters the quarters of the day and of the next
     * @param dayEnd the day's midnight, before which the window starts
     */
    private Optional<Charge> crossing(List<GridPlacements.QuarterHour> quarters, Rooms rooms, double keptPct,
            Instant dayEnd) {
        var afterPct = new HashMap<Instant, Double>();
        for (var quarter : quarters) {
            var start = quarter.start();
            if (!start.isBefore(rooms.afterFrom()) && start.isBefore(dayEnd)) {
                afterPct.put(start, rooms.afterPct());
            }
        }
        for (double chargePct : chargesWithRoom(quarters, afterPct, keptPct)) {
            var window = latestPlacement(quarters, energyKwh(chargePct), rooms.afterFrom(), dayEnd);
            if (window.isPresent()) {
                return Optional.of(new Charge(chargePct, window, 100 - rooms.afterPct()));
            }
        }
        return Optional.empty();
    }

    /**
     * Whether a charge brings more energy than another, to the kWh's sixth decimal, so a rounding is no tie-breaker.
     */
    private boolean bringsMore(Charge charge, Charge than) {
        return Charging.roundKwh(energyKwh(charge.chargePct())) > Charging.roundKwh(energyKwh(than.chargePct()));
    }

    /**
     * The rooms of a day from {@code notBefore} on. Before the driving they are measured at each quarter's start;
     * when the dip is a day the car runs out on, on that day and on every day before it only from the end of the
     * day's last solar window on. A charge that starts before that window is capped by the room the day's sun leaves,
     * so it does not take the place of the sun the plan charges.
     *
     * @param runsOut whether the dip is a day the car runs out on
     * @param beforeOnly whether the day is that day, whose charge must come before its driving
     * @param awayTime when the car is away
     */
    private Rooms rooms(DayPlan day, List<TripAdvice> trips, List<GridPlacements.QuarterHour> quarters,
            Instant notBefore, boolean runsOut, boolean beforeOnly, List<BlockedTime> awayTime) {
        var afterSun = day.windows().stream().map(Window::end).reduce(notBefore, Hours::latest);
        var dayStart = day.date().atStartOfDay(zone).toInstant();
        var dayEnd = day.date().plusDays(1).atStartOfDay(zone).toInstant();
        var afterFrom = awayTime.stream()
                .filter(absence -> absence.overlaps(dayStart, dayEnd))
                .map(BlockedTime::end)
                .reduce(afterSun, Hours::latest);
        var beforeFrom = runsOut ? afterSun : notBefore;
        double afterPct = beforeOnly ? 0 : 100 - day.endLevelPct().value();
        double sunLeavesPct = keptThroughPct(day);
        var beforePct = new HashMap<Instant, Double>();
        var anyPct = new HashMap<Instant, Double>();
        for (var quarter : quarters) {
            var start = quarter.start();
            if (!start.isBefore(beforeFrom)) {
                beforePct.put(start, 100 - levelAtPct(day, trips, start));
                anyPct.put(start, start.isBefore(afterSun) ? Math.min(beforePct.get(start), sunLeavesPct)
                        : beforePct.get(start));
            }
            if (!start.isBefore(afterFrom)) {
                anyPct.merge(start, afterPct, Math::max);
            }
        }
        return new Rooms(beforePct, afterPct, anyPct, afterFrom, afterSun, sunLeavesPct);
    }

    /**
     * The charges a window can bring on a day, largest first: for each start in the charging hours, the deficit, or
     * less when the room there or what the charger delivers at its highest current in the free time from there is
     * less, and not less than the noise.
     */
    private List<Double> chargesWithRoom(List<GridPlacements.QuarterHour> quarters, Map<Instant, Double> rooms,
            double deficitPct) {
        var maxKwhPerQuarter = Charging.powerKw(system.charger().maxAmps(), system.charger()) / 4;
        var charges = new ArrayList<Double>();
        int free = 0;
        for (int i = quarters.size() - 1; i >= 0; i--) {
            var quarter = quarters.get(i);
            free = quarter.free() ? free + 1 : 0;
            var roomPct = rooms.get(quarter.start());
            // a start that is not free gets 0, which the noise floor drops
            if (roomPct != null && preferences.chargingHours().allowStart(quarter.start(), zone)) {
                charges.add(Math.min(Math.min(deficitPct, roomPct), percentOf(free * maxKwhPerQuarter)));
            }
        }
        return charges.stream()
                .filter(chargePct -> chargePct >= MIN_DEFICIT_PCT)
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    /** The largest charge the room up to a full battery allows, when not below the noise. */
    private static Optional<Double> largestRoom(Map<Instant, Double> rooms, double deficitPct) {
        return rooms.values().stream()
                .map(roomPct -> Math.min(deficitPct, roomPct))
                .filter(chargePct -> chargePct >= MIN_DEFICIT_PCT)
                .max(Comparator.naturalOrder());
    }

    /**
     * The window that starts the latest, as a charge after the day's driving runs in the evening. On a tie the one
     * that takes the least from the grid, and then the lowest current; but the highest when the lowest runs past
     * {@code startsBefore}, so a window through the night is done as early as it can be.
     *
     * @param startsBefore the moment the window must start before
     */
    private Optional<Window> latestPlacement(List<GridPlacements.QuarterHour> quarters, double energyKwh,
            Instant notBefore, Instant startsBefore) {
        var charger = system.charger();
        var candidates = new ArrayList<Window>();
        for (int amps = charger.minAmps(); amps <= charger.maxAmps(); amps++) {
            placements.placements(quarters, energyKwh, amps, notBefore).stream()
                    .filter(candidate -> candidate.start().isBefore(startsBefore))
                    .forEach(candidates::add);
        }
        Window latest = null;
        for (var candidate : candidates) {
            if (latest == null || isLater(candidate, latest)) {
                latest = candidate;
            }
        }
        if (latest != null && latest.end().isAfter(startsBefore)) {
            for (var candidate : candidates) {
                if (!isLater(latest, candidate) && candidate.amps() > latest.amps()) {
                    latest = candidate;
                }
            }
        }
        return Optional.ofNullable(latest);
    }

    private static boolean isLater(Window candidate, Window than) {
        return candidate.start().isAfter(than.start()) || candidate.start().equals(than.start())
                && Charging.roundKwh(candidate.importKwh()) < Charging.roundKwh(than.importKwh());
    }

    /**
     * The window that takes the least from the grid, so it uses the most leftover surplus. The currents are tried from
     * the lowest up and the start times from the earliest on, so on a tie the lowest current wins, and then the
     * earliest start.
     */
    private Optional<Window> bestPlacement(List<GridPlacements.QuarterHour> quarters, double energyKwh,
            Instant notBefore, Predicate<Window> fits) {
        var charger = system.charger();
        Window best = null;
        for (int amps = charger.minAmps(); amps <= charger.maxAmps(); amps++) {
            for (var candidate : placements.placements(quarters, energyKwh, amps, notBefore)) {
                if (!fits.test(candidate)) {
                    continue;
                }
                if (best == null || Charging.roundKwh(candidate.importKwh()) < Charging.roundKwh(best.importKwh())) {
                    best = candidate;
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
