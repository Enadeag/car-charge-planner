package nl.enadeag.carchargeplanner.engine.plan;

import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.Instant;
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
     * Advice for the first day that ends below the minimum after its planned solar charging and driving, so a dip that
     * solar charging fixes in time gives no advice, or whose driving runs the car out, even when a trip's grid charge
     * that evening brings it back. The days of a trip are left to its advice, and the window is placed after the return
     * of the trips before the dip and clear of their grid charges.
     *
     * @param plan the plan the {@link Planner} made from this forecast, with its trips
     * @param forecast the forecast the plan was made from, in time order
     * @param now the current moment; no window is placed before it
     * @return the advice, or empty when no day ends more than 1 percentage point below the minimum, as less is
     *     forecast noise, when the day's driving runs the car out and no day up to it has room for a charge of 1
     *     percentage point or more, as a grid charge cannot help, or when the forecast is empty
     */
    public Optional<GridAdvice> advise(Plan plan, List<ForecastStep> forecast, Instant now) {
        var days = plan.days();
        var dip = days.stream()
                .filter(day -> plan.trips().stream().noneMatch(trip -> trip.trip().covers(day.date(), zone)))
                .filter(this::endsBelowMinimum)
                .findFirst();
        if (dip.isEmpty() || forecast.isEmpty()) {
            return Optional.empty();
        }
        var dipStart = dip.get().date().atStartOfDay(zone).toInstant();
        var notBefore = plan.trips().stream()
                .map(TripAdvice::trip)
                .filter(trip -> trip.departure().isBefore(dipStart))
                .map(Trip::returnTime)
                .reduce(now, Hours::latest);
        var tripGrid = plan.trips().stream()
                .flatMap(trip -> trip.grid().stream())
                .map(grid -> new BlockedTime(grid.window().start(), grid.window().end()))
                .toList();
        return advice(days, plan.trips(), dip.get(), forecast, notBefore, tripGrid);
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

    private Optional<GridAdvice> advice(List<DayPlan> days, List<TripAdvice> trips, DayPlan dip,
            List<ForecastStep> forecast, Instant notBefore, List<BlockedTime> tripGrid) {
        double endLevelPct = endLevelPct(dip);
        double deficitPct = preferences.minimumPct().value() - endLevelPct;
        var daysUpToDip = days.subList(0, days.indexOf(dip) + 1);
        return latestPlacement(daysUpToDip, trips, deficitPct, runsOut(dip), forecast, notBefore, tripGrid)
                .map(charge -> new GridAdvice(dip.date(), endLevelPct, deficitPct, energyKwh(charge.chargePct()),
                        endLevelPct + charge.chargePct(), charge.window(),
                        charge.window().map(found -> chargeLimit(days, trips, found))));
    }

    private double energyKwh(double pct) {
        return pct / 100 * system.car().usableBatteryKwh() / system.charger().efficiency();
    }

    /**
     * The battery level the window brings the battery to, rounded up to a whole percentage, so a charge limit set to it
     * stops the charge only once the window's energy is in; at most 100.
     */
    private Percent chargeLimit(List<DayPlan> days, List<TripAdvice> trips, Window window) {
        double afterPct = levelAtPct(days, trips, window.start()) + percentOf(window.energyKwh());
        return Charging.chargeLimit(afterPct);
    }

    /**
     * The battery level at a moment of the plan: the level at the start of its day, or on the return of a trip that
     * day, with the charging done since.
     */
    private double levelAtPct(List<DayPlan> days, List<TripAdvice> trips, Instant moment) {
        var date = moment.atZone(zone).toLocalDate();
        var day = days.stream().filter(planned -> planned.date().equals(date)).findFirst().orElseThrow();
        var from = date.atStartOfDay(zone).toInstant();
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
     */
    private record Charge(double chargePct, Optional<Window> window) {
    }

    /**
     * The charge and its best window. A window does not cross midnight. For an ordinary dip it is on the last of the
     * days that has room for the whole charge. A day the car runs out on needs its charge before its driving, so there
     * the charge is at most the room up to a full battery at the window's start, which comes after the solar charging
     * the plan still puts in that day, so the charge limit never stops that sun: of the days, the one whose window
     * brings the most, on a tie the latest, and a charge smaller than the noise is none. Without a window the charge
     * is the largest of the last day with room; empty when the car runs out and no day has room.
     */
    private Optional<Charge> latestPlacement(List<DayPlan> days, List<TripAdvice> trips, double deficitPct,
            boolean runsOut, List<ForecastStep> forecast, Instant notBefore, List<BlockedTime> tripGrid) {
        var awayTime = away.during(forecast, zone);
        var latestFirst = new ArrayList<>(days);
        Collections.reverse(latestFirst);
        Charge most = null;
        Charge withoutWindow = null;
        for (var day : latestFirst) {
            var unavailable = new ArrayList<>(awayTime);
            unavailable.addAll(tripGrid);
            day.windows().forEach(window -> unavailable.add(new BlockedTime(window.start(), window.end())));
            var quarters = placements.quarterHours(day.date(), day.date(), forecast, unavailable);
            var rooms = runsOut ? roomsAfterSun(day, trips, quarters, notBefore) : Map.<Instant, Double>of();
            var charges = runsOut ? chargesWithRoom(quarters, rooms, deficitPct) : List.of(deficitPct);
            for (double chargePct : charges) {
                var window = bestPlacement(quarters, energyKwh(chargePct), notBefore,
                        candidate -> !runsOut || rooms.getOrDefault(candidate.start(), 0.0) >= chargePct);
                if (window.isPresent()) {
                    var charge = new Charge(chargePct, window);
                    if (!runsOut) {
                        return Optional.of(charge);
                    }
                    if (most == null || bringsMore(charge, most)) {
                        most = charge;
                    }
                    break;
                }
            }
            if (withoutWindow == null) {
                withoutWindow = (runsOut ? largestRoom(rooms, deficitPct) : Optional.of(deficitPct))
                        .map(chargePct -> new Charge(chargePct, Optional.empty()))
                        .orElse(null);
            }
        }
        return Optional.ofNullable(most != null ? most : withoutWindow);
    }

    /** Whether a charge brings more energy than another, to the kWh's sixth decimal, so a rounding is no tie-breaker. */
    private boolean bringsMore(Charge charge, Charge than) {
        return Charging.roundKwh(energyKwh(charge.chargePct())) > Charging.roundKwh(energyKwh(than.chargePct()));
    }

    /**
     * The room up to a full battery at each quarter's start from {@code notBefore} on and from the end of the day's
     * last solar window on: 100 less the level there.
     */
    private Map<Instant, Double> roomsAfterSun(DayPlan day, List<TripAdvice> trips,
            List<GridPlacements.QuarterHour> quarters, Instant notBefore) {
        var from = day.windows().stream().map(Window::end).reduce(notBefore, Hours::latest);
        var rooms = new HashMap<Instant, Double>();
        for (var quarter : quarters) {
            if (!quarter.start().isBefore(from)) {
                rooms.put(quarter.start(), 100 - levelAtPct(List.of(day), trips, quarter.start()));
            }
        }
        return rooms;
    }

    /**
     * The charges a window can bring on a day the car runs out on, largest first: for each start in the charging
     * hours, the deficit, or less when the room there or what the charger delivers at its highest current in the free
     * time from there is less, and not less than the noise.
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
