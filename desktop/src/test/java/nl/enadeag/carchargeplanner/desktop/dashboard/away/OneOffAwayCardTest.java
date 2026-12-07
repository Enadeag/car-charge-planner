package nl.enadeag.carchargeplanner.desktop.dashboard.away;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.desktop.Fx;
import nl.enadeag.carchargeplanner.desktop.FxTest;
import nl.enadeag.carchargeplanner.desktop.Keyboard;
import nl.enadeag.carchargeplanner.desktop.Scenes;
import nl.enadeag.carchargeplanner.desktop.VisibleNames;
import nl.enadeag.carchargeplanner.desktop.dashboard.Models;
import nl.enadeag.carchargeplanner.desktop.dashboard.day.DayModel;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import java.time.Duration;
import java.time.InstantSource;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import javafx.application.ColorScheme;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@FxTest
class OneOffAwayCardTest {

    private static final Messages ENGLISH = new Messages(Language.ENGLISH);

    private final List<OneOffAwayPeriod> added = new ArrayList<>();
    private final List<OneOffAwayPeriod> removed = new ArrayList<>();
    private Stage stage;
    private OneOffAwayCard card;

    @AfterEach
    void close() throws Exception {
        Fx.run(() -> stage.close());
    }

    private void show(DayModel day, OneOffAwayModel away) throws Exception {
        show(day, away, Models.CLOCK);
    }

    private void show(DayModel day, OneOffAwayModel away, InstantSource clock) throws Exception {
        Fx.run(() -> {
            card = new OneOffAwayCard(() -> { }, ENGLISH);
            card.onChange(added::add, removed::add, clock);
            card.show(day, away);
            stage = Scenes.show(card, ColorScheme.LIGHT);
        });
    }

    private Button button(String text) throws Exception {
        return Fx.call(() -> card.lookupAll(".button").stream().map(Button.class::cast)
                .filter(button -> text.equals(button.getText()))
                .findFirst().orElseThrow());
    }

    /** The Remove button on the row of this period. */
    private Button removeOf(String period) throws Exception {
        return Fx.call(() -> card.lookupAll(".away-row").stream()
                .filter(row -> Scenes.visibleTexts(row).contains(period))
                .flatMap(row -> Scenes.all(row).stream()).filter(Button.class::isInstance).map(Button.class::cast)
                .findFirst().orElseThrow());
    }

    private void openEntry() throws Exception {
        var add = button(ENGLISH.text(TextKey.ONE_OFF_ADD));
        Fx.run(add::fire);
    }

    private boolean entering() throws Exception {
        return Fx.call(() -> Scenes.reallyVisible(card.editor()));
    }

    @Test
    void theWholeSelectedDayIsAddedByDefault() throws Exception {
        show(Models.CLOUDY_TOMORROW, Models.AWAY);

        openEntry();
        Fx.run(() -> card.editor().save());

        assertThat(added).containsExactly(OneOffAwayPeriod.allDay(Models.TODAY.plusDays(1), Models.BRUSSELS));
        assertThat(entering()).isFalse();
    }

    @Test
    void partOfTheDayIsAddedBetweenTheTypedTimes() throws Exception {
        show(Models.GRID_SUNDAY, Models.AWAY);

        openEntry();
        Fx.run(() -> {
            card.editor().enterTimes("9:15", "17:45");
            card.editor().save();
        });

        assertThat(added).containsExactly(OneOffAwayPeriod.on(Models.TODAY.plusDays(2), LocalTime.of(9, 15),
                LocalTime.of(17, 45), Models.BRUSSELS));
    }

    @ParameterizedTest
    @CsvSource({
        "16:00, 10:00, ONE_OFF_END_BEFORE_START",
        "10:00, 10:00, ONE_OFF_END_BEFORE_START",
        "ten, 12:00, PROBLEM_NOT_A_TIME",
        "10:00, 24:00, PROBLEM_NOT_A_TIME",
        "06:00, 07:00, ONE_OFF_PASSED",
    })
    void aPeriodThatCannotBeIsNotSavedAndTheEntrySaysWhy(String start, String end, TextKey why) throws Exception {
        show(Models.SUNNY_TODAY, Models.AWAY); // made at 08:12

        openEntry();
        Fx.run(() -> {
            card.editor().enterTimes(start, end);
            card.editor().save();
        });

        assertThat(added).isEmpty();
        assertThat(entering()).isTrue();
        assertThat(Fx.call(() -> card.editor().problem())).isEqualTo(ENGLISH.text(why));
    }

    @Test
    void aPeriodThatHasEndedByTheTimeOfSavingIsRefusedAlthoughThePlanIsOlder() throws Exception {
        var madeAt = Models.TODAY.atTime(10, 0).atZone(Models.BRUSSELS).toInstant();
        var plan = new OneOffAwayModel(Models.BRUSSELS, List.of());
        show(Models.SUNNY_TODAY, plan, InstantSource.fixed(madeAt.plus(Duration.ofMinutes(10))));

        openEntry();
        Fx.run(() -> {
            card.editor().enterTimes("09:00", "10:05");
            card.editor().save();
        });

        assertThat(added).isEmpty();
        assertThat(entering()).isTrue();
        assertThat(Fx.call(() -> card.editor().problem())).isEqualTo(ENGLISH.text(TextKey.ONE_OFF_PASSED));
    }

    @Test
    void enterOnTheChoiceOfTheDaySavesThePeriod() throws Exception {
        show(Models.CLOUDY_TOMORROW, Models.AWAY);
        openEntry(); // the focus is on "All day"

        Keyboard.press(KeyCode.ENTER);

        assertThat(added).containsExactly(OneOffAwayPeriod.allDay(Models.TODAY.plusDays(1), Models.BRUSSELS));
    }

    @Test
    void aRefusedPeriodTakesTheFocusToItsTimeAndSaysWhy() throws Exception {
        show(Models.CLOUDY_TOMORROW, Models.AWAY);
        openEntry();
        Fx.run(() -> card.editor().enterTimes("16:00", "10:00"));

        Keyboard.press(KeyCode.ENTER);

        assertThat(added).isEmpty();
        var focused = Fx.call(() -> stage.getScene().getFocusOwner());
        assertThat(Fx.call(() -> VisibleNames.of(focused))).isEqualTo(ENGLISH.text(TextKey.AWAY_FROM));
        assertThat(Fx.call(() -> card.editor().problem())).isEqualTo(ENGLISH.text(TextKey.ONE_OFF_END_BEFORE_START));
    }

    @Test
    void escapeClosesTheEntryWithoutSaving() throws Exception {
        show(Models.SUNNY_TODAY, Models.AWAY);
        openEntry();

        Fx.run(() -> card.editor().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false,
                false, false)));

        assertThat(entering()).isFalse();
        assertThat(added).isEmpty();
    }

    @Test
    void theEntryStaysOpenThroughANewPlanForTheSameDayAndClosesOnAnotherDay() throws Exception {
        show(Models.SUNNY_TODAY, Models.AWAY);
        openEntry();

        Fx.run(() -> card.show(Models.SUNNY_TODAY, Models.AWAY));
        assertThat(entering()).isTrue();

        Fx.run(() -> card.show(Models.CLOUDY_TOMORROW, Models.AWAY));
        assertThat(entering()).isFalse();
    }

    @Test
    void eachComingPeriodIsListedAndItsRemoveButtonRemovesIt() throws Exception {
        show(Models.SUNNY_TODAY, Models.AWAY);

        assertThat(Fx.call(() -> Scenes.visibleTexts(card))).contains("Tomorrow, all day", "Sun 5 Jul, 10:00 – 16:30");
        var remove = removeOf("Sun 5 Jul, 10:00 – 16:30");
        Fx.run(remove::fire);

        assertThat(removed).containsExactly(Models.AWAY_SUNDAY);
    }

    @Test
    void withoutComingPeriodsTheCardSaysThereAreNone() throws Exception {
        show(Models.SUNNY_TODAY, new OneOffAwayModel(Models.BRUSSELS, List.of()));

        assertThat(Fx.call(() -> Scenes.visibleTexts(card))).contains(ENGLISH.text(TextKey.ONE_OFF_NONE));
    }

    @Test
    void aDistanceIsAddedWithThePeriodAndOnlyWholeKmWithinTheBoundsAreSaved() throws Exception {
        show(Models.GRID_SUNDAY, Models.AWAY);

        openEntry();
        Fx.run(() -> {
            card.editor().enterDistance("30.5");
            card.editor().save();
        });
        assertThat(added).isEmpty();
        assertThat(Fx.call(() -> card.editor().problem())).isEqualTo(ENGLISH.text(TextKey.ONE_OFF_DISTANCE_NOT_WHOLE));

        Fx.run(() -> {
            card.editor().enterDistance("20001");
            card.editor().save();
        });
        assertThat(added).isEmpty();
        assertThat(Fx.call(() -> card.editor().problem()))
                .isEqualTo(ENGLISH.text(TextKey.ONE_OFF_DISTANCE_OUT_OF_RANGE, "20,000"));

        Fx.run(() -> {
            card.editor().enterDistance("300");
            card.editor().save();
        });
        assertThat(added).containsExactly(
                OneOffAwayPeriod.allDay(Models.TODAY.plusDays(2), Models.BRUSSELS).withDistance(300));
        assertThat(entering()).isFalse();
    }

    @Test
    void anEntryOpenedAgainStartsWithoutTheEarlierDistance() throws Exception {
        show(Models.GRID_SUNDAY, Models.AWAY);

        openEntry();
        Fx.run(() -> {
            card.editor().enterDistance("300");
            card.editor().save();
        });
        openEntry();
        Fx.run(() -> card.editor().save());

        assertThat(added).last().isEqualTo(OneOffAwayPeriod.allDay(Models.TODAY.plusDays(2), Models.BRUSSELS));
    }
}
