package nl.enadeag.carchargeplanner.desktop.settings.form;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.desktop.settings.form.PlanningEntry.Checked;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences;
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting;
import java.time.Duration;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class PlanningEntryTest {

    private static final Messages ENGLISH = new Messages(Language.ENGLISH);
    private static final Duration FIFTEEN = Duration.ofMinutes(15);
    private static final Function<InvalidSetting, String> SAY = refused -> ProblemTexts.of(refused.rule(), ENGLISH);

    @Test
    void thePageShowsTheMarginAsAPercentageAndTheDurationsInMinutes() {
        assertThat(PlanningEntry.of(PlanningPreferences.RECOMMENDED)).isEqualTo(new PlanningEntry(85, 0.2, 45, FIFTEEN));
    }

    @Test
    void whatThePageShowsMakesTheSamePreferencesAgain() {
        assertThat(PlanningEntry.of(PlanningPreferences.RECOMMENDED).check(SAY))
                .isEqualTo(new Checked.Accepted(PlanningPreferences.RECOMMENDED));
    }

    @Test
    void aLeadThatNoChoiceOffersIsNoEntry() {
        assertThatThrownBy(() -> new PlanningEntry(85, 0.2, 45, Duration.ofMinutes(-5)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlanningEntry(85, 0.2, 45, Duration.ofSeconds(90)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMarginAbove100IsRefusedAtItsFieldWithWhatItsFieldSays() {
        assertThat(new PlanningEntry(101, 0.2, 45, FIFTEEN)
                .check(refused -> refused.setting() + " " + refused.rule()))
                .isEqualTo(new Checked.Refused(ConfigSetting.PLANNING_MARGIN, "PLANNING_MARGIN OUT_OF_RANGE"));
    }
}
