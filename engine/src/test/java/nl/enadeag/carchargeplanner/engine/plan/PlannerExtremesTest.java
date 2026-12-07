package nl.enadeag.carchargeplanner.engine.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import nl.enadeag.carchargeplanner.engine.config.Car;
import nl.enadeag.carchargeplanner.engine.config.Charger;
import nl.enadeag.carchargeplanner.engine.config.Coordinates;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.House;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastStep;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The planner with the largest figures a real setup can hold: the figures stay finite and within the charger. */
class PlannerExtremesTest {

    private static final double RELATIVE = 1e-9;
    private static final ZoneId ZONE = ZoneId.of("Europe/Amsterdam");

    @Test
    void aRoundWithTheLargestBatteryAndTheLongestDrivingEndsWithFiniteFigures() {
        var day = LocalDate.of(2026, 7, 1);
        var charger = new Charger(Phases.THREE, 1, 80, 400, 1);
        var system = system(new House(5), new Car(1000, 200, 1000, new Percent(100)), charger);
        var preferences = new PlanningPreferences(new Percent(0), new Percent(100), 1, 0, Duration.ofMinutes(1),
                Duration.ofMinutes(15));
        var forecast = new ArrayList<ForecastStep>();
        for (int i = 0; i < 3; i++) {
            forecast.addAll(hourly(day.plusDays(i), hour -> hour >= 6 && hour < 20 ? 100 : 0));
        }

        var days = new Planner(system, preferences, AwayTimes.NONE).plan(forecast, new Percent(0),
                at(day, 7, ZONE), List.of());

        assertThat(days).isNotEmpty();
        for (var planned : days) {
            assertThat(planned.drivingPct()).as("%s: driving", planned.date()).isFinite();
            assertThat(planned.drivingShortPct()).as("%s: driving short", planned.date()).isFinite();
            planned.windows().forEach(window -> assertDeliverable(window, charger));
        }
    }

    @Test
    void aWindowAtTheLargestChargerTakesItsWholePower() {
        var zone = ZONE;
        var day = LocalDate.of(2026, 7, 1);
        var system = system(new House(0), new Car(1000, 1, 0, new Percent(0)),
                new Charger(Phases.THREE, 1, 80, 400, 1));
        var preferences = new PlanningPreferences(new Percent(0), new Percent(100), 1, 0, Duration.ofMinutes(1),
                Duration.ofMinutes(15));
        var forecast = hourly(day, hour -> hour >= 10 && hour < 14 ? 1e6 : 0);

        var days = new Planner(system, preferences, AwayTimes.NONE)
                .plan(forecast, new Percent(0), at(day, 8, zone), List.of());

        assertThat(days).singleElement().satisfies(planned -> {
            assertThat(planned.windows()).containsExactly(new Window(at(day, 10, zone), at(day, 14, zone), 80, 96, 384,
                    0));
            assertThat(planned.levelAfterChargingPct().value()).isCloseTo(38.4, within(1e-9));
        });
    }

    private interface HourlyPower {
        double at(int hourOfDay);
    }

    private static HomeSystem system(House house, Car car, Charger charger) {
        return new HomeSystem(new Coordinates(0, 0), Optional.empty(), ZONE, List.of(Forecasts.PANELS), house, car,
                charger);
    }

    private static List<ForecastStep> hourly(LocalDate day, HourlyPower power) {
        var steps = new ArrayList<ForecastStep>();
        var end = day.plusDays(1).atStartOfDay(ZONE).toInstant();
        for (var at = day.atStartOfDay(ZONE).toInstant(); at.isBefore(end); at = at.plus(Duration.ofHours(1))) {
            steps.add(new ForecastStep(at, at.plus(Duration.ofHours(1)), power.at(at.atZone(ZONE).getHour())));
        }
        return steps;
    }

    private static Instant at(LocalDate day, int hour, ZoneId zone) {
        return day.atTime(hour, 0).atZone(zone).toInstant();
    }

    /** Finite, not negative, at most the charger's highest power, and no more energy than that power over its time. */
    private static void assertDeliverable(Window window, Charger charger) {
        double highestKw = Charging.powerKw(charger.maxAmps(), charger);
        double capacityKwh = window.powerKw() * Hours.between(window.start(), window.end());
        assertThat(window.powerKw()).as("%s: power", window).isFinite().isBetween(0.0, highestKw * (1 + RELATIVE));
        assertThat(window.solarKwh()).as("%s: solar energy", window).isFinite().isGreaterThanOrEqualTo(0);
        assertThat(window.importKwh()).as("%s: grid energy", window).isFinite().isGreaterThanOrEqualTo(0);
        assertThat(window.energyKwh()).as("%s: energy within the power over its length", window)
                .isLessThanOrEqualTo(capacityKwh * (1 + RELATIVE) + RELATIVE);
    }
}
