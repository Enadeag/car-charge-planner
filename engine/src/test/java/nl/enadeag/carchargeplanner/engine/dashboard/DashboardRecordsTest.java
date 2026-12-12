package nl.enadeag.carchargeplanner.engine.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DashboardRecordsTest {

    private static final Instant NOON = Instant.parse("2026-06-01T10:00:00Z");
    private static final LocalDate DAY = LocalDate.of(2026, 6, 1);

    private static DayChart chart(double from, double to, double scale, double baseload) {
        return new DayChart(from, to, scale, List.of(), baseload, List.of(), Optional.empty(), List.of(),
                Optional.empty());
    }

    private static final Window WINDOW = new Window(NOON, NOON.plusSeconds(3600), 10, 2.3, 2.3, 0);
    private static final Optional<MainCharge> MAIN = Optional.of(new MainCharge(WINDOW, OptionalDouble.empty()));

    private static DashboardDay day(Optional<MainCharge> main, List<Window> later) {
        return new DashboardDay(new DayName.Today(DAY), main, later, chart(6, 20, 1, 0.3));
    }

    @Test
    void aDayWithoutAMainWindowHasNoLaterOnes() {
        assertThat(day(MAIN, List.of(WINDOW)).later()).containsExactly(WINDOW);
        assertThatThrownBy(() -> day(Optional.empty(), List.of(WINDOW))).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource({"2026-06-01T23:30:00Z, Europe/Amsterdam, 2026-06-02",
        "2026-06-02T02:30:00Z, America/New_York, 2026-06-01", "2026-06-01T12:00:00Z, UTC, 2026-06-01"})
    void todayIsTheDayThePlanWasMadeOnInTheHomesTimeZone(Instant madeAt, ZoneId zone, LocalDate today) {
        assertThat(Parts.of(madeAt, zone, List.of(), 0.3).today()).isEqualTo(today);
    }
}
