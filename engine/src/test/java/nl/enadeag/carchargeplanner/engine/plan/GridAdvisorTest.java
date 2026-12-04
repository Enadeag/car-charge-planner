package nl.enadeag.carchargeplanner.engine.plan;

import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.NIGHT_CHARGING;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.PREFERENCES;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.TZ;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.WEEKLY_AWAY;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.at;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.bellDays;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.hourly;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.away.WeeklyAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.Charger;
import nl.enadeag.carchargeplanner.engine.config.ChargingHours;
import nl.enadeag.carchargeplanner.engine.config.Coordinates;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.House;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.config.PlanningFixtures;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class GridAdvisorTest {

    private static final LocalDate FRI = LocalDate.of(2026, 7, 3);
    private static final LocalDate SAT = FRI.plusDays(1);
    private static final Offset<Double> CLOSE = within(1e-6);
    /** The example's 600 km a week, as a share of its 70 kWh battery. */
    private static final double DAILY_DRIVING_PCT = 600.0 / 7 * 18 / 100 / 70 * 100;

    private record Advised(List<DayPlan> days, GridAdvice advice) {

        Window window() {
            return advice.window().orElseThrow();
        }
    }

    private static Advised advise(HomeSystem system, PlanningPreferences preferences, List<ForecastStep> forecast,
            double soc, Instant now, AwayTimes away) {
        var days = new Planner(system, preferences, away).plan(forecast, new Percent(soc), now, List.of());
        var advice = new GridAdvisor(system, preferences, away).advise(days, forecast, now).orElse(null);
        return new Advised(days, advice);
    }

    private static Advised advise(HomeSystem system, List<ForecastStep> forecast, double soc, Instant now,
            AwayTimes away) {
        return advise(system, PREFERENCES, forecast, soc, now, away);
    }

    /** With charging hours from 20:00 to 06:00, so a grid charge may start in the night. */
    private static Advised adviseAtNight(HomeSystem system, List<ForecastStep> forecast, double soc, Instant now,
            AwayTimes away) {
        return advise(system, NIGHT_CHARGING, forecast, soc, now, away);
    }

    private static Advised advise(HomeSystem system, List<ForecastStep> forecast, double soc, Instant now) {
        return advise(system, forecast, soc, now, WEEKLY_AWAY);
    }

    /** The example's weekly away period, and this one entered by hand. */
    private static Advised adviseAway(List<ForecastStep> forecast, double soc, Instant now, OneOffAwayPeriod oneOff) {
        var away = new AwayTimes(WEEKLY_AWAY.weekly(), List.of(oneOff), List.of());
        return advise(Forecasts.example(), forecast, soc, now, away);
    }

    private static Advised advise(List<ForecastStep> forecast, double soc, Instant now) {
        return advise(Forecasts.example(), forecast, soc, now);
    }

    /** Bell-shaped days from Friday, given by their peak irradiance (W/m2). */
    private static List<ForecastStep> days(double... peaksWm2) {
        var peaks = new LinkedHashMap<LocalDate, Double>();
        for (int i = 0; i < peaksWm2.length; i++) {
            peaks.put(FRI.plusDays(i), peaksWm2[i]);
        }
        return bellDays(peaks);
    }

    /** Dull days from Friday: too little sun for a charge window. */
    private static List<ForecastStep> dull(int count) {
        var peaks = new double[count];
        Arrays.fill(peaks, 120);
        return days(peaks);
    }

    private static Instant fridayAt(int hour) {
        return at(FRI, hour);
    }

    @Test
    void noAdviceWhenTheSunKeepsTheCarAboveTheMinimum() {
        assertThat(advise(days(900, 900), 60, fridayAt(7)).advice()).isNull();
    }

    @Test
    void noAdviceOnADullDayWithAComfortableBattery() {
        assertThat(advise(dull(1), 70, fridayAt(7)).advice()).isNull();
    }

    @Test
    void aDipBeforeTheNextSunnyDayGivesAdvice() {
        // 50 km a day: Sunday's sun brings more than its driving takes, so only Saturday ends under the minimum
        var advised = adviseDriving(50, days(120, 120, 900), 50, fridayAt(7), AwayTimes.NONE);
        // today loses 17 of its 24 hours of driving, tomorrow a whole day's
        double today = 50 - pctOf(50) * 17 / 24;
        double tomorrow = today - pctOf(50);
        assertThat(advised.days().get(0).endLevelPct().value()).isCloseTo(today, CLOSE);
        assertThat(advised.days().get(2).endLevelPct().value()).isGreaterThan(30);
        assertThat(advised.advice().day()).isEqualTo(SAT);
        assertThat(advised.advice().endLevelPct()).isCloseTo(tomorrow, CLOSE);
        assertThat(advised.advice().deficitPct()).isCloseTo(30 - tomorrow, CLOSE);
    }

    @Test
    void theAdvisedEnergyMatchesTheDeficit() {
        var advice = advise(dull(3), 35, fridayAt(7)).advice();
        assertThat(advice.energyKwh()).isCloseTo(advice.deficitPct() / 100 * 70 / 0.9, within(1e-9));
        var window = advice.window().orElseThrow();
        assertThat(window.solarKwh() + window.importKwh()).isCloseTo(advice.energyKwh(), CLOSE);
    }

    @Test
    void theTrueShortfallIsKeptWhenTheDrivingNeedsMoreThanTheBattery() {
        var advice = advise(dull(1), 5, fridayAt(0)).advice();
        assertThat(advice.endLevelPct()).isCloseTo(5 - DAILY_DRIVING_PCT, CLOSE);
        assertThat(advice.deficitPct()).isCloseTo(30 - (5 - DAILY_DRIVING_PCT), CLOSE);
    }

    @Test
    void withoutSunTheLowestCurrentFromTheStartOfTheChargingHours() {
        var advised = advise(days(0), 35, fridayAt(0));
        var window = advised.window();
        // 13.25 kWh at 1.38 kW: 9 h 36 min from 07:00, rounded up to 16:40
        assertThat(window.amps()).isEqualTo(6);
        assertThat(window.start()).isEqualTo(fridayAt(7));
        assertThat(window.end()).isEqualTo(at(FRI, 16, 40));
        assertThat(window.solarKwh()).isZero();
        assertThat(window.importKwh()).isCloseTo(advised.advice().energyKwh(), CLOSE);
    }

    @Test
    void thePlacementPrefersTheHoursWithLeftoverSun() {
        // the 7 A solar window from 10:00 to 14:00 leaves some afternoon sun; 16.95 kWh needs 9 h 13 min at 8 A,
        // and no lower current fits a stretch the car is free, so it starts as the solar window ends
        var window = advise(days(650), 22, fridayAt(0)).window();
        assertThat(window.start()).isEqualTo(fridayAt(14));
        assertThat(window.end()).isEqualTo(at(FRI, 23, 15));
        assertThat(window.amps()).isEqualTo(8);
        assertThat(window.solarKwh()).isCloseTo(2.540625, within(1e-6));
        assertThat(window.importKwh()).isCloseTo(14.410234, within(1e-6));
    }

    @Test
    void theWindowsEnergyIsItsPowerTimesItsLength() {
        var advice = advise(dull(3), 35, fridayAt(7)).advice();
        var window = advice.window().orElseThrow();
        double hours = Hours.between(window.start(), window.end());
        // the end is rounded up to five minutes
        assertThat(window.powerKw() * hours).isCloseTo(advice.energyKwh(), within(window.powerKw() * 5 / 60 + 1e-6));
    }

    @Test
    void theWindowStaysClearOfThePlannedSolarWindows() {
        // a sunny day that cannot make up for a very low battery
        var advised = advise(days(900), 8, fridayAt(0));
        assertThat(advised.days().get(0).windows()).extracting(Window::start, Window::end, Window::amps)
                .containsExactly(tuple(fridayAt(9), fridayAt(15), 9));
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(15), at(FRI, 23, 45));
        for (var day : advised.days()) {
            for (var solar : day.windows()) {
                assertThat(!window.end().isAfter(solar.start()) || !window.start().isBefore(solar.end()))
                        .as("%s overlaps %s", window, solar).isTrue();
            }
        }
    }

    @Test
    void theWindowNeverOverlapsAnAwayPeriod() {
        var away = OneOffAwayPeriod.on(FRI, LocalTime.of(0, 0), LocalTime.of(20, 0), TZ);
        var window = adviseAway(dull(2), 30, fridayAt(0), away).window();
        assertThat(!window.end().isAfter(away.start()) || !window.start().isBefore(away.end()))
                .as("%s overlaps %s", window, away).isTrue();
    }

    @Test
    void theWindowFallsBackToAnEarlierDayWhenTheDipDayHasNoTimeAtHome() {
        var away = OneOffAwayPeriod.allDay(SAT, TZ);
        // Friday ends at 33 %, Saturday at 10.9 %: 14.84 kWh, which the car can take only on Friday, from 07:00
        var advice = adviseAway(dull(2), 55, fridayAt(0), away).advice();
        assertThat(advice.day()).isEqualTo(SAT);
        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(7), at(FRI, 17, 50));
        assertThat(window.amps()).isEqualTo(6);
        // before Friday's driving, from the 55 % it starts at
        assertThat(advice.chargeLimitPct()).contains(new Percent(Math.ceil(55 + advice.deficitPct())));
    }

    @Test
    void noWindowWhenTheCarIsAwayEveryDay() {
        var away = new OneOffAwayPeriod(fridayAt(0), at(LocalDate.of(2026, 7, 10), 0));
        var advice = adviseAway(dull(2), 20, fridayAt(0), away).advice();
        assertThat(advice.day()).isEqualTo(FRI);
        assertThat(advice.energyKwh()).isCloseTo((30 - (20 - DAILY_DRIVING_PCT)) / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.window()).isEmpty();
    }

    @Test
    void lateInTheEveningTodayOnlyLosesTheRestOfTheDaysDriving() {
        var advised = advise(dull(1), 33, fridayAt(22));
        assertThat(advised.advice()).isNull(); // 2 hours of the day left: about 1.8 % of the battery, still above 30 %
        assertThat(advised.days().get(0).drivingPct()).isCloseTo(DAILY_DRIVING_PCT * 2 / 24, CLOSE);
    }

    @Test
    void adviceAcrossTheSpringForwardSwitchLastsTheRealHoursNeeded() {
        var saturday = LocalDate.of(2026, 3, 28);
        var sunday = LocalDate.of(2026, 3, 29); // 23 hours
        var forecast = new ArrayList<>(hourly(saturday, Map.of()));
        forecast.addAll(hourly(sunday, Map.of()));
        var advice = adviseAtNight(Forecasts.golden(), forecast, 57, at(saturday, 0), WEEKLY_AWAY).advice();
        // 57 % - 18 % - 18 % = 21 % on Sunday: 9 % of 70 kWh / 0.9 = 7 kWh
        assertThat(advice.day()).isEqualTo(sunday);
        assertThat(advice.endLevelPct()).isCloseTo(21, CLOSE);
        assertThat(advice.deficitPct()).isCloseTo(9, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo(7, CLOSE);
        // no sun: the lowest current from the earliest free slot; 7 / 1.38 = 5.07 real hours, so 06:05 summer time
        var window = advice.window().orElseThrow();
        assertThat(window.start()).isEqualTo(at(sunday, 0));
        assertThat(window.end()).isEqualTo(at(sunday, 6, 5));
        assertThat(window.amps()).isEqualTo(6);
        assertThat(window.powerKw()).isEqualTo(1.38);
        assertThat(window.solarKwh()).isZero();
        assertThat(window.importKwh()).isCloseTo(7, CLOSE);
        assertThat(Hours.between(window.start(), window.end())).isCloseTo(61.0 / 12, CLOSE);
    }

    @Test
    void goldenAdviceTopsUpADayTheSunCannotFill() {
        // 4.4 kW leaves 3.23 kW (a 14 A window); 1.6 kW leaves 0.85 kW, below the 6 A minimum but it offsets grid draw
        var forecast = hourly(FRI, Map.of(10, 4.4, 11, 4.4, 12, 1.6, 13, 1.6, 14, 1.6, 15, 1.6));
        var advised = advise(Forecasts.golden(), forecast, 38, fridayAt(0));
        assertThat(advised.days().get(0).windows())
                .extracting(Window::start, Window::end, Window::amps)
                .containsExactly(tuple(fridayAt(10), fridayAt(12), 14));
        // 6.44 kWh * 0.9 / 70 kWh = 8.28 %: 38 + 8.28 - 18 = 28.28 %, 1.72 % short: 1.204 kWh / 0.9
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(FRI);
        assertThat(advice.endLevelPct()).isCloseTo(28.28, CLOSE);
        assertThat(advice.deficitPct()).isCloseTo(1.72, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo(1.204 / 0.9, CLOSE);
        // 6 A right after the solar window, in the leftover sun: 1.3378 / 1.38 h = 58.2 min, rounded up to 13:00
        var window = advice.window().orElseThrow();
        assertThat(window.start()).isEqualTo(fridayAt(12));
        assertThat(window.end()).isEqualTo(fridayAt(13));
        assertThat(window.amps()).isEqualTo(6);
        assertThat(window.powerKw()).isEqualTo(1.38);
        double hours = 1.204 / 0.9 / 1.38;
        assertThat(window.solarKwh()).isCloseTo(0.85 * hours, CLOSE);
        assertThat(window.importKwh()).isCloseTo(0.53 * hours, CLOSE);
        // after the solar window's 8.28 %: 38 % + 8.28 % + 1.72 %
        assertThat(advice.chargeLimitPct()).contains(new Percent(48));
    }

    @Test
    void aTinyShortfallIsNotWorthAWarning() {
        // the first day ends about 0.5 points under the minimum
        double soc = PREFERENCES.minimumPct().value() - 0.5 + DAILY_DRIVING_PCT;
        var advised = advise(dull(1), soc, fridayAt(0));
        assertThat(PREFERENCES.minimumPct().value() - advised.days().get(0).endLevelPct().value())
                .isCloseTo(0.5, CLOSE);
        assertThat(advised.advice()).isNull();
    }

    @Test
    void adviceOnThe25HourFallBackDay() {
        var day = LocalDate.of(2026, 10, 25);
        var advice = advise(bellDays(Map.of(day, 100.0, day.plusDays(1), 100.0)), 12, at(day, 0)).advice();
        var window = advice.window().orElseThrow();
        assertThat(window.end()).isAfter(window.start());
        double hours = Hours.between(window.start(), window.end());
        assertThat(window.powerKw() * hours).isCloseTo(advice.energyKwh(), within(window.powerKw() * 5 / 60 + 1e-6));
    }

    @Test
    void aGridChargeAcrossTheRepeatedHourEndsInWinterTime() {
        var day = LocalDate.of(2026, 10, 25);
        // 3 h 25 min at 6 A (1.38 kW) from 00:00 summer time (22:00 UTC) ends at 02:25 winter time (01:25 UTC)
        double soc = 30 + 18 - 1.38 * 41 / 12 * 0.9 / 70 * 100;
        var window = adviseAtNight(Forecasts.golden(), hourly(day, Map.of()), soc, at(day, 0), WEEKLY_AWAY).window();
        assertThat(window.start()).isEqualTo(Instant.parse("2026-10-24T22:00:00Z"));
        assertThat(window.end()).isEqualTo(Instant.parse("2026-10-25T01:25:00Z"));
        assertThat(window.amps()).isEqualTo(6);
    }

    @ParameterizedTest
    @EnumSource(Phases.class)
    void theGridChargeUsesThePowerOfTheChargersPhases(Phases phases) {
        var system = Forecasts.exampleOnPhases(phases);
        var charger = system.charger();
        var window = advise(system, dull(1), 35, fridayAt(7)).window();
        // 8.25 kWh at 6 A: 6 hours on one phase (1.38 kW), 2 on three (4.14 kW)
        assertThat(window.amps()).isEqualTo(charger.minAmps());
        assertThat(window.powerKw()).isCloseTo(1.38 * phases.count(), CLOSE);
        assertThat(window.start()).isEqualTo(fridayAt(7));
        assertThat(window.end()).isEqualTo(fridayAt(phases == Phases.ONE ? 13 : 9));
    }

    @Test
    void theGridChargeGoesOnAnEarlierDayWhenTheDipDayHasNoRoom() {
        // the forecast ends at 01:00 on Saturday: one free hour, too short for the 14.8 kWh Saturday falls short
        var forecast = new ArrayList<>(dull(1));
        forecast.add(new ForecastStep(at(SAT, 0), at(SAT, 1), 0));
        var advice = advise(forecast, 55, fridayAt(0)).advice();
        assertThat(advice.day()).isEqualTo(SAT);
        assertThat(advice.window().orElseThrow().start().atZone(TZ).toLocalDate()).isEqualTo(FRI);
    }

    @Test
    void aChargeTheRestOfTheDayCannotHoldIsTheMostThatFitsWhereTheForecastEnds() {
        // At 22:00 Friday ends 26.8 points short: 20.9 kWh, 2.8 hours at the full 32 A. Only two hours of Friday are
        // left, and the forecast ends at midnight, so the window takes what those two hours hold
        var advice = advise(dull(1), 5, fridayAt(22)).advice();
        assertThat(advice.day()).isEqualTo(FRI);
        assertThat(advice.energyKwh()).isCloseTo(Charging.powerKw(32, Forecasts.example().charger()) * 2, CLOSE);
        assertThat(advice.leavesShort()).isTrue();
        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(SAT, 0));
    }

    @Test
    void aDayThatEndsExactlyOnePointBelowTheMinimumGivesNoAdvice() {
        // 47 % - 18 % = 29 %: just not more than the one point of noise under 30 %
        var advised = advise(Forecasts.golden(), hourly(FRI, Map.of()), 47, fridayAt(0));
        assertThat(advised.days().get(0).endLevelPct().value()).isEqualTo(29.0);
        assertThat(advised.advice()).isNull();
    }

    @Test
    void theChargersMaximumCurrentIsTriedWhenNothingLessFits() {
        // 14.5 kWh in the two hours left: 32 A (7.36 kW) takes 1.97 hours, 31 A (7.13 kW) 2.03
        double soc = 30 - 14.5 * 0.9 / 70 * 100 + 18.0 * 2 / 24;
        var advice = advise(Forecasts.golden(), hourly(FRI, Map.of()), soc, fridayAt(22)).advice();
        assertThat(advice.energyKwh()).isCloseTo(14.5, CLOSE);
        var window = advice.window().orElseThrow();
        assertThat(window.amps()).isEqualTo(32);
        assertThat(window.start()).isEqualTo(fridayAt(22));
        assertThat(window.end()).isEqualTo(at(SAT, 0));
    }

    @Test
    void anEnergyOfWholeQuartersFitsTheLastFreeHourOfTheDay() {
        // 1.38 kWh: exactly one hour at 6 A, and the car is home only from 23:00
        var away = new AwayTimes(List.of(), List.of(new OneOffAwayPeriod(fridayAt(0), fridayAt(23))), List.of());
        double soc = 48 - 1.38 * 0.9 / 70 * 100;
        var advice = adviseAtNight(Forecasts.golden(), hourly(FRI, Map.of()), soc, fridayAt(0), away).advice();
        assertThat(advice.energyKwh()).isCloseTo(1.38, CLOSE);
        var window = advice.window().orElseThrow();
        assertThat(window.amps()).isEqualTo(6);
        assertThat(window.start()).isEqualTo(fridayAt(23));
        assertThat(window.end()).isEqualTo(at(SAT, 0));
        assertThat(window.importKwh()).isCloseTo(1.38, CLOSE);
    }

    @ParameterizedTest
    @CsvSource({"8", "10"})
    void aRunOutWithoutAWindowIsAdvisedTheRoomTheSunLeaves(int nowHour) {
        // 100 kWh at 90 %: Friday starts at 50 % and the sun adds 7.36 kWh (6.624 %) from 09:00 to 10:00, so before
        // it as after it the battery takes 43.376 %; the forecast ends now, too soon for a window, and 108 % of
        // driving run it out
        var system = Forecasts.withCar(new Car(100, 18, 600), Phases.ONE);
        var sun = new Window(at(FRI, 9), at(FRI, 10), 32, 7.36, 7.36, 0);
        var forecast = hourly(FRI, Map.of()).stream().filter(step -> step.start().isBefore(at(FRI, nowHour)))
                .toList();
        var friday = new DayPlan(FRI, new Percent(50), List.of(), List.of(sun), new Percent(56.624),
                new Percent(80), new Percent(0), 108, 51.376, forecast);

        var advice = new GridAdvisor(system, PREFERENCES, AwayTimes.NONE).advise(List.of(friday), forecast,
                at(FRI, nowHour)).orElseThrow();

        assertThat(advice.window()).isEmpty();
        assertThat(advice.energyKwh()).isCloseTo(43.376 / 0.9, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(-8, CLOSE);
    }

    @Test
    void aRunOutIsAdvisedTheMostTheFreeTimeAfterTheSunCanDeliver() {
        // as above, with the forecast up to noon and the car charging from 07:00: the battery takes 43.376 %, more
        // than any free time holds; the two hours before the sun are left to it, and the two after it at 32 A deliver
        // 14.72 kWh (13.248 %)
        var system = Forecasts.withCar(new Car(100, 18, 600), Phases.ONE);
        var sun = new Window(at(FRI, 9), at(FRI, 10), 32, 7.36, 7.36, 0);
        var forecast = hourly(FRI, Map.of()).stream().filter(step -> step.start().isBefore(at(FRI, 12))).toList();
        var friday = new DayPlan(FRI, new Percent(50), List.of(), List.of(sun), new Percent(56.624),
                new Percent(80), new Percent(0), 108, 51.376, forecast);

        var advice = new GridAdvisor(system, PREFERENCES, AwayTimes.NONE).advise(List.of(friday), forecast,
                at(FRI, 7)).orElseThrow();

        assertThat(advice.energyKwh()).isCloseTo(14.72, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(-51.376 + 13.248, CLOSE);
        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(FRI, 10), at(FRI, 12));
        assertThat(window.amps()).isEqualTo(32);
    }

    @Test
    void aRunOutIsAdvisedOnTheDayWhoseWindowBringsTheMost() {
        // Friday runs out 58 points, and its forecast ends at 08:00: its hour at 32 A brings 6.624 %. Thursday,
        // which ends at 50 % above the minimum, has the evening after its driving for 50 %, more than the 40 % its
        // 60 % start leaves before it
        var system = Forecasts.withCar(new Car(100, 18, 600), Phases.ONE);
        var thursday = FRI.minusDays(1);
        var forecast = new ArrayList<>(hourly(thursday, Map.of()));
        forecast.addAll(hourly(FRI, Map.of()).stream().filter(step -> step.start().isBefore(at(FRI, 8))).toList());
        var days = List.of(
                new DayPlan(thursday, new Percent(60), List.of(), List.of(), new Percent(60), new Percent(80),
                        new Percent(50), 10, 0, hourly(thursday, Map.of())),
                new DayPlan(FRI, new Percent(50), List.of(), List.of(), new Percent(50), new Percent(80),
                        new Percent(0), 108, 58, forecast));

        var advice = new GridAdvisor(system, PREFERENCES, AwayTimes.NONE).advise(days, forecast, at(thursday, 0))
                .orElseThrow();

        assertThat(advice.day()).isEqualTo(FRI);
        assertThat(advice.energyKwh()).isCloseTo(50 / 0.9, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(-8, CLOSE);
        assertThat(advice.window().orElseThrow().start().atZone(TZ).toLocalDate()).isEqualTo(thursday);
        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
    }

    @Test
    void aRunOutIsAdvisedOnTheLatestOfTheDaysWhoseWindowsBringAsMuch() {
        // Thursday stays at 50 % and Friday starts there and runs out: each day has room for 50 %
        var system = Forecasts.withCar(new Car(100, 18, 600), Phases.ONE);
        var thursday = FRI.minusDays(1);
        var forecast = new ArrayList<>(hourly(thursday, Map.of()));
        forecast.addAll(hourly(FRI, Map.of()));
        var days = List.of(
                new DayPlan(thursday, new Percent(50), List.of(), List.of(), new Percent(50), new Percent(80),
                        new Percent(50), 0, 0, hourly(thursday, Map.of())),
                new DayPlan(FRI, new Percent(50), List.of(), List.of(), new Percent(50), new Percent(80),
                        new Percent(0), 108, 58, hourly(FRI, Map.of())));

        var advice = new GridAdvisor(system, PREFERENCES, AwayTimes.NONE).advise(days, forecast, at(thursday, 0))
                .orElseThrow();

        assertThat(advice.energyKwh()).isCloseTo(50 / 0.9, CLOSE);
        assertThat(advice.window().orElseThrow().start().atZone(TZ).toLocalDate()).isEqualTo(FRI);
    }

    @Test
    void aRunOutWithoutAWindowIsAdvisedARoomOfExactlyAPoint() {
        var system = Forecasts.withCar(new Car(100, 18, 600), Phases.ONE);
        var forecast = hourly(FRI, Map.of()).stream().filter(step -> step.start().isBefore(at(FRI, 8))).toList();
        var friday = new DayPlan(FRI, new Percent(99), List.of(), List.of(), new Percent(99), new Percent(80),
                new Percent(0), 108, 9, forecast);

        var advice = new GridAdvisor(system, PREFERENCES, AwayTimes.NONE).advise(List.of(friday), forecast,
                at(FRI, 8)).orElseThrow();

        assertThat(advice.window()).isEmpty();
        assertThat(advice.energyKwh()).isCloseTo(1 / 0.9, CLOSE);
    }

    @Test
    void aRunOutIsAdvisedTheMostTheFreeTimeFromMidnightCanDeliver() {
        // charging hours from 20:00 to 06:00 and the forecast up to 01:00: the hour from midnight at 32 A
        var system = Forecasts.withCar(new Car(100, 18, 600), Phases.ONE);
        var forecast = hourly(FRI, Map.of()).stream().filter(step -> step.start().isBefore(at(FRI, 1))).toList();
        var friday = new DayPlan(FRI, new Percent(50), List.of(), List.of(), new Percent(50), new Percent(80),
                new Percent(0), 108, 58, forecast);

        var advice = new GridAdvisor(system, NIGHT_CHARGING, AwayTimes.NONE).advise(List.of(friday), forecast,
                at(FRI, 0)).orElseThrow();

        assertThat(advice.energyKwh()).isCloseTo(7.36, CLOSE);
        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(FRI, 0), at(FRI, 1));
    }

    /** The example's home with a car that drives this far every day, without away times. */
    private static Advised adviseDriving(double kmPerDay, List<ForecastStep> forecast, double soc, Instant now,
            AwayTimes away) {
        return advise(Forecasts.withCar(new Car(70, 18, kmPerDay), Phases.ONE), forecast, soc, now, away);
    }

    private static double pctOf(double kmPerDay) {
        return kmPerDay * 18 / 70;
    }

    @Test
    void aDipFromTheDaysOwnDrivingIsChargedInTheEveningAfterIt() {
        // 400 km a day takes 102.9 points; from 07:00 a full battery ends Friday at 27.1 %: 2.22 kWh, which the full
        // battery cannot take before the driving
        var advised = adviseDriving(400, dull(1), 100, fridayAt(7), AwayTimes.NONE);
        double friday = 100 - pctOf(400) * 17 / 24;
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(FRI);
        assertThat(advice.endLevelPct()).isCloseTo(friday, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo((30 - friday) / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(30, CLOSE);
        // as late as the charging hours let it start: 2.22 kWh at 6 A from 22:00 takes 1 h 37 min
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(FRI, 23, 40));
        assertThat(window.amps()).isEqualTo(6);
        assertThat(advice.chargeLimitPct()).contains(new Percent(30));
    }

    @Test
    void aChargeAfterTheDrivingWaitsForTheEveningOnASunnyDay() {
        // the afternoon sun would take less from the grid, but the charge must come after the day's driving
        var advised = adviseDriving(400, days(500), 100, fridayAt(7), AwayTimes.NONE);
        assertThat(advised.days().get(0).windows()).isEmpty();
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(FRI, 23, 40));
        assertThat(window.solarKwh()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aRunOutOnADayAwayIsChargedTheEveningBeforeAfterItsDriving(boolean allDay) {
        // 250 km a day takes 64.3 points: Friday ends at 54.5 %, Saturday runs out 9.8 points; Friday's evening,
        // after its driving, has room for the 39.8 points Saturday needs, a full battery at 07:00 has none
        var away = new AwayTimes(List.of(), List.of(allDay ? OneOffAwayPeriod.allDay(SAT, TZ)
                : OneOffAwayPeriod.on(SAT, LocalTime.of(6, 0), LocalTime.of(22, 0), TZ)), List.of());
        var advised = adviseDriving(250, dull(3), 100, fridayAt(7), away);
        double friday = 100 - pctOf(250) * 17 / 24;
        double shortPct = pctOf(250) - friday;
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(SAT);
        assertThat(advice.deficitPct()).isCloseTo(30 + shortPct, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo((30 + shortPct) / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.leavesShort()).isFalse();
        // 30.97 kWh at 32 A takes 4 h 13 min, so 19:45 is the latest start that ends by midnight
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(FRI, 19, 45), at(SAT, 0));
        assertThat(window.amps()).isEqualTo(32);
        assertThat(advice.chargeLimitPct()).contains(new Percent(95));
    }

    @Test
    void noWindowAsksToChargeABatteryThatIsFullAtItsStart() {
        int windows = 0;
        for (double soc : new double[] {100, 85, 60}) {
            for (double km : new double[] {150, 250, 330, 400}) {
                var advised = adviseDriving(km, days(120, 120, 500), soc, fridayAt(7), AwayTimes.NONE);
                if (advised.advice() == null || advised.advice().window().isEmpty()) {
                    continue;
                }
                windows++;
                var window = advised.window();
                var day = advised.days().stream()
                        .filter(planned -> planned.date().equals(window.start().atZone(TZ).toLocalDate()))
                        .findFirst().orElseThrow();
                double chargePct = window.energyKwh() * 0.9 / 70 * 100;
                double limitPct = advised.advice().chargeLimitPct().orElseThrow().value();
                // the limit is the level the window starts from plus its charge, rounded up: the level before the
                // day's driving, or after it
                double before = day.startLevelPct().value() + day.windows().stream()
                        .filter(solar -> !solar.end().isAfter(window.start()))
                        .mapToDouble(solar -> solar.solarKwh() * 0.9 / 70 * 100).sum();
                double after = day.endLevelPct().value();
                double fromPct = Math.abs(limitPct - Math.ceil(before + chargePct - 1e-6)) < 1e-9 ? before : after;
                assertThat(Math.ceil(fromPct + chargePct - 1e-6)).as("soc %s, %s km", soc, km).isEqualTo(limitPct);
                assertThat(fromPct).as("soc %s, %s km", soc, km).isLessThanOrEqualTo(100 - chargePct + 1e-9);
            }
        }
        assertThat(windows).isGreaterThanOrEqualTo(6);
    }

    @ParameterizedTest
    @CsvSource({"1.1, true", "0.9, false"})
    void aDipJustOverOnePointFromTheDaysDrivingGetsAnEveningWindow(double dipPct, boolean advised) {
        // the distance that ends Friday this far under the minimum from a full battery at 07:00
        double km = (100 - (30 - dipPct)) * 24 / 17 * 70 / 18;
        var result = adviseDriving(km, dull(1), 100, fridayAt(7), AwayTimes.NONE);
        assertThat(result.advice() != null).isEqualTo(advised);
        if (advised) {
            assertThat(result.advice().deficitPct()).isCloseTo(dipPct, CLOSE);
            assertThat(result.window().start()).isEqualTo(fridayAt(22));
            assertThat(result.advice().chargeLimitPct()).contains(new Percent(30));
        }
    }

    @Test
    void anEveningWindowOnTheSpringForwardDayLastsTheRealHoursNeeded() {
        // a 23-hour Sunday: from a full battery at 07:00 the day ends 400 km of driving short of the minimum
        var sunday = LocalDate.of(2026, 3, 29);
        var forecast = hourly(sunday, Map.of());
        var advised = adviseDriving(400, forecast, 100, at(sunday, 7), AwayTimes.NONE);
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(sunday);
        var window = advised.window();
        assertThat(window.start()).isEqualTo(at(sunday, 22));
        assertThat(window.end()).isBefore(at(sunday.plusDays(1), 0));
        double hours = Hours.between(window.start(), window.end());
        assertThat(window.powerKw() * hours).isCloseTo(advice.energyKwh(), within(window.powerKw() * 5 / 60 + 1e-6));
        assertThat(advice.chargeLimitPct()).contains(
                new Percent(Math.ceil(advised.days().get(0).endLevelPct().value() + advice.deficitPct() - 1e-6)));
    }

    @Test
    void anEveningChargeThatDoesNotFitBeforeMidnightIsTheMostThatFitsWhereTheForecastEnds() {
        // 500 km a day ends Friday at 8.9 %, 21.1 points short: 16.4 kWh; the car is home from 22:00, and the two hours
        // to midnight at 32 A deliver 14.72 kWh, as the forecast ends there
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(FRI, LocalTime.of(7, 0),
                LocalTime.of(22, 0), TZ)), List.of());
        var advised = adviseDriving(500, dull(1), 100, fridayAt(7), away);
        double friday = 100 - pctOf(500) * 17 / 24;
        double chargePct = 14.72 * 0.9 / 70 * 100;
        var advice = advised.advice();
        assertThat(advice.energyKwh()).isCloseTo(14.72, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(friday + chargePct, CLOSE);
        assertThat(advice.leavesShort()).isTrue();
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(SAT, 0));
        assertThat(window.amps()).isEqualTo(32);
        assertThat(advice.chargeLimitPct()).contains(new Percent(Math.ceil(friday + chargePct)));
    }

    @Test
    void aSmallDipFollowedByARunOutIsChargedThroughTheNightBeforeTheRunOut() {
        // 400 km a day from 46 % at 20:00: Friday ends 1.1 points under the minimum and Saturday runs out 74 points
        // short. After Friday's driving the battery has room for 71.1 of the 104 points Saturday needs: 55.33 kWh,
        // 7 h 31 min at 32 A from 22:00, so through the night
        var advised = adviseDriving(400, dull(3), 46, fridayAt(20), AwayTimes.NONE);
        double friday = 46 - pctOf(400) * 4 / 24;
        double shortPct = pctOf(400) - friday;
        assertThat(advised.days().get(0).endLevelPct().value()).isCloseTo(friday, CLOSE);
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(SAT);
        assertThat(advice.deficitPct()).isCloseTo(30 + shortPct, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo((100 - friday) / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(-shortPct + 100 - friday, CLOSE);
        assertThat(advice.leavesShort()).isTrue();
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(SAT, 5, 35));
        assertThat(window.amps()).isEqualTo(32);
        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
    }

    @Test
    void aWindowThroughTheNightStopsWhereTheCarIsAwayTheNextDay() {
        // as above with the car away on Saturday from 03:00: the most is seven hours at 32 A from 20:00
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(SAT, LocalTime.of(3, 0),
                LocalTime.of(22, 0), TZ)), List.of());
        var advised = adviseDriving(400, dull(3), 46, fridayAt(20), away);
        var advice = advised.advice();
        assertThat(advice.energyKwh()).isCloseTo(Charging.powerKw(32, Forecasts.example().charger()) * 7, CLOSE);
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(20), at(SAT, 3));
        // counted after Friday's driving: from its 28.9 % end, 66.2 points
        assertThat(advice.chargeLimitPct()).contains(new Percent(96));
    }

    @Test
    void aWindowThroughTheNightIsDoneAnHourBeforeATripLeavesTheNextMorning() {
        // Friday ends at 5 %, 25 points under the minimum: 19.44 kWh, 2 h 39 min at 32 A from 22:00, when the car is
        // home. A trip leaves on Saturday at 01:30, so the window stops an hour before it
        var trip = new Trip(at(SAT, 1, 30), at(SAT, 20), 50, false);
        var tripAdvice = new TripAdvice(trip, new Percent(50), List.of(), new Percent(50), Optional.empty(),
                new Percent(50), 0, new Percent(40), 50, new Percent(50), Optional.empty());
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(FRI, LocalTime.of(7, 0),
                LocalTime.of(22, 0), TZ)), List.of(trip));
        var days = List.of(
                new DayPlan(FRI, new Percent(40), List.of(), List.of(), new Percent(40), new Percent(80),
                        new Percent(5), 35, 0, hourly(FRI, Map.of())),
                new DayPlan(SAT, new Percent(50), List.of(new Percent(50)), List.of(), new Percent(50),
                        new Percent(80), new Percent(40), 10, 0, hourly(SAT, Map.of())));
        var forecast = new ArrayList<>(hourly(FRI, Map.of()));
        forecast.addAll(hourly(SAT, Map.of()));

        var advice = new GridAdvisor(Forecasts.withCar(new Car(70, 18, 50), Phases.ONE), PREFERENCES, away)
                .advise(new Plan(days, List.of(tripAdvice)), forecast, fridayAt(7)).orElseThrow();

        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(SAT, 0, 30));
        assertThat(advice.leavesShort()).isTrue();
    }

    @Test
    void aWindowThroughTheNightStopsWhereTheNextDaysSunStarts() {
        // with a charger of at most 8 A (1.84 kW) Friday's 25 points, 19.44 kWh, take 10 h 34 min from 22:00, when the
        // car is home; Saturday's sun from 06:00 stops the window there
        var system = new HomeSystem(new Coordinates(51.0, 5.0), Optional.empty(), TZ, List.of(Forecasts.PANELS), new House(0.6),
                new Car(70, 18, 50), new Charger(Phases.ONE, 6, 8, 230, 0.90));
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(FRI, LocalTime.of(7, 0),
                LocalTime.of(22, 0), TZ)), List.of());
        var sun = new Window(at(SAT, 6), at(SAT, 9), 8, 1.84, 5.52, 0);
        var days = List.of(
                new DayPlan(FRI, new Percent(40), List.of(), List.of(), new Percent(40), new Percent(80),
                        new Percent(5), 35, 0, hourly(FRI, Map.of())),
                new DayPlan(SAT, new Percent(40), List.of(), List.of(sun), new Percent(47.1), new Percent(80),
                        new Percent(35), 12.1, 0, hourly(SAT, Map.of())));
        var forecast = new ArrayList<>(hourly(FRI, Map.of()));
        forecast.addAll(hourly(SAT, Map.of()));

        var advice = new GridAdvisor(system, PREFERENCES, away).advise(days, forecast, fridayAt(7)).orElseThrow();

        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(fridayAt(22), at(SAT, 6));
    }

    @ParameterizedTest
    @CsvSource({"2026-03-28, 8, 20", "2026-10-24, 6, 20"})
    void aWindowThroughTheNightOfAClockChangeLastsTheRealHoursNeeded(LocalDate saturday, int endHour,
            int endMinute) {
        // as above, on the Saturday before a 23- and a 25-hour Sunday, with charging hours from 20:00 to 06:00: the
        // latest start is 23:45, and 7 h 31 min later is 07:16 on the clock of the evening
        var sunday = saturday.plusDays(1);
        var forecast = new ArrayList<>(hourly(saturday, Map.of()));
        forecast.addAll(hourly(sunday, Map.of()));
        var advised = adviseAtNight(Forecasts.withCar(new Car(70, 18, 400), Phases.ONE), forecast, 46,
                at(saturday, 20), AwayTimes.NONE);
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(sunday);
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(saturday, 23, 45),
                at(sunday, endHour, endMinute));
        assertThat(window.powerKw() * Hours.between(window.start(), window.end()))
                .isCloseTo(advice.energyKwh(), within(window.powerKw() * 5 / 60));
    }

    @ParameterizedTest
    @CsvSource({"19, 2026-07-03T19:45, 2026-07-04T00:00", "22, 2026-07-03T22:00, 2026-07-04T02:15",
            "24, 2026-07-04T22:00, 2026-07-05T00:00"})
    void aRunOutsChargeRunsPastMidnightOnlyWhenItMustAndNotFromTheRunOutDay(int fridayHome, LocalDateTime start,
            LocalDateTime end) {
        // 250 km a day from a full battery at 07:00: Saturday runs out and needs 30.97 kWh, 4 h 13 min at 32 A, which
        // Friday's evening holds after its driving. The car is away on Saturday from 06:00 to 22:00 and on Friday from
        // 07:00 until it is home. Home at 19:00 it fits by midnight; home at 22:00 it runs on into Saturday; never
        // home on Friday, only Saturday's last two hours are left, as the run-out day's charge must come before its
        // driving
        var away = new AwayTimes(List.of(), List.of(new OneOffAwayPeriod(fridayAt(7), at(FRI, 0).plusSeconds(
                fridayHome * 3600L)), OneOffAwayPeriod.on(SAT, LocalTime.of(6, 0), LocalTime.of(22, 0), TZ)),
                List.of());
        var advised = adviseDriving(250, dull(3), 100, fridayAt(7), away);
        assertThat(advised.advice().day()).isEqualTo(SAT);
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(start.atZone(TZ).toInstant(),
                end.atZone(TZ).toInstant());
        assertThat(window.amps()).isEqualTo(32);
    }

    /** A grid charge from Friday 23:45 to Saturday 01:45 at 32 A, all from the grid, announced and running. */
    private static final Window THROUGH_THE_NIGHT = new Window(at(FRI, 23, 45), at(SAT, 1, 45), 32, 7.36, 0, 14.72);

    /** Saturday without sun at 00:15, at 50 km a day, with {@link #THROUGH_THE_NIGHT} running. */
    private static Advised adviseWhileTheNightsChargeRuns(double soc) {
        var system = Forecasts.withCar(new Car(70, 18, 50), Phases.ONE);
        var forecast = hourly(SAT, Map.of());
        var now = at(SAT, 0, 15);
        var plan = new Planner(system, NIGHT_CHARGING, AwayTimes.NONE).planWithTrips(forecast, new Percent(soc), now,
                List.of(THROUGH_THE_NIGHT));
        var advice = new GridAdvisor(system, NIGHT_CHARGING, AwayTimes.NONE).advise(plan, forecast, now).orElse(null);
        return new Advised(plan.days(), advice);
    }

    @Test
    void aChargeRunningPastMidnightCountsForTheNewDayAndIsNoSolarWindow() {
        // 30 % at 00:15 and the 11.04 kWh still to come, 14.2 points: Saturday's 50 km take it to 31.5 %, no dip
        var advised = adviseWhileTheNightsChargeRuns(30);
        var saturday = advised.days().get(0);
        assertThat(saturday.windows()).isEmpty();
        assertThat(saturday.endLevelPct().value()).isCloseTo(30 + 11.04 * 0.9 / 70 * 100 - pctOf(50) * 23.75 / 24,
                CLOSE);
        assertThat(advised.advice()).isNull();
    }

    @Test
    void aNewWindowWaitsForTheChargeRunningPastMidnight() {
        // from 20 % Saturday still dips with that charge; the advice's window comes after it
        var advised = adviseWhileTheNightsChargeRuns(20);
        assertThat(advised.window().start()).isEqualTo(at(SAT, 1, 45));
    }

    @Test
    void aChargeThroughTheNightCountsWithAllItsChargeWhileItRunsBeforeMidnight() {
        // 22:00 to 02:00 at 32 A was advised; at 23:00 20 % and the 22.08 kWh still to come, 28.4 points, take
        // Saturday's 50 km to 35.0 %: no dip and no second advice, and Friday still shows the window
        var window = new Window(fridayAt(22), at(SAT, 2), 32, 7.36, 0, 29.44);
        var system = Forecasts.withCar(new Car(70, 18, 50), Phases.ONE);
        var forecast = dull(2);
        var plan = new Planner(system, PREFERENCES, AwayTimes.NONE).planWithTrips(forecast, new Percent(20),
                fridayAt(23), List.of(window));
        assertThat(plan.days().get(0).windows()).containsExactly(window.remainingAfter(fridayAt(23)));
        assertThat(plan.days().get(1).endLevelPct().value())
                .isCloseTo(20 + 22.08 * 0.9 / 70 * 100 - pctOf(50) * 25 / 24, CLOSE);
        assertThat(new GridAdvisor(system, PREFERENCES, AwayTimes.NONE).advise(plan, forecast, fridayAt(23)))
                .isEmpty();
    }

    @Test
    void withoutAWindowOnTheFirstDipsDayTheRunOutGetsItsOwnPlacement() {
        // as above, with the car away for the rest of Friday: Saturday takes 71.1 points before its driving
        var away = new AwayTimes(List.of(), List.of(new OneOffAwayPeriod(fridayAt(20), at(SAT, 0))), List.of());
        var advised = adviseDriving(400, dull(3), 46, fridayAt(20), away);
        double friday = 46 - pctOf(400) * 4 / 24;
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(SAT);
        assertThat(advice.energyKwh()).isCloseTo((100 - friday) / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(100 - pctOf(400), CLOSE);
        assertThat(advised.window().start()).isEqualTo(at(SAT, 7));
        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
    }

    @Test
    void aChargeBeforeItsOwnDaysSunGoesNoFurtherThanTheRoomThatSunLeaves() {
        // 80 km a day and charging hours from 20:00 to 06:00: Friday's sun takes the battery from 50 % to its
        // highest, and with the car away from Saturday to Monday Sunday ends 25.9 points under the minimum. A charge
        // that big before Friday's sun would take its place, so it comes after it, in the evening
        var system = Forecasts.withCar(new Car(70, 18, 80), Phases.ONE);
        var away = new AwayTimes(List.of(), List.of(new OneOffAwayPeriod(at(SAT, 0), at(SAT.plusDays(2), 0))),
                List.of());
        var forecast = days(900, 120, 120);
        var advised = adviseAtNight(system, forecast, 50, fridayAt(0), away);
        var friday = advised.days().get(0);
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(SAT.plusDays(1));
        assertThat(advice.chargedEndLevelPct()).isCloseTo(30, CLOSE);
        var window = advised.window();
        assertThat(window.start()).isEqualTo(fridayAt(20));
        assertThat(window.start()).isAfterOrEqualTo(friday.windows().get(friday.windows().size() - 1).end());
        // following it: the sun, then the charge, and Friday's driving by midnight
        double chargePct = advice.chargedEndLevelPct() - advice.endLevelPct();
        double level = friday.levelAfterChargingPct().value() + chargePct - friday.drivingPct();
        var followed = new Planner(system, NIGHT_CHARGING, away).plan(forecast, new Percent(level), window.end(),
                List.of());
        assertThat(followed.get(1).endLevelPct().value()).isCloseTo(30, CLOSE);
    }

    @Test
    void aWindowBeforeItsDaysSunOnAnOrdinaryDipLeavesTheSunItsRoom() {
        // an ordinary dip, not a run-out: from 60 % at midnight 233 km a day ends Friday at 15.9 %, 14.1 points under
        // the minimum, with the car away from 16:00 so the night before the sun is the only time. Friday's sun
        // aims at 80 % and brings the day to 75.8 % before the rest of its driving, so only 4.2 points fit before it
        var system = Forecasts.withCar(new Car(70, 18, 233), Phases.ONE);
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(FRI, LocalTime.of(16, 0),
                LocalTime.of(23, 59), TZ)), List.of());
        var forecast = days(900);
        var advised = adviseAtNight(system, forecast, 60, fridayAt(0), away);
        var friday = advised.days().get(0);
        assertThat(friday.drivingShortPct()).isZero();
        double sunLeavesPct = friday.chargeToPct().value() - friday.levelAfterChargingPct().value();
        var advice = advised.advice();
        assertThat(advice.deficitPct()).isGreaterThan(sunLeavesPct);
        assertThat(advice.energyKwh()).isCloseTo(sunLeavesPct / 100 * 70 / 0.9, CLOSE);
        assertThat(advised.window().end()).isBeforeOrEqualTo(friday.windows().get(0).start());
        // with that charge in the battery from midnight, the sun still brings all it planned
        double chargePct = advice.chargedEndLevelPct() - advice.endLevelPct();
        var followed = new Planner(system, NIGHT_CHARGING, away).plan(forecast, new Percent(60 + chargePct),
                fridayAt(0), List.of());
        assertThat(followed.get(0).endLevelPct().value()).isCloseTo(advice.chargedEndLevelPct(), CLOSE);
    }

    @Test
    void aWindowBeforeItsDaysSunTakesAllTheRoomThatSunLeaves() {
        // 233 km a day from 50 % at midnight, charging hours from 20:00 to 06:00 and the car away from 16:00: the
        // night before the sun is the only time, and the sun leaves room for less than the day's dip
        var system = Forecasts.withCar(new Car(70, 18, 233), Phases.ONE);
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(FRI, LocalTime.of(16, 0),
                LocalTime.of(23, 59), TZ)), List.of());
        var advised = adviseAtNight(system, days(900), 50, fridayAt(0), away);
        var friday = advised.days().get(0);
        double sunLeavesPct = friday.chargeToPct().value() - friday.levelAfterChargingPct().value();
        var advice = advised.advice();
        assertThat(advice.deficitPct()).isGreaterThan(sunLeavesPct);
        assertThat(advice.energyKwh()).isCloseTo(sunLeavesPct / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.leavesShort()).isTrue();
        assertThat(advised.window().end()).isBeforeOrEqualTo(friday.windows().get(0).start());
    }

    @Test
    void theWorstDipIsChargedOnTheFirstDipsDaySoItCoversBoth() {
        // 100 km a day from 46 % at 07:00: Friday ends 2.2 points under the minimum, Saturday 27.9. Both days hold
        // Saturday's charge before their driving; on Friday it covers Friday too
        var advised = adviseDriving(100, dull(2), 46, fridayAt(7), AwayTimes.NONE);
        double saturday = 46 - pctOf(100) * 17 / 24 - pctOf(100);
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(SAT);
        assertThat(advice.endLevelPct()).isCloseTo(saturday, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo((30 - saturday) / 100 * 70 / 0.9, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(30, CLOSE);
        assertThat(advised.window().start()).isEqualTo(fridayAt(7));
        assertThat(advice.chargeLimitPct()).contains(new Percent(Math.ceil(46 + 30 - saturday)));
    }

    @Test
    void aDayWhoseSunFillsTheBatteryEndsTheDipsTheAdviceIsFor() {
        // a 15 kWh battery and 40 km a day: Friday ends at 16 %, Saturday's sun charges up to the 80 % target, and
        // Sunday runs out 16 points short. A charge on Friday would only take the place of Saturday's sun, so the
        // advice is for Friday; Sunday's comes once Friday is behind
        var advised = advise(Forecasts.withCar(new Car(15, 18, 40), Phases.ONE), days(120, 900, 120), 50,
                fridayAt(7), AwayTimes.NONE);
        assertThat(advised.days().get(1).levelAfterChargingPct().value()).isCloseTo(80, CLOSE);
        assertThat(advised.days().get(2).drivingShortPct()).isCloseTo(16, CLOSE);
        var advice = advised.advice();
        assertThat(advice.day()).isEqualTo(FRI);
        assertThat(advice.endLevelPct()).isCloseTo(16, CLOSE);
        assertThat(advice.chargedEndLevelPct()).isCloseTo(30, CLOSE);
        assertThat(advised.window().start().atZone(TZ).toLocalDate()).isEqualTo(FRI);
    }

    @Test
    void aTripThatRunsTheCarOutEndsTheDipsTheAdviceIsFor() {
        // Friday ends 10 points under the minimum, Saturday's trip runs the car out and Sunday starts from 0, so a
        // charge before the trip does not reach Sunday's larger run-out
        var sunday = SAT.plusDays(1);
        var forecast = new ArrayList<>(hourly(FRI, Map.of()));
        forecast.addAll(hourly(SAT, Map.of()));
        forecast.addAll(hourly(sunday, Map.of()));
        var trip = new Trip(at(SAT, 8), at(SAT, 20), 500, false);
        var tripAdvice = new TripAdvice(trip, new Percent(100), List.of(), new Percent(20), Optional.empty(),
                new Percent(20), 400, new Percent(0), 120, new Percent(100), Optional.empty());
        var days = List.of(
                new DayPlan(FRI, new Percent(40), List.of(), List.of(), new Percent(40), new Percent(80),
                        new Percent(20), 20, 0, hourly(FRI, Map.of())),
                new DayPlan(SAT, new Percent(20), List.of(new Percent(20)), List.of(), new Percent(20),
                        new Percent(80), new Percent(0), 100, 80, hourly(SAT, Map.of())),
                new DayPlan(sunday, new Percent(0), List.of(), List.of(), new Percent(0), new Percent(80),
                        new Percent(0), 90, 90, hourly(sunday, Map.of())));

        var advice = new GridAdvisor(Forecasts.example(), PREFERENCES, AwayTimes.NONE)
                .advise(new Plan(days, List.of(tripAdvice)), forecast, fridayAt(0)).orElseThrow();

        assertThat(advice.day()).isEqualTo(FRI);
    }

    /** Friday ends at 20 % and Sunday at 5 %; Saturday in between reaches this level and ends at 18 %. */
    private static List<DayPlan> twoDipsAround(double saturdayHighestPct) {
        var sunday = SAT.plusDays(1);
        return List.of(
                new DayPlan(FRI, new Percent(40), List.of(), List.of(), new Percent(40), new Percent(80),
                        new Percent(20), 20, 0, hourly(FRI, Map.of())),
                new DayPlan(SAT, new Percent(20), List.of(), List.of(), new Percent(saturdayHighestPct),
                        new Percent(80), new Percent(18), 2, 0, hourly(SAT, Map.of())),
                new DayPlan(sunday, new Percent(18), List.of(), List.of(), new Percent(18), new Percent(80),
                        new Percent(5), 13, 0, hourly(sunday, Map.of())));
    }

    private static List<ForecastStep> dullFridayToSunday() {
        var forecast = new ArrayList<>(hourly(FRI, Map.of()));
        forecast.addAll(hourly(SAT, Map.of()));
        forecast.addAll(hourly(SAT.plusDays(1), Map.of()));
        return forecast;
    }

    @ParameterizedTest
    @CsvSource({"99, 2026-07-05", "99.5, 2026-07-03"})
    void aDayThatKeepsLessThanAPointOfAnEarlierChargeEndsTheDipsTheAdviceIsFor(double saturdayHighestPct,
            LocalDate advised) {
        var advice = new GridAdvisor(Forecasts.example(), PREFERENCES, AwayTimes.NONE)
                .advise(twoDipsAround(saturdayHighestPct), dullFridayToSunday(), fridayAt(0)).orElseThrow();

        assertThat(advice.day()).isEqualTo(advised);
    }

    @Test
    void aTripsGridChargeAfterTheDipsDoesNotEndThem() {
        var monday = SAT.plusDays(2);
        var grid = new Window(at(monday, 20), at(monday, 22), 32, 7.36, 0, 14.72);
        var trip = new Trip(at(monday.plusDays(1), 8), at(monday.plusDays(1), 18), 100, false);
        var tripAdvice = new TripAdvice(trip, new Percent(50), List.of(), new Percent(5),
                Optional.of(new TripGridCharge(grid, TripGridCharge.Start.PLANNED)), new Percent(50), 0,
                new Percent(30), 50, new Percent(50), Optional.empty());

        var advice = new GridAdvisor(Forecasts.example(), PREFERENCES, AwayTimes.NONE)
                .advise(new Plan(twoDipsAround(20), List.of(tripAdvice)), dullFridayToSunday(), fridayAt(0))
                .orElseThrow();

        assertThat(advice.day()).isEqualTo(SAT.plusDays(1));
    }

    @Test
    void ofTwoDipsAsFarUnderTheMinimumTheAdviceIsForTheEarlier() {
        var forecast = hourly(FRI, Map.of());
        var days = List.of(
                new DayPlan(FRI, new Percent(40), List.of(), List.of(), new Percent(40), new Percent(80),
                        new Percent(20), 20, 0, forecast),
                new DayPlan(SAT, new Percent(20), List.of(), List.of(), new Percent(20), new Percent(80),
                        new Percent(20), 0, 0, List.of()));

        var advice = new GridAdvisor(Forecasts.example(), PREFERENCES, AwayTimes.NONE).advise(days, forecast,
                fridayAt(0)).orElseThrow();

        assertThat(advice.day()).isEqualTo(FRI);
    }

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

    /** A sunless December Monday with this battery, minimum, charging hours and away times, from 06:00. */
    private static Advised adviseSunlessMonday(Car car, double minimumPct, ChargingHours hours, AwayTimes away) {
        var preferences = PlanningFixtures.withChargingHours(new PlanningPreferences(new Percent(minimumPct),
                new Percent(80), 0.85, 0.2, Duration.ofMinutes(45), Duration.ofMinutes(15)), hours);
        var system = Forecasts.withCar(car, Phases.ONE);
        return advise(system, preferences, hourly(MONDAY, Map.of()), 100, at(MONDAY, 6), away);
    }

    @Test
    void anEveningWindowDoesNotStartBeforeTheDaysLastAbsenceEnds() {
        // a 60 kWh battery, full at 06:00, ends the day 400 km later at 10 %, 10 points under 20 %. The car is away
        // from 14:00 every day, so the window after the driving can only start from 23:59, where no start is allowed;
        // it used to be 13:15 to 14:00, on the full battery, with a limit of 20 %
        var away = new AwayTimes(Arrays.stream(DayOfWeek.values())
                .map(day -> new WeeklyAwayPeriod(day, LocalTime.of(14, 0), LocalTime.of(23, 59)))
                .toList(), List.of(), List.of());
        var advice = adviseSunlessMonday(new Car(60, 18, 400), 20, ChargingHours.STANDARD, away).advice();
        assertThat(advice.endLevelPct()).isCloseTo(10, CLOSE);
        assertThat(advice.energyKwh()).isCloseTo(10.0 / 100 * 60 / 0.9, CLOSE);
        assertThat(advice.window()).isEmpty();
        assertThat(advice.chargeLimitPct()).isEmpty();
    }

    @Test
    void anEveningWindowOnADayAwayStartsWhenTheCarIsBack() {
        // from 06:00 600 km a day ends a full 100 kWh battery at 19 %, 51 points under 70 %, which 07:00 to 16:00
        // holds whole, before the car is away until 18:00. After the driving only 18:00 to midnight is left: 44.16 kWh
        var away = new AwayTimes(List.of(), List.of(OneOffAwayPeriod.on(MONDAY, LocalTime.of(16, 0),
                LocalTime.of(18, 0), TZ)), List.of());
        var advised = adviseSunlessMonday(new Car(100, 18, 600), 70, ChargingHours.STANDARD, away);
        var advice = advised.advice();
        assertThat(advice.deficitPct()).isCloseTo(70 - (100 - 108.0 * 18 / 24), CLOSE);
        assertThat(advice.energyKwh()).isCloseTo(Charging.powerKw(32, Forecasts.example().charger()) * 6, CLOSE);
        assertThat(advice.leavesShort()).isTrue();
        var window = advised.window();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(MONDAY, 18), at(MONDAY.plusDays(1), 0));
    }

    @Test
    void knownFaultChargingHoursThatEndInTheMorningGiveAWindowBeforeTheDriving() {
        // without an absence the plan has no time of day for the driving: hours from 07:00 to 09:00 put the window
        // that counts after it at 09:00, on the full battery, with a limit of 20 %
        var advised = adviseSunlessMonday(new Car(60, 18, 400), 20,
                new ChargingHours(LocalTime.of(7, 0), LocalTime.of(9, 0)), AwayTimes.NONE);
        assertThat(advised.window().start()).isEqualTo(at(MONDAY, 9));
        assertThat(advised.advice().chargeLimitPct()).contains(new Percent(20));
    }
}
