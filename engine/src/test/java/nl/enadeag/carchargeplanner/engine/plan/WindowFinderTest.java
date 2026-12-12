package nl.enadeag.carchargeplanner.engine.plan;

import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.PREFERENCES;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.at;
import static nl.enadeag.carchargeplanner.engine.plan.Forecasts.hourly;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The choice of windows in the runs of one day, at the edges: the shortest window and two runs. */
class WindowFinderTest {

    private static final LocalDate DAY = LocalDate.of(2026, 7, 3);

    private final WindowFinder finder = new WindowFinder(Forecasts.example(), PREFERENCES);

    @Test
    void aRunOfExactlyTheMinimumWindowGivesAWindow() {
        var preferences = new PlanningPreferences(0.85, 0.2, Duration.ofHours(1), Duration.ofMinutes(15));
        var finder = new WindowFinder(Forecasts.example(), preferences);
        var runs = finder.runs(hourly(DAY, Map.of(11, 6.0)), at(DAY, 0), List.of());

        var windows = finder.windows(runs);

        assertThat(windows).extracting(Window::start, Window::end).containsExactly(
                tuple(at(DAY, 11), at(DAY, 12)));
    }

    @Test
    void aRunShorterThanTheMinimumWindowGivesNone() {
        var runs = finder.runs(hourly(DAY, Map.of(11, 6.0)), at(DAY, 0), List.of());
        var preferences = new PlanningPreferences(0.85, 0.2, Duration.ofMinutes(61), Duration.ofMinutes(15));

        assertThat(new WindowFinder(Forecasts.example(), preferences).windows(runs)).isEmpty();
    }

    @Test
    void eachRunGivesItsOwnWindowInTimeOrderWhicheverIsListedFirst() {
        var runs = finder.runs(hourly(DAY, Map.of(10, 6.0, 15, 6.0)), at(DAY, 0), List.of());
        assertThat(runs).hasSize(2);

        assertThat(finder.windows(List.of(runs.get(1), runs.get(0)))).extracting(Window::start)
                .containsExactly(at(DAY, 10), at(DAY, 15));
    }

    @Test
    void aWindowThatTakesExactlyTheImportToleranceFromTheGridIsAllowed() {
        var charger = Forecasts.example().charger();
        var usable = finder.runs(hourly(DAY, Map.of(11, 3.0)), at(DAY, 0), List.of()).get(0).segments().get(0)
                .usableKw();
        int amps = Charging.ampsFor(usable, charger) + 1;
        double tolerance = Charging.powerKw(amps, charger) - usable;
        var preferences = new PlanningPreferences(0.85, tolerance, Duration.ofHours(1), Duration.ofMinutes(15));
        var exact = new WindowFinder(Forecasts.example(), preferences);

        var windows = exact.windows(exact.runs(hourly(DAY, Map.of(11, 3.0)), at(DAY, 0), List.of()));

        assertThat(amps).isLessThanOrEqualTo(charger.maxAmps());
        assertThat(windows).extracting(Window::amps).containsExactly(amps);
    }
}
