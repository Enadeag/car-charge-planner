package nl.enadeag.carchargeplanner.engine.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TripAdviceTest {

    private static final Instant DEPARTURE = Instant.parse("2026-07-05T06:00:00Z");
    private static final Trip TRIP = new Trip(DEPARTURE, DEPARTURE.plusSeconds(36_000), 450, false);

    private static TripAdvice advice(double requiredPct, double kmShort, Optional<TripAdvice.Shortfall> shortfall) {
        return new TripAdvice(TRIP, new Percent(100), List.of(), new Percent(50), Optional.empty(), new Percent(100),
                kmShort, new Percent(0), requiredPct, new Percent(100), shortfall);
    }

    @ParameterizedTest
    @CsvSource({"-0.1", "NaN", "Infinity"})
    void theRequiredLevelIsFiniteAndZeroOrMore(double requiredPct) {
        assertThatThrownBy(() -> advice(requiredPct, 0, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theRequiredLevelMayBeZeroOrAboveAFullBattery() {
        assertThat(advice(0, 0, Optional.empty()).requiredPct()).isZero();
        assertThat(advice(123.15, 111.8, Optional.empty()).requiredPct()).isEqualTo(123.15);
    }

    @Test
    void aReasonForAShortfallNeedsKmShort() {
        var reason = Optional.of(TripAdvice.Shortfall.BEYOND_A_FULL_BATTERY);

        assertThat(advice(123.15, 111.8, reason).shortfall()).isEqualTo(reason);
        assertThatThrownBy(() -> advice(123.15, 0, reason)).isInstanceOf(IllegalArgumentException.class);
    }
}
