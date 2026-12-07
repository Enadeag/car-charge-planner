package nl.enadeag.carchargeplanner.desktop.dashboard.advice;

import static nl.enadeag.carchargeplanner.desktop.dashboard.PlannedDays.BRUSSELS;
import static nl.enadeag.carchargeplanner.desktop.dashboard.PlannedDays.TODAY;
import static nl.enadeag.carchargeplanner.desktop.dashboard.PlannedDays.at;
import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels;
import nl.enadeag.carchargeplanner.engine.dashboard.Deadline;
import nl.enadeag.carchargeplanner.engine.dashboard.DayName;
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView;
import nl.enadeag.carchargeplanner.engine.dashboard.GridWindow;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GridAdviceMapperTest {

    private static final ChargeLevels LEVELS = new ChargeLevels(new Percent(30), new Percent(80));
    private static final DayName FRIDAY = new DayName.Today(TODAY);
    private static final DayName SATURDAY = new DayName.Tomorrow(TODAY.plusDays(1));
    private static final Window NIGHT = new Window(at(TODAY, 22, 0), at(TODAY.plusDays(1), 4, 0), 16, 3.7, 0, 11.0);

    private static GridAdviceView departure(double kmShort, Optional<GridWindow> window) {
        return new GridAdviceView(SATURDAY, 11.0, 40, 85, kmShort > 0, false, window,
                Optional.of(new Deadline(SATURDAY, at(TODAY.plusDays(1), 7, 0), kmShort)));
    }

    private static GridAdviceModel map(GridAdviceView advice, Language language) {
        return new GridAdviceMapper(BRUSSELS, LEVELS, new Messages(language)).map(advice);
    }

    @Test
    void aDepartureNamesTheLevelToChargeToAndTheDeadline() {
        var window = Optional.of(new GridWindow(NIGHT, FRIDAY, new Percent(85)));

        var english = map(departure(0, window), Language.ENGLISH);
        var dutch = map(departure(0, window), Language.DUTCH);

        assertThat(english.title()).isEqualTo("Charge to 85% before tomorrow 07:00.");
        assertThat(english.detail()).startsWith("That is 11.0 kWh from the grid: today 22:00 – 04:00.")
                .doesNotContain("short");
        assertThat(dutch.title()).isEqualTo("Laad tot 85% vóór morgen 07:00.");
    }

    @Test
    void whenEvenAFullBatteryIsNotEnoughTheKmShortAreRoundedUpAndTheOwnerIsToPlanAStop() {
        var window = Optional.of(new GridWindow(NIGHT, FRIDAY, new Percent(100)));

        assertThat(map(departure(42.2, window), Language.ENGLISH).detail())
                .endsWith("Even then the drive is 43 km short. Plan a charging stop.");
        assertThat(map(departure(42.2, window), Language.DUTCH).detail())
                .endsWith("Zelfs dan komt de rit 43 km tekort. Plan een laadstop.");
    }

    @Test
    void withoutAWindowNothingIsChargedWhateverTinyEnergyIsLeftAndTheKmShortAreSaidWithoutEvenThen() {
        var advice = new GridAdviceView(SATURDAY, 0.04, 0, 0, true, true, Optional.empty(),
                Optional.of(new Deadline(SATURDAY, at(TODAY.plusDays(1), 7, 0), 120.5)));

        var english = map(advice, Language.ENGLISH);
        var dutch = map(advice, Language.DUTCH);

        assertThat(english.title()).isEqualTo("No charge fits before tomorrow 07:00.");
        assertThat(english.detail()).isEqualTo("The drive is 121 km short. Plan a charging stop.");
        assertThat(dutch.title()).isEqualTo("Laden lukt niet meer vóór morgen 07:00.");
        assertThat(dutch.detail()).isEqualTo("De rit komt 121 km tekort. Plan een laadstop.");
    }
}
