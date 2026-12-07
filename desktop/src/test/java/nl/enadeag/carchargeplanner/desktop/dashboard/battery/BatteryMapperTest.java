package nl.enadeag.carchargeplanner.desktop.dashboard.battery;

import static nl.enadeag.carchargeplanner.desktop.dashboard.PlannedDays.TWO_DAYS;
import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.Outlook;
import nl.enadeag.carchargeplanner.engine.config.Percent;
import nl.enadeag.carchargeplanner.engine.dashboard.BatteryLevels;
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay;
import nl.enadeag.carchargeplanner.engine.dashboard.DayChart;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BatteryMapperTest {

    private static final Messages ENGLISH = new Messages(Language.ENGLISH);
    private static final LocalDate TOMORROW = LocalDate.of(2026, 7, 4);
    private static final DayChart CHART = new DayChart(6, 20, 1, List.of(), 0, List.of(), Optional.empty(), List.of(),
            Optional.empty());

    private static BatteryModel map(Outlook.Planned planned, int day, Messages messages) {
        var dashboard = planned.dashboard(List.of());
        return new BatteryMapper(messages).map(dashboard.days().get(day), dashboard.levels());
    }

    @Test
    void todaysBatteryIsNowAndCanBeEntered() {
        var battery = map(TWO_DAYS, 0, ENGLISH);

        assertThat(battery).isEqualTo(new BatteryModel(50, 74, 30, 80, "50 → 74%", "min 30%", "target 80%", "", true));
    }

    @Test
    void anotherDaysBatteryIsAtItsStartAndCannotBeEntered() {
        var battery = map(TWO_DAYS, 1, ENGLISH);

        assertThat(battery.editable()).isFalse();
        assertThat(battery.levelPct()).isEqualTo(62);
    }

    @Test
    void inDutchTheWordsAreDutch() {
        var battery = map(TWO_DAYS, 1, new Messages(Language.DUTCH));

        assertThat(battery.minimumText()).isEqualTo("min. 30%");
    }

    @Test
    void aDepartureDayTellsTheLevelAtTheDepartureAndAnotherDayDoesNot() {
        var dashboard = TWO_DAYS.dashboard(List.of());
        var plain = dashboard.days().get(0);
        var departure = new DashboardDay(plain.name(), plain.main(), plain.later(), plain.noWindow(),
                new BatteryLevels(plain.battery().startPct(), plain.battery().afterPct(), Optional.of(new Percent(85))),
                plain.assumedLevel(), plain.chart());

        assertThat(new BatteryMapper(ENGLISH).map(departure, dashboard.levels()).departure())
                .isEqualTo("85% at the departure");
        assertThat(new BatteryMapper(new Messages(Language.DUTCH)).map(departure, dashboard.levels()).departure())
                .isEqualTo("85% bij vertrek");
        assertThat(new BatteryMapper(ENGLISH).map(plain, dashboard.levels()).departure()).isEmpty();
    }
}
