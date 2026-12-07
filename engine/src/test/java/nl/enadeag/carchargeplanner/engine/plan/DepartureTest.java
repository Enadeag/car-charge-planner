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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
            OneOffAwayPeriod... periods) {
        var away = new AwayTimes(List.of(), List.of(periods));
        var plan = new Planner(system, PREFERENCES, away)
                .planWithDepartures(forecast, new Percent(soc), now, List.of());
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
        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(FRI, 9), at(FRI, 10));
        // an hour at 32 A on one phase, with what little the sun gives at nine
        assertThat(window.amps()).isEqualTo(32);
        assertThat(advice.energyKwh()).isCloseTo(window.energyKwh(), within(1e-9));
        assertThat(window.importKwh()).isCloseTo(7.36 - window.solarKwh(), within(1e-9));
        double chargedPct = window.energyKwh() * 0.9 / 70 * 100;
        assertThat(advice.kmShort())
                .isCloseTo((advised.departure().requiredPct() - 40 - chargedPct) / DRIVE_PCT_PER_KM, within(1e-6));
    }

    @Test
    void aDepartureThatNeedsMoreThanAFullBatteryIsAdvisedTheKmItFallsShort() {
        var advised = advise(days(120, 120), 50, at(FRI, 7), drive(SAT, 9, 20, 400));

        var advice = advised.advice().orElseThrow();
        assertThat(advice.departure()).contains(advised.departure());
        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
        double requiredPct = 30 + 400 * DRIVE_PCT_PER_KM + DAILY_DRIVING_PCT;
        double levelPct = advised.departure().levelPct().value();
        assertThat(advice.kmShort()).isCloseTo((requiredPct - 100) / DRIVE_PCT_PER_KM, within(1e-6));
        assertThat(advice.deficitPct()).isCloseTo(requiredPct - levelPct, within(1e-9));
        assertThat(advice.endLevelPct()).isCloseTo(levelPct - (requiredPct - 30), within(1e-9));
        assertThat(advice.chargedEndLevelPct()).isCloseTo(100 - (requiredPct - 30), within(1e-6));
    }

    @Test
    void aDepartureTheCarIsAwayUntilGetsNoChargeAndIsAdvisedTheKmItFallsShort() {
        // away all day from now, so there is no time left to charge before it leaves; 1 % of the battery a km
        var car = Forecasts.withCar(new Car(23, 20, 0), Phases.ONE);
        var allDay = new OneOffAwayPeriod(at(FRI, 0), at(FRI, 10));

        var advised = advise(car, days(0), 50, at(FRI, 7), allDay, drive(FRI, 10, 20, 30));

        var advice = advised.advice().orElseThrow();
        assertThat(advice.window()).isEmpty();
        assertThat(advice.energyKwh()).isZero();
        assertThat(advice.kmShort()).isCloseTo(10, within(1e-9));
    }

    @ParameterizedTest
    @CsvSource({"69, false", "68.99, true"})
    void aDepartureWithinTheNoiseOfWhatItNeedsGetsNoAdvice(double soc, boolean advised) {
        // 1 % of the battery a km and no daily distance: 40 km need 70 %
        var car = Forecasts.withCar(new Car(23, 20, 0), Phases.ONE);

        var advice = advise(car, days(0, 0), soc, at(FRI, 7), drive(SAT, 9, 20, 40)).advice();

        assertThat(advice.flatMap(GridAdvice::departure).isPresent()).isEqualTo(advised);
    }

    @ParameterizedTest
    @CsvSource({"71, 0", "72, 2"})
    void aDepartureThatNeedsWithinTheNoiseOfMoreThanAFullBatteryIsNotShortOfKm(int km, double kmShort) {
        // 1 % of the battery a km and no daily distance: the minimum and 71 km need 101 %
        var car = Forecasts.withCar(new Car(23, 20, 0), Phases.ONE);

        var advice = advise(car, days(0, 0), 50, at(FRI, 7), drive(SAT, 9, 20, km)).advice().orElseThrow();

        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
        assertThat(advice.kmShort()).isCloseTo(kmShort, within(1e-6));
    }

    @Test
    void ofWindowsThatImportAsMuchTheLatestIsChosen() {
        // no sun, so every window imports all it charges: the one that starts last, done just by the deadline
        var car = Forecasts.withCar(new Car(23, 20, 0), Phases.ONE);

        var advice = advise(car, days(0, 0), 40, at(FRI, 7), drive(SAT, 9, 20, 20)).advice().orElseThrow();

        assertThat(advice.window()).hasValueSatisfying(window -> assertThat(List.of(window.start(), window.end()))
                .containsExactly(at(SAT, 7, 30), at(SAT, 8)));
    }

    @Test
    void aChargeDaysBeforeADepartureCoversTheDailyDistanceOfTheDaysInBetween() {
        // away all of Saturday without a distance, so the charge for Sunday's drive is on Friday; no day ends below
        // the minimum, so the advice is the departure's
        var away = OneOffAwayPeriod.allDay(SAT, Forecasts.TZ);

        var advised = advise(Forecasts.example(), days(0, 0, 0), 70, at(FRI, 7), away, drive(SUN, 9, 20, 40));

        var advice = advised.advice().orElseThrow();
        assertThat(advice.departure()).contains(advised.departure());
        // Friday from 07:00 and Saturday driven before it leaves
        double levelPct = 70 - 17.0 / 24 * DAILY_DRIVING_PCT - DAILY_DRIVING_PCT;
        assertThat(advised.departure().levelPct().value()).isCloseTo(levelPct, within(1e-9));
        double requiredPct = 30 + 40 * DRIVE_PCT_PER_KM + DAILY_DRIVING_PCT;
        assertThat(advised.departure().requiredPct()).isCloseTo(requiredPct, within(1e-9));
        assertThat(advice.window())
                .hasValueSatisfying(window -> assertThat(window.end()).isBeforeOrEqualTo(at(SAT, 0)));
        // 63.9 % for the departure and 22.0 % for Saturday's daily distance
        assertThat(advice.chargeLimitPct()).contains(new Percent(86));
        assertThat(advice.energyKwh()).isCloseTo((requiredPct - levelPct) / 100 * 70 / 0.9, within(1e-6));
        // back at the minimum after the drive
        assertThat(advice.chargedEndLevelPct()).isCloseTo(30, within(1e-6));
        assertThat(advice.kmShort()).isZero();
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

    @Test
    void theSunChargesAboveTheTargetOnlyAsFarAsTheDepartureNeeds() {
        // no daily distance, so 203 km need the minimum and 60.03 %
        var advised = advise(Forecasts.withCar(new Car(70, 18, 0), Phases.ONE), days(900, 900, 900), 75, at(FRI, 0),
                drive(SUN, 18, 22, 203));
        var saturday = advised.plan().days().get(1);

        assertThat(saturday.chargeToPct().value()).isCloseTo(90.03, within(1e-9));
        assertThat(saturday.levelAfterChargingPct().value()).isCloseTo(90.03, within(1e-9));
        assertThat(advised.departure().levelPct().value()).isCloseTo(90.03, within(1e-9));
    }
}
