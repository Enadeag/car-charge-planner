package nl.enadeag.carchargeplanner.engine.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.away.WeeklyAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.Charger;
import nl.enadeag.carchargeplanner.engine.config.Coordinates;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.House;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The rules every plan keeps, checked on random homes, forecasts, away times and trips. Each case comes from its own
 * seed, so a failing seed can be run again on its own.
 */
class PlannerInvariantsTest {

    private static final double EPS = 1e-6;
    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 7, 1);

    /** One random case: everything the planner and the advisor are given. */
    private record Case(HomeSystem system, PlanningPreferences preferences, AwayTimes away, List<ForecastStep> forecast,
            Percent soc, Instant now) {
    }

    static Stream<Long> seeds() {
        return LongStream.range(0, 300).boxed();
    }

    @ParameterizedTest(name = "seed {0}")
    @MethodSource("seeds")
    void everyPlanKeepsItsRules(long seed) {
        var input = randomCase(new Random(seed));
        var plan = new Planner(input.system(), input.preferences(), input.away())
                .planWithTrips(input.forecast(), input.soc(), input.now(), List.of());
        var days = plan.days();
        var advice = new GridAdvisor(input.system(), input.preferences(), input.away())
                .advise(plan, input.forecast(), input.now());
        var zone = input.system().timezone();

        var windows = days.stream().flatMap(day -> day.windows().stream()).toList();
        var awayTime = input.away().during(input.forecast(), input.system().timezone());
        for (var window : windows) {
            assertThat(covered(input.forecast(), window.start(), window.end())).as("%s is inside the forecast", window).isTrue();
            assertThat(window.start()).as("%s starts from now", window).isAfterOrEqualTo(input.now());
            assertThat(Duration.between(window.start(), window.end()))
                    .as("%s lasts the minimum", window)
                    .isGreaterThanOrEqualTo(input.preferences().minWindow());
            assertThat(window.solarKwh()).as("%s takes no more than the surplus", window)
                    .isLessThanOrEqualTo(surplusKwh(input, window.start(), window.end()) + EPS);
            assertThat(window.importKwh()).as("%s imports within the tolerance", window)
                    .isLessThanOrEqualTo(input.preferences().importToleranceKwh() + EPS);
            assertThat(awayTime).as("%s is outside the away time", window)
                    .noneMatch(time -> time.overlaps(window.start(), window.end()));
        }
        var sorted = windows.stream().sorted(Comparator.comparing(Window::start)).toList();
        for (int i = 1; i < sorted.size(); i++) {
            assertThat(sorted.get(i).start()).as("%s does not overlap the window before", sorted.get(i))
                    .isAfterOrEqualTo(sorted.get(i - 1).end());
        }

        for (int i = 0; i < days.size(); i++) {
            var day = days.get(i);
            double start = day.startLevelPct().value();
            double after = day.levelAfterChargingPct().value();
            double end = day.endLevelPct().value();
            assertThat(after).as("%s is charged to at least its start", day.date()).isGreaterThanOrEqualTo(start);
            assertThat(after).as("%s is charged to its end or more", day.date()).isGreaterThanOrEqualTo(end);
            assertThat(after).as("%s is charged to at most a full battery", day.date()).isLessThanOrEqualTo(100);
            if (i > 0) {
                assertThat(day.startLevelPct()).as("%s starts where the day before ended", day.date())
                        .isEqualTo(days.get(i - 1).endLevelPct());
            }
            // the day's course: its start, the level at each departure, its solar charging after the last return (or
            // from the start), and its end
            var departing = plan.trips().stream()
                    .filter(trip -> trip.trip().departure().atZone(zone).toLocalDate().equals(day.date()))
                    .toList();
            if (departing.isEmpty()) {
                double solarPct = percentOf(input, solarKwh(day.windows()));
                double solarLevel = Math.min(start + solarPct, Math.max(start, day.chargeToPct().value()));
                assertThat(after).as("%s is charged to a level on its course", day.date())
                        .isCloseTo(Math.max(solarLevel, end), within(EPS));
            } else {
                // the last part's own cap does not show outside the planner, so its solar level is bounded, not known
                double highest = departing.stream().mapToDouble(trip -> trip.departureLevelPct().value())
                        .reduce(Math.max(start, end), Math::max);
                var last = departing.get(departing.size() - 1);
                double solarAfterPct = percentOf(input, solarKwh(day.windows().stream()
                        .filter(window -> !window.start().isBefore(last.trip().departure())).toList()));
                double reachable = last.returnLevelPct().value() + solarAfterPct;
                assertThat(after).as("%s is charged to a level on its course", day.date())
                        .isGreaterThanOrEqualTo(highest - EPS)
                        .isLessThanOrEqualTo(Math.max(highest, reachable) + EPS);
                if (solarAfterPct == 0) {
                    assertThat(after).as("%s without charging after its last return", day.date())
                            .isCloseTo(highest, within(EPS));
                }
            }
            boolean gridStarts = plan.trips().stream().flatMap(trip -> trip.grid().stream())
                    .anyMatch(grid -> grid.window().start().atZone(zone).toLocalDate().equals(day.date()));
            // a departure takes the trip off before the day's end, and a trip's grid charge adds after the driving
            if (departing.isEmpty() && !gridStarts) {
                assertThat(end - day.drivingShortPct()).as("%s ends by its driving below the level after", day.date())
                        .isCloseTo(after - day.drivingPct(), within(EPS));
            }
        }

        double minimum = input.preferences().minimumPct().value();
        if (advice.isEmpty()) {
            // the days of a trip are left to its advice, as the advisor leaves them
            days.stream()
                    .filter(day -> plan.trips().stream().noneMatch(trip -> trip.trip().covers(day.date(), zone)))
                    .forEach(day -> assertThat(day.endLevelPct().value() - day.drivingShortPct())
                            .as("no advice: %s ends at most a point under the minimum", day.date())
                            .isGreaterThanOrEqualTo(minimum - 1 - EPS));
            return;
        }
        var given = advice.get();
        double addedPct = given.energyKwh() * input.system().charger().efficiency()
                / input.system().car().usableBatteryKwh() * 100;
        assertThat(given.chargedEndLevelPct()).as("the end level with the grid charge")
                .isCloseTo(given.endLevelPct() + addedPct, within(EPS));
        var dip = days.stream().filter(day -> day.date().equals(given.day())).findFirst().orElseThrow();
        if (dip.drivingShortPct() > GridAdvisor.MIN_DEFICIT_PCT) {
            // a day the car runs out on gets what a window or the room up to a full battery allows
            assertThat(addedPct).as("a run-out's grid charge is at most what the day needs")
                    .isBetween(GridAdvisor.MIN_DEFICIT_PCT - EPS, given.deficitPct() + EPS);
        } else if (given.endLevelPct() + addedPct < minimum - EPS) {
            // an ordinary dip whose whole charge fits no window gets what the free time of one can deliver
            assertThat(given.window()).as("a grid charge short of the minimum has a window").isPresent();
            assertThat(addedPct).as("a grid charge short of the minimum").isGreaterThanOrEqualTo(
                    GridAdvisor.MIN_DEFICIT_PCT - EPS);
        } else {
            assertThat(given.endLevelPct() + addedPct).as("the grid charge brings the day up to the minimum")
                    .isCloseTo(minimum, within(EPS));
        }
        given.window().ifPresent(window -> {
            assertThat(window.start()).isAfterOrEqualTo(input.now());
            assertThat(window.start().atZone(input.system().timezone()).toLocalDate()).isBeforeOrEqualTo(given.day());
            assertThat(covered(input.forecast(), window.start(), window.end())).as("%s is inside the forecast", window)
                    .isTrue();
            assertThat(window.solarKwh() + window.importKwh()).as("%s gives the energy", window)
                    .isCloseTo(given.energyKwh(), within(EPS));
            assertThat(awayTime).as("%s is outside the away time", window)
                    .noneMatch(time -> time.overlaps(window.start(), window.end()));
            assertThat(windows).as("%s is clear of the solar windows", window)
                    .noneMatch(solar -> solar.start().isBefore(window.end()) && window.start().isBefore(solar.end()));
            assertThat(plan.trips().stream().flatMap(trip -> trip.grid().stream()).map(TripGridCharge::window))
                    .as("%s is clear of the trips' grid charges", window)
                    .noneMatch(grid -> grid.start().isBefore(window.end()) && window.start().isBefore(grid.end()));
        });
    }

    private static Case randomCase(Random random) {
        var zone = Forecasts.TZ;
        var phases = random.nextBoolean() ? Phases.ONE : Phases.THREE;
        int minAmps = 6 + random.nextInt(3);
        var system = new HomeSystem(new Coordinates(51.0, 5.0), Optional.empty(), zone, List.of(Forecasts.PANELS),
                new House(random.nextDouble() * 1.0), new Car(30 + random.nextInt(70), 14 + random.nextInt(10),
                        random.nextInt(120)),
                new Charger(phases, minAmps, minAmps + random.nextInt(27), 230, 0.8 + random.nextDouble() * 0.2));
        int minimum = 10 + random.nextInt(40);
        var preferences = new PlanningPreferences(new Percent(minimum), new Percent(minimum + 10 + random.nextInt(40)),
                0.5 + random.nextDouble() * 0.5, random.nextDouble() * 0.5,
                        Duration.ofMinutes(15 + random.nextInt(60)), Duration.ofMinutes(15));

        var start = FIRST_DAY.plusDays(random.nextInt(7));
        int days = 1 + random.nextInt(3);
        var step = Duration.ofMinutes(List.of(15, 30, 60).get(random.nextInt(3)));
        double peakKw = (0.3 + random.nextDouble() * 0.7) * (phases == Phases.THREE ? 16 : 8);
        var forecast = new ArrayList<ForecastStep>();
        var from = start.atStartOfDay(zone).toInstant();
        var end = start.plusDays(days).atStartOfDay(zone).toInstant();
        for (var at = from; at.isBefore(end); at = at.plus(step)) {
            if (random.nextInt(40) == 0) {
                continue; // a gap in the forecast
            }
            var local = at.atZone(zone);
            double hour = local.getHour() + local.getMinute() / 60.0;
            double sun = hour >= 6 && hour <= 20 ? Math.sin(Math.PI * (hour - 6) / 14) : 0;
            double cloud = 0.4 + random.nextDouble() * 0.6;
            forecast.add(new ForecastStep(at, at.plus(step), peakKw * sun * cloud));
        }
        if (forecast.isEmpty()) {
            forecast.add(new ForecastStep(from, from.plus(step), 0));
        }

        var recurring = new ArrayList<WeeklyAwayPeriod>();
        if (random.nextBoolean()) {
            int fromHour = 5 + random.nextInt(8);
            recurring.add(new WeeklyAwayPeriod(DayOfWeek.of(1 + random.nextInt(7)), LocalTime.of(fromHour, 0),
                    LocalTime.of(fromHour + 1 + random.nextInt(8), 30)));
        }
        var oneOff = new ArrayList<OneOffAwayPeriod>();
        if (random.nextBoolean()) {
            var awayFrom = from.plus(Duration.ofMinutes(5L * random.nextInt(12 * 24 * days)));
            oneOff.add(new OneOffAwayPeriod(awayFrom, awayFrom.plus(Duration.ofMinutes(5L + 5L * random.nextInt(12 * 12)))));
        }

        var now = from.plus(Duration.ofMinutes(random.nextInt(24 * 60)));
        var soc = new Percent(random.nextInt(101));
        // drawn last, so the cases without trips stay those of the seeds before trips were drawn
        var trips = new ArrayList<Trip>();
        int tripCount = random.nextInt(3);
        for (int i = 0; i < tripCount; i++) {
            var departure = from.plus(Duration.ofMinutes(15L * random.nextInt(4 * 24 * days)));
            var back = departure.plus(Duration.ofMinutes(15L + 15L * random.nextInt(4 * 30)));
            trips.add(new Trip(departure, back, 5 + random.nextInt(400), random.nextBoolean()));
        }
        return new Case(system, preferences, new AwayTimes(recurring, oneOff, trips), List.copyOf(forecast), soc, now);
    }

    /** Whether forecast steps cover the whole time, without a gap. */
    private static boolean covered(List<ForecastStep> forecast, Instant from, Instant to) {
        var at = from;
        for (var step : forecast.stream().sorted(Comparator.comparing(ForecastStep::start)).toList()) {
            if (!step.start().isAfter(at) && step.end().isAfter(at)) {
                at = step.end();
            }
            if (!at.isBefore(to)) {
                return true;
            }
        }
        return false;
    }

    private static double solarKwh(List<Window> windows) {
        return windows.stream().mapToDouble(Window::solarKwh).sum();
    }

    /** The part of the battery that wall-side energy charges. */
    private static double percentOf(Case input, double wallKwh) {
        return wallKwh * input.system().charger().efficiency() / input.system().car().usableBatteryKwh() * 100;
    }

    /** The usable surplus over a time, from the forecast steps. */
    private static double surplusKwh(Case input, Instant from, Instant to) {
        double kwh = 0;
        for (var step : input.forecast()) {
            var start = Hours.latest(step.start(), from);
            var end = Hours.earliest(step.end(), to);
            if (end.isAfter(start)) {
                kwh += Charging.usableSurplusKw(step, input.system(), input.preferences()) * Hours.between(start, end);
            }
        }
        return kwh;
    }
}
