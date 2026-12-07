package nl.enadeag.carchargeplanner.engine.plan;

import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.PREFERENCES;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.at;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.bellDays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A departure with a distance, planned and advised as a deadline for the grid advice (ADR 0012), on the example: a 70
 * kWh car using 18 kWh per 100 km and driving 600 km a week, a minimum of 30 % and a target of 80 %, charging hours
 * from 07:00 to 22:00.
 */
class DepartureTest {

    private static final LocalDate FRI = LocalDate.of(2026, 7, 3);
    private static final LocalDate SAT = FRI.plusDays(1);
    private static final LocalDate SUN = SAT.plusDays(1);
    /** A km of the drive, with the 15 % surcharge, as a share of the battery. */
    private static final double DRIVE_PCT_PER_KM = 18.0 / 100 * 1.15 / 70 * 100;
    /** The example's 600 km a week, as a share of its battery. */
    private static final double DAILY_DRIVING_PCT = 600.0 / 7 * 18 / 100 / 70 * 100;

    private record Advised(Plan plan, Optional<GridAdvice> advice) {

        Departure departure() {
            return plan.departures().get(0);
        }
    }

    private static Advised advise(List<ForecastStep> forecast, double soc, Instant now, OneOffAwayPeriod drive) {
        return advise(Forecasts.example(), forecast, soc, now, drive);
    }

    private static Advised advise(HomeSystem system, List<ForecastStep> forecast, double soc, Instant now,
            OneOffAwayPeriod drive) {
        var away = new AwayTimes(List.of(), List.of(drive));
        var plan = new Planner(system, PREFERENCES, away).planWithDepartures(forecast, new Percent(soc), now, List.of());
        return new Advised(plan, new GridAdvisor(system, PREFERENCES, away).advise(plan, forecast, now));
    }

    /** Bell-shaped days from Friday, given by their peak irradiance (W/m2). */
    private static List<ForecastStep> days(double... peaksWm2) {
        var peaks = new LinkedHashMap<LocalDate, Double>();
        for (int i = 0; i < peaksWm2.length; i++) {
            peaks.put(FRI.plusDays(i), peaksWm2[i]);
        }
        return bellDays(peaks);
    }

    private static OneOffAwayPeriod drive(LocalDate day, int fromHour, int toHour, int km) {
        return new OneOffAwayPeriod(at(day, fromHour), at(day, toHour)).withDistance(km);
    }

    @Test
    void aDepartureNeedsItsDriveWithTheSurchargeTheDailyDrivingOfItsDaysAndTheMinimum() {
        var advised = advise(days(900, 900), 60, at(FRI, 7), drive(SAT, 15, 22, 100));

        assertThat(advised.departure().drivePct()).isCloseTo(100 * DRIVE_PCT_PER_KM, within(1e-9));
        assertThat(advised.departure().requiredPct())
                .isCloseTo(30 + 100 * DRIVE_PCT_PER_KM + DAILY_DRIVING_PCT, within(1e-9));
    }

    @Test
    void aDepartureTheSunChargesForNeedsNoGridCharge() {
        var advised = advise(days(900, 900), 70, at(FRI, 7), drive(SAT, 15, 22, 40));

        assertThat(advised.departure().levelPct().value())
                .isGreaterThanOrEqualTo(advised.departure().requiredPct() - GridAdvisor.MIN_DEFICIT_PCT);
        assertThat(advised.advice()).isEmpty();
    }

    @Test
    void aDepartureTheSunDoesNotChargeForGetsAGridChargeDoneAnHourBeforeIt() {
        var advised = advise(days(120, 120), 50, at(FRI, 7), drive(SAT, 9, 20, 100));

        var advice = advised.advice().orElseThrow();
        assertThat(advice.departure()).contains(advised.departure());
        assertThat(advice.window()).hasValueSatisfying(window -> {
            assertThat(window.start()).isAfterOrEqualTo(at(FRI, 7));
            assertThat(window.end()).isBeforeOrEqualTo(at(SAT, 8));
        });
        assertThat(advice.kmShort()).isZero();
    }

    @Test
    void aDepartureTooSoonForAGridChargeByItsDeadlineGetsOneFromNowUntilItLeaves() {
        var advised = advise(days(120), 40, at(FRI, 9), drive(FRI, 10, 20, 100));

        var advice = advised.advice().orElseThrow();
        assertThat(advice.departure()).contains(advised.departure());
        assertThat(advice.window()).hasValueSatisfying(window -> assertThat(List.of(window.start(), window.end()))
                .containsExactly(at(FRI, 9), at(FRI, 10)));
    }

    @Test
    void aDepartureThatNeedsMoreThanAFullBatteryIsAdvisedTheKmItFallsShort() {
        var advised = advise(days(120, 120), 50, at(FRI, 7), drive(SAT, 9, 20, 400));

        var advice = advised.advice().orElseThrow();
        assertThat(advice.departure()).contains(advised.departure());
        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
        double overPct = 30 + 400 * DRIVE_PCT_PER_KM + DAILY_DRIVING_PCT - 100;
        assertThat(advice.kmShort()).isCloseTo(overPct / DRIVE_PCT_PER_KM, within(1e-6));
    }

    @Test
    void theSunChargesAboveTheTargetOnlyOnTheDepartureDayAndTheDayBefore() {
        // a car that drives only on the trip, so the level the sun reaches stays from one day to the next
        var advised = advise(Forecasts.withCar(new Car(70, 18, 0), Phases.ONE), days(900, 900, 900), 75, at(FRI, 0),
                drive(SUN, 18, 22, 300));
        var days = advised.plan().days();

        assertThat(days).extracting(DayPlan::date).containsExactly(FRI, SAT, SUN);
        assertThat(days.get(0).chargeToPct()).isEqualTo(new Percent(80));
        assertThat(days.get(0).levelAfterChargingPct().value()).isLessThanOrEqualTo(80);
        assertThat(days.get(1).chargeToPct()).isEqualTo(new Percent(100));
        assertThat(days.get(1).levelAfterChargingPct().value()).isGreaterThan(80);
        assertThat(days.get(2).chargeToPct()).isEqualTo(new Percent(100));
    }
}
