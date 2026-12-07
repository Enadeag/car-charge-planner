package nl.enadeag.carchargeplanner.engine.away;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OneOffAwayPeriodTest {

    private static final ZoneId TZ = ZoneId.of("Europe/Amsterdam");
    private static final LocalDate DAY = LocalDate.of(2026, 7, 3);

    @Test
    void allDaySpansLocalMidnightToMidnight() {
        var period = OneOffAwayPeriod.allDay(DAY, TZ);
        assertThat(period.start()).isEqualTo(DAY.atStartOfDay(TZ).toInstant());
        assertThat(period.end()).isEqualTo(DAY.plusDays(1).atStartOfDay(TZ).toInstant());
    }

    @Test
    void allDayOnTheSpringForwardDayIs23Hours() {
        var period = OneOffAwayPeriod.allDay(LocalDate.of(2026, 3, 29), TZ);
        assertThat(Duration.between(period.start(), period.end())).isEqualTo(Duration.ofHours(23));
    }

    @Test
    void partOfADayIsReadInTheHomesTimeZone() {
        var period = OneOffAwayPeriod.on(DAY, LocalTime.of(9, 0), LocalTime.of(17, 30), TZ);
        assertThat(period.start()).isEqualTo(DAY.atTime(9, 0).atZone(TZ).toInstant());
        assertThat(period.end()).isEqualTo(DAY.atTime(17, 30).atZone(TZ).toInstant());
    }

    @ParameterizedTest
    @CsvSource({"16:00, 10:00", "10:00, 10:00"})
    void partOfADayMustEndAfterItStarts(LocalTime start, LocalTime end) {
        assertThatThrownBy(() -> OneOffAwayPeriod.on(DAY, start, end, TZ)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPeriodMustEndAfterItStarts() {
        var moment = DAY.atStartOfDay(TZ).toInstant();
        assertThatThrownBy(() -> new OneOffAwayPeriod(moment, moment)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aDistanceIsAtMost20000Km() {
        var day = OneOffAwayPeriod.allDay(DAY, TZ);
        assertThat(day.withDistance(20_000).distanceKm()).hasValue(20_000);
        assertThatThrownBy(() -> day.withDistance(20_001)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPeriodWithADistanceLastsAtMost366Days() {
        var start = DAY.atStartOfDay(TZ).toInstant();
        var longest = new OneOffAwayPeriod(start, start.plus(Duration.ofDays(366)));
        var longer = new OneOffAwayPeriod(start, longest.end().plusNanos(1));

        assertThat(longest.withDistance(300).distanceKm()).hasValue(300);
        assertThatThrownBy(() -> longer.withDistance(300)).isInstanceOf(IllegalArgumentException.class);
        assertThat(longer.distanceKm()).isEmpty();
    }
}
