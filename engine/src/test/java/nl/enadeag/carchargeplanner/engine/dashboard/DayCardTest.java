package nl.enadeag.carchargeplanner.engine.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.engine.plan.DayPlan;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DayCardTest {

    private static final ZoneId AMSTERDAM = ZoneId.of("Europe/Amsterdam");
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);
    private static final LocalDate TOMORROW = TODAY.plusDays(1);
    private static final LocalDate DAY_AFTER = TODAY.plusDays(2);
    private static final Instant MADE_AT = at(TODAY, 8, 0);

    private static Instant at(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(AMSTERDAM).toInstant();
    }

    private static Window window(LocalDate day, int from, int until, double importKwh) {
        return new Window(at(day, from, 0), at(day, until, 0), 10, 2.3, 2.3 * (until - from), importKwh);
    }

    private static DayPlan day(LocalDate date, List<Window> windows) {
        return new DayPlan(date, windows, List.of());
    }

    private static List<DayPlan> threeDaysWithoutWindows() {
        return List.of(day(TODAY, List.of()), day(TOMORROW, List.of()), day(DAY_AFTER, List.of()));
    }

    private static DashboardView view(Instant madeAt, List<DayPlan> days) {
        return DashboardView.of(Parts.of(madeAt, AMSTERDAM, days, 0.3));
    }

    private static List<DashboardDay> days(List<DayPlan> days) {
        return view(MADE_AT, days).days();
    }

    @Test
    void aDayWithWindowsIsAboutTheFirstAndNamesTheOthersAsLater() {
        var first = window(TODAY, 11, 14, 0);
        var second = window(TODAY, 15, 16, 0);
        var third = window(TODAY, 17, 18, 0);

        var day = days(List.of(day(TODAY, List.of(first, second, third))))
                .get(0);

        assertThat(day.main()).contains(new MainCharge(first, OptionalDouble.empty()));
        assertThat(day.later()).containsExactly(second, third);
    }

    @Test
    void aDayWithOneWindowHasNoLaterOnes() {
        var day = days(List.of(day(TODAY, List.of(window(TODAY, 11, 14, 0)))))
                .get(0);

        assertThat(day.later()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"0.05, true", "0.0499999, false", "0, false", "0.69, true"})
    void theMainWindowShowsWhatItTakesFromTheGridFromFiveHundredthsOfAKilowattHourOnly(double importKwh, boolean shown) {
        var main = days(List.of(day(TODAY, List.of(window(TODAY, 11, 14, importKwh)))))
                .get(0).main().orElseThrow();

        assertThat(main.gridKwh()).isEqualTo(shown ? OptionalDouble.of(importKwh) : OptionalDouble.empty());
    }

    @Test
    void aDayWithoutAWindowHasNoMainWindow() {
        assertThat(days(threeDaysWithoutWindows())).allSatisfy(day -> {
            assertThat(day.main()).isEmpty();
            assertThat(day.later()).isEmpty();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-03-29", "2026-10-25"})
    void todayIsTheHomesDateOnTheDaysTheClocksChange(String date) {
        var changeDay = LocalDate.parse(date);
        var plan = List.of(day(changeDay, List.of()), day(changeDay.plusDays(1), List.of()));

        var shown = view(at(changeDay, 0, 30), plan).days();

        assertThat(shown).extracting(DashboardDay::name)
                .containsExactly(new DayName.Today(changeDay), new DayName.Tomorrow(changeDay.plusDays(1)));
    }

    @Test
    void todayIsTheHomesDayAlsoWhenUtcIsStillTheDayBefore() {
        // 00:30 in Amsterdam in summer is 22:30 the day before in UTC
        var shown = view(at(TODAY, 0, 30), threeDaysWithoutWindows());

        assertThat(shown.days().get(0).name()).isEqualTo(new DayName.Today(TODAY));
    }

    @Test
    void theDashboardHasThePlansMomentAndZone() {
        var shown = view(MADE_AT, threeDaysWithoutWindows());

        assertThat(shown.madeAt()).isEqualTo(MADE_AT);
        assertThat(shown.zone()).isEqualTo(AMSTERDAM);
    }
}
