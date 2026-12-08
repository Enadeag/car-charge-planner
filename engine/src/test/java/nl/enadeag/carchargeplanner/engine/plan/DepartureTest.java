package nl.enadeag.carchargeplanner.engine.plan;

import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.PREFERENCES;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.at;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.bellDay;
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
import java.util.ArrayList;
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

    /** The owner's case of #624: Tuesday 8 December, with little sun. */
    private static final LocalDate TUE = LocalDate.of(2026, 12, 8);
    private static final LocalDate THU = TUE.plusDays(2);
    private static final LocalDate FRI_AFTER = THU.plusDays(1);
    /** 69 kWh, 17 kWh per 100 km and 40 km a week. */
    private static final HomeSystem OWNERS_CAR = Forecasts.withCar(new Car(69, 17, 5.714), Phases.ONE);

    private static List<ForecastStep> december() {
        var forecast = new ArrayList<ForecastStep>();
        for (int i = 0; i < 5; i++) {
            forecast.addAll(bellDay(TUE.plusDays(i), 60));
        }
        return forecast;
    }

    /** As {@link #advise(HomeSystem, List, double, Instant, OneOffAwayPeriod...)}, from a level entered then. */
    private static Advised adviseEntered(List<ForecastStep> forecast, double soc, Optional<Instant> entered,
            Instant now, OneOffAwayPeriod... periods) {
        var away = new AwayTimes(List.of(), List.of(periods));
        var plan = new Planner(OWNERS_CAR, PREFERENCES, away)
                .planWithDepartures(forecast, new Percent(soc), entered, now, List.of());
        return new Advised(plan, new GridAdvisor(OWNERS_CAR, PREFERENCES, away).advise(plan, forecast, now));
    }

    @Test
    void aRunOutAfterTheReturnIsNamedBeforeTheDepartureAndAdvisedOnceTheCarIsBack() {
        // 39 % entered on Tuesday morning, 400 km away on Thursday from 09:00 to 17:00, more than even a full battery
        // holds, so the car is back empty and Friday's daily distance runs it out; #558 leaves Friday to the advice
        // after the departure's (#624)
        var drive = drive(THU, 9, 17, 400);
        var entered = Optional.of(at(TUE, 11, 18));

        var before = adviseEntered(december(), 39, entered, at(TUE, 11, 20), drive);
        var departureAdvice = before.advice().orElseThrow();
        assertThat(departureAdvice.departure()).isPresent();
        assertThat(departureAdvice.shortAfterReturn()).contains(FRI_AFTER);

        // back home, no level entered since Tuesday's
        var back = adviseEntered(december(), 39, entered, at(THU, 17, 30), drive);
        assertThat(back.plan().days().get(0).startLevelPct()).isEqualTo(new Percent(0));
        var advice = back.advice().orElseThrow();
        assertThat(advice.day()).isEqualTo(FRI_AFTER);
        assertThat(advice.window()).hasValueSatisfying(window -> {
            assertThat(window.start()).isAfterOrEqualTo(at(THU, 17));
            assertThat(window.start()).isBefore(at(FRI_AFTER.plusDays(1), 0));
        });
    }

    @Test
    void whileTheCarIsAwayThePlanCountsTheDriveAndTheDailyDistanceSoFar() {
        // 100 km take 24.6 % of the battery; from Tuesday 11:18 the daily distance of Thursday up to 13:00 is counted
        var drive = drive(THU, 9, 17, 100);
        double dailyPct = 5.714 * 17 / 69;

        // Wednesday's away time has no distance, so it takes nothing
        var wednesday = new OneOffAwayPeriod(at(TUE.plusDays(1), 9), at(TUE.plusDays(1), 17));

        var away = adviseEntered(december(), 80, Optional.of(at(TUE, 11, 18)), at(THU, 13), wednesday, drive);

        double drivePct = 100 * 17.0 / 100 * 1.15 / 69 * 100;
        assertThat(away.plan().days().get(0).startLevelPct().value())
                .isCloseTo(80 - drivePct - 13.0 / 24 * dailyPct, within(1e-9));
        assertThat(away.plan().departures()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"12, 0", "17, 15"})
    void aDepartureThatLeftBeforeTheLevelWasEnteredIsInThatLevel(int hour, int minute) {
        // entered while the car is away, or once it is back
        var drive = drive(THU, 9, 17, 400);

        var back = adviseEntered(december(), 20, Optional.of(at(THU, hour, minute)), at(THU, 17, 30), drive);

        assertThat(back.plan().days().get(0).startLevelPct()).isEqualTo(new Percent(20));
    }

    /** A km of the owner's drive, with the surcharge, and the owner's daily distance, as shares of the battery. */
    private static final double OWNERS_KM_PCT = 17.0 / 100 * 1.15 / 69 * 100;
    private static final double OWNERS_DAILY_PCT = 5.714 * 17 / 69;

    @Test
    void theDrivesOfTwoDeparturesSinceTheLevelWasEnteredAddUp() {
        var wednesday = drive(TUE.plusDays(1), 9, 12, 50);
        var thursday = drive(THU, 9, 12, 50);

        var plan = adviseEntered(december(), 80, Optional.of(at(TUE, 11, 18)), at(THU, 13), wednesday, thursday)
                .plan();

        // all of Wednesday's daily distance and Thursday's up to 13:00
        assertThat(plan.days().get(0).startLevelPct().value())
                .isCloseTo(80 - 100 * OWNERS_KM_PCT - (1 + 13.0 / 24) * OWNERS_DAILY_PCT, within(1e-9));
    }

    @Test
    void aLevelEnteredWeeksAgoWithSeveralDrivesSinceStartsTheCarEmpty() {
        var drives = new OneOffAwayPeriod[] {drive(TUE.minusDays(18), 9, 17, 400), drive(TUE.minusDays(11), 9, 17, 400),
            drive(TUE.minusDays(4), 9, 17, 400)};

        var plan = adviseEntered(december(), 60, Optional.of(at(TUE.minusDays(21), 8)), at(TUE, 11, 20), drives)
                .plan();

        assertThat(plan.days().get(0).startLevelPct()).isEqualTo(new Percent(0));
    }

    @Test
    void aDriveOverSeveralDaysCountsTheDailyDistanceUpToNowAndThePlanTheRest() {
        // away from Wednesday 09:00 to Friday 17:00 with 300 km, now Thursday noon
        var drive = new OneOffAwayPeriod(at(TUE.plusDays(1), 9), at(FRI_AFTER, 17)).withDistance(300);

        var plan = adviseEntered(december(), 90, Optional.of(at(TUE, 11, 18)), at(THU, 12), drive).plan();

        double startPct = 90 - 300 * OWNERS_KM_PCT - 1.5 * OWNERS_DAILY_PCT;
        assertThat(plan.days().get(0).startLevelPct().value()).isCloseTo(startPct, within(1e-9));
        assertThat(plan.days().get(0).endLevelPct().value()).isCloseTo(startPct - 0.5 * OWNERS_DAILY_PCT,
                within(1e-9));
    }

    @Test
    void aDepartureAtThisVeryMomentCountsOnceAsLeft() {
        var drive = drive(THU, 9, 17, 100);

        var plan = adviseEntered(december(), 80, Optional.of(at(TUE, 11, 18)), at(THU, 9), drive).plan();

        assertThat(plan.departures()).isEmpty();
        assertThat(plan.days().get(0).startLevelPct().value())
                .isCloseTo(80 - 100 * OWNERS_KM_PCT - 9.0 / 24 * OWNERS_DAILY_PCT, within(1e-9));
    }

    @Test
    void theDailyDistanceOfTheSpringForwardDayCountsItsRealHours() {
        // Sunday 28 March 2027 has 23 hours: noon is 11 of them
        var sunday = LocalDate.of(2027, 3, 28);
        var forecast = new ArrayList<>(bellDay(sunday, 60));
        forecast.addAll(bellDay(sunday.plusDays(1), 60));

        var plan = adviseEntered(forecast, 80, Optional.of(at(sunday.minusDays(1), 12)), at(sunday, 12),
                drive(sunday, 9, 17, 100)).plan();

        assertThat(plan.days().get(0).startLevelPct().value())
                .isCloseTo(80 - 100 * OWNERS_KM_PCT - 11.0 / 23 * OWNERS_DAILY_PCT, within(1e-9));
    }

    @Test
    void whileTheCarIsAwayTheRunOutAfterTheReturnIsAdvisedFromTheReturn() {
        var drive = drive(THU, 9, 17, 400);

        var advice = adviseEntered(december(), 39, Optional.of(at(TUE, 11, 18)), at(THU, 13), drive).advice()
                .orElseThrow();

        assertThat(advice.day()).isEqualTo(FRI_AFTER);
        assertThat(advice.window()).hasValueSatisfying(window -> assertThat(window.start()).isAfterOrEqualTo(at(THU,
                17)));
    }

    @Test
    void anAssumedLevelIsTheLevelNowAlsoAfterADeparture() {
        var drive = drive(THU, 9, 17, 400);

        var back = adviseEntered(december(), 39, Optional.empty(), at(THU, 17, 30), drive);

        assertThat(back.plan().days().get(0).startLevelPct()).isEqualTo(new Percent(39));
        assertThat(back.advice()).isEmpty();
    }

    @Test
    void aDayAfterTheReturnIsNotNamedFromTheNextDeparturesDayOn() {
        // Friday's run-out belongs to Friday's own departure
        var advice = adviseEntered(december(), 39, Optional.of(at(TUE, 11, 18)), at(TUE, 11, 20),
                drive(THU, 9, 17, 400), drive(FRI_AFTER, 9, 17, 10)).advice().orElseThrow();

        assertThat(advice.day()).isEqualTo(THU);
        assertThat(advice.shortAfterReturn()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(value = {"0, 2026-07-05", "1000, none"}, nullValues = "none")
    void theFirstDayAfterTheReturnThatEndsBelowTheMinimumIsNamedAndOneTheSunSavesIsNot(double sundayPeakWm2,
            LocalDate named) {
        // 1 % of the battery a km and no daily distance: 120 km from 50 % bring the car back empty on Saturday, and
        // only Sunday's sun can lift it; without it Sunday and Monday both end below the minimum, and Sunday is named
        var car = Forecasts.withCar(new Car(23, 20, 0), Phases.ONE);

        var advice = advise(car, days(0, 0, sundayPeakWm2, 0), 50, at(FRI, 7), drive(SAT, 9, 17, 120)).advice()
                .orElseThrow();

        assertThat(advice.shortAfterReturn()).isEqualTo(Optional.ofNullable(named));
    }

    @Test
    void noDayIsNamedAfterTheReturnWhenTheDeparturesChargeKeepsTheCarAboveTheMinimum() {
        // no daily distance: the charge brings the car back at the minimum, where it stays on Sunday
        var car = Forecasts.withCar(new Car(70, 18, 0), Phases.ONE);

        var advice = advise(car, days(0, 0, 0), 50, at(FRI, 7), drive(SAT, 9, 20, 100)).advice().orElseThrow();

        assertThat(advice.departure()).isPresent();
        assertThat(advice.shortAfterReturn()).isEmpty();
    }
}
