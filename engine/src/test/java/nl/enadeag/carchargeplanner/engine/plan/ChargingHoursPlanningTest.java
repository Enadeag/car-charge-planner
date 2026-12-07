package nl.enadeag.carchargeplanner.engine.plan;

import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.NIGHT_CHARGING;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.PREFERENCES;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.at;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.hourly;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

/**
 * Every grid charge starts within the charging hours, 07:00 to 22:00 unless the owner changes them, and may run on
 * after them. The charger gives 7.36 kW at 32 A.
 */
class ChargingHoursPlanningTest {

    private static final LocalDate THU = LocalDate.of(2026, 7, 2);
    private static final LocalDate FRI = THU.plusDays(1);
    private static final LocalDate SAT = FRI.plusDays(1);
    private static final Offset<Double> CLOSE = within(1e-6);

    private static GridAdvice gridAdvice(HomeSystem system, PlanningPreferences preferences,
            List<ForecastStep> forecast, double levelPct, Instant now, AwayTimes away) {
        var days = new Planner(system, preferences, away).plan(forecast, new Percent(levelPct), now, List.of());
        return new GridAdvisor(system, preferences, away).advise(days, forecast, now).orElseThrow();
    }

    @Test
    void theGridAdviceStartsAtTheStartOfTheChargingHoursAndMayRunOnAfterThem() {
        var hours = NIGHT_CHARGING;
        // 40 % - 18 % = 22 %: 6.22 kWh, 4.51 h at 6 A from 00:00, the first quarter the hours allow on Friday
        var advice = gridAdvice(Forecasts.golden(), hours, hourly(FRI, Map.of()), 40, at(FRI, 0), AwayTimes.NONE);
        var window = advice.window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(FRI, 0), at(FRI, 4, 35));

        var dayTime = gridAdvice(Forecasts.golden(), PREFERENCES, hourly(FRI, Map.of()), 40, at(FRI, 0),
                AwayTimes.NONE).window().orElseThrow();
        assertThat(List.of(dayTime.start(), dayTime.end())).containsExactly(at(FRI, 7), at(FRI, 11, 35));
    }

    @Test
    void aGridChargeMayStartExactlyAtTheEndOfTheChargingHours() {
        // 1.38 kWh: one hour at 6 A, and the car is home from 22:00
        var away = new AwayTimes(List.of(), List.of(new OneOffAwayPeriod(at(FRI, 0), at(FRI, 22))));
        double levelPct = 48 - 1.38 * 0.9 / 70 * 100;
        var window = gridAdvice(Forecasts.golden(), PREFERENCES, hourly(FRI, Map.of()), levelPct, at(FRI, 0), away)
                .window().orElseThrow();
        assertThat(List.of(window.start(), window.end())).containsExactly(at(FRI, 22), at(FRI, 23));
    }

    @Test
    void noGridChargeStartsAfterTheEndOfTheChargingHours() {
        var away = new AwayTimes(List.of(), List.of(new OneOffAwayPeriod(at(FRI, 0), at(FRI, 22, 15))));
        double levelPct = 48 - 1.38 * 0.9 / 70 * 100;
        var advice = gridAdvice(Forecasts.golden(), PREFERENCES, hourly(FRI, Map.of()), levelPct, at(FRI, 0), away);
        assertThat(advice.window()).isEmpty();
        assertThat(advice.chargeLimitPct()).isEmpty();
    }

    @Test
    void theChargeLimitIsTheLevelTheGridChargeBringsTheBatteryTo() {
        // 40 % at the start of the window, and 8 % from the grid
        var advice = gridAdvice(Forecasts.golden(), PREFERENCES, hourly(FRI, Map.of()), 40, at(FRI, 0),
                AwayTimes.NONE);
        assertThat(advice.chargeLimitPct()).contains(new Percent(48));
    }

    @Test
    void theChargeLimitStartsFromTheLevelOfTheDayOfTheWindow() {
        // 60 % - 18 % on Friday, 42 % - 18 % on Saturday: 6 % short, charged on Saturday from 07:00
        var forecast = new ArrayList<>(hourly(FRI, Map.of()));
        forecast.addAll(hourly(SAT, Map.of()));
        var advice = gridAdvice(Forecasts.golden(), PREFERENCES, forecast, 60, at(FRI, 0), AwayTimes.NONE);
        assertThat(advice.window().orElseThrow().start()).isEqualTo(at(SAT, 7));
        assertThat(advice.chargeLimitPct()).contains(new Percent(48));
    }

    @Test
    void aSolarWindowAfterTheGridChargeDoesNotCountForItsChargeLimit() {
        // the solar window from 14:00 brings 8.28 %, which leaves Friday 1.72 % short: charged from 07:00, before it
        var advice = gridAdvice(Forecasts.golden(), PREFERENCES, hourly(FRI, Map.of(14, 4.4, 15, 4.4)), 38,
                at(FRI, 0), AwayTimes.NONE);
        assertThat(advice.deficitPct()).isCloseTo(1.72, CLOSE);
        assertThat(advice.window().orElseThrow().start()).isEqualTo(at(FRI, 7));
        assertThat(advice.chargeLimitPct()).contains(new Percent(40));
    }

    @Test
    void theChargeLimitIsRoundedUpToAWholePercentage() {
        // 75 km take 19.29 %: from 40 % the day ends 9.29 % short, so the grid charge brings the battery to 49.29 %
        var system = Forecasts.withCar(new Car(70, 18, 75), Phases.ONE);
        var advice = gridAdvice(system, PREFERENCES, hourly(FRI, Map.of()), 40, at(FRI, 0), AwayTimes.NONE);
        assertThat(advice.deficitPct()).isCloseTo(30 - (40 - 75 * 0.18 / 70 * 100), CLOSE);
        assertThat(advice.chargeLimitPct()).contains(new Percent(50));
    }

    @Test
    void theChargeLimitIsAtMostAFullBattery() {
        // 500 km a day take 128.6 % of the battery: from 90 % the day ends 68.6 % short of the minimum
        var system = Forecasts.withCar(new Car(70, 18, 500), Phases.ONE);
        var advice = gridAdvice(system, PREFERENCES, hourly(FRI, Map.of()), 90, at(FRI, 0), AwayTimes.NONE);
        assertThat(advice.deficitPct()).isGreaterThan(10);
        assertThat(advice.chargeLimitPct()).contains(new Percent(100));
    }
}
