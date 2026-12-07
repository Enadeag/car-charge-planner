package nl.enadeag.carchargeplanner.desktop.dashboard.away;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OneOffAwayMapperTest {

    private static final ZoneId BRUSSELS = ZoneId.of("Europe/Brussels");
    /** A Friday. */
    private static final LocalDate TODAY = LocalDate.of(2026, 7, 3);

    private static OneOffAwayPeriod part(LocalDate day, int startHour, int endHour) {
        return OneOffAwayPeriod.on(day, LocalTime.of(startHour, 0), LocalTime.of(endHour, 30), BRUSSELS);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "ENGLISH | Today, 10:00 – 12:30 | Tomorrow, all day | Wed 8 Jul, 09:00 – 17:30 | Thu 9 Jul 18:00 – Sat 11 Jul 12:00",
        "DUTCH | Vandaag, 10:00 – 12:30 | Morgen, hele dag | Wo 8 jul, 09:00 – 17:30 | Do 9 jul 18:00 – Za 11 jul 12:00",
    })
    void theComingPeriodsAreToldByDayAndTime(Language language, String today, String tomorrow, String nextWeek,
            String overDays) {
        var overSeveralDays = new OneOffAwayPeriod(TODAY.plusDays(6).atTime(18, 0).atZone(BRUSSELS).toInstant(),
                TODAY.plusDays(8).atTime(12, 0).atZone(BRUSSELS).toInstant());
        var periods = List.of(part(TODAY, 10, 12), OneOffAwayPeriod.allDay(TODAY.plusDays(1), BRUSSELS),
                part(TODAY.plusDays(5), 9, 17), overSeveralDays);
        var coming = periods.stream().map(period -> ComingAway.describe(period, BRUSSELS, TODAY)).toList();

        var model = new OneOffAwayMapper(BRUSSELS, new Messages(language)).map(coming);

        assertThat(model.coming()).extracting(OneOffAwayModel.Listed::text)
                .containsExactly(today, tomorrow, nextWeek, overDays);
        assertThat(model.coming()).extracting(OneOffAwayModel.Listed::period).containsExactlyElementsOf(periods);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "ENGLISH | Tomorrow, all day · 300 km there and back | Sun 5 Jul, 10:00 – 16:30",
        "DUTCH | Morgen, hele dag · 300 km heen en terug | Zo 5 jul, 10:00 – 16:30",
    })
    void aPeriodWithADistanceTellsItAndOneWithoutDoesNot(Language language, String withDistance, String without) {
        var periods = List.of(OneOffAwayPeriod.allDay(TODAY.plusDays(1), BRUSSELS).withDistance(300),
                part(TODAY.plusDays(2), 10, 16));
        var coming = periods.stream().map(period -> ComingAway.describe(period, BRUSSELS, TODAY)).toList();

        var model = new OneOffAwayMapper(BRUSSELS, new Messages(language)).map(coming);

        assertThat(model.coming()).extracting(OneOffAwayModel.Listed::text).containsExactly(withDistance, without);
    }
}
