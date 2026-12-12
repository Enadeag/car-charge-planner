package nl.enadeag.carchargeplanner.desktop.settings.form;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TypicalMarksTest {

    private static final Set<ConfigSetting> FOLLOWED = Set.of(ConfigSetting.CHARGER_VOLTAGE,
            ConfigSetting.CHARGER_MIN_CURRENT, ConfigSetting.CHARGER_PHASES);

    private final TypicalMarks typicalMarks = new TypicalMarks();
    private final StringBuilder filled = new StringBuilder();

    TypicalMarksTest() {
        FOLLOWED.forEach(typicalMarks::follow);
    }

    /** Fills the fields as Settings does, with each field telling the typical marks that it changed. */
    private Runnable fill(String what) {
        return () -> {
            filled.append(what);
            FOLLOWED.forEach(typicalMarks::edited);
        };
    }

    @Test
    void loadingMarksTheStoredTypicalValuesOfThisCardOnly() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_VOLTAGE, ConfigSetting.HOUSE_BASELOAD), fill("stored"));

        assertThat(filled).hasToString("stored");
        assertThat(typicalMarks.marked()).containsExactly(ConfigSetting.CHARGER_VOLTAGE);
        assertThat(typicalMarks.isChanged()).isFalse();
    }

    @Test
    void anEditOfTheOwnersTakesItsMarkAway() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_VOLTAGE, ConfigSetting.CHARGER_MIN_CURRENT), fill("stored"));

        typicalMarks.edited(ConfigSetting.CHARGER_VOLTAGE);

        assertThat(typicalMarks.marked()).containsExactly(ConfigSetting.CHARGER_MIN_CURRENT);
        assertThat(typicalMarks.isChanged()).isTrue();
    }

    @Test
    void anEditOfAnUnmarkedFieldChangesNoMark() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_MIN_CURRENT), fill("stored"));

        typicalMarks.edited(ConfigSetting.CHARGER_VOLTAGE);

        assertThat(typicalMarks.marked()).containsExactly(ConfigSetting.CHARGER_MIN_CURRENT);
        assertThat(typicalMarks.isChanged()).isFalse();
    }

    @Test
    void askingForTypicalValuesFillsAndMarksEveryField() {
        typicalMarks.load(Set.of(), fill("stored"));

        typicalMarks.useTypical(fill(", typical"));

        assertThat(filled).hasToString("stored, typical");
        assertThat(typicalMarks.marked()).containsExactlyInAnyOrderElementsOf(FOLLOWED);
        assertThat(typicalMarks.isChanged()).isTrue();
    }

    @Test
    void askingForSomeTypicalValuesMarksTheFollowedOnesOfThemAndKeepsTheOtherMarks() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_PHASES), fill("stored"));

        typicalMarks.useTypical(Set.of(ConfigSetting.CHARGER_VOLTAGE, ConfigSetting.HOUSE_BASELOAD), fill(", typical"));

        assertThat(filled).hasToString("stored, typical");
        assertThat(typicalMarks.marked()).containsExactlyInAnyOrder(ConfigSetting.CHARGER_VOLTAGE,
                ConfigSetting.CHARGER_PHASES);
    }

    @Test
    void afterAFailedFillAnEditCountsAgain() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_MIN_CURRENT), fill("stored"));

        assertThatIllegalStateException().isThrownBy(() -> typicalMarks.useTypical(() -> {
            throw new IllegalStateException("failed");
        }));
        typicalMarks.edited(ConfigSetting.CHARGER_MIN_CURRENT);

        assertThat(typicalMarks.marked()).isEmpty();
    }

    @Test
    void theStoredTypicalSettingsTakeThisCardsMarksInPlaceOfItsOwn() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_VOLTAGE), fill("stored"));
        typicalMarks.edited(ConfigSetting.CHARGER_VOLTAGE);
        typicalMarks.useTypical(fill(", typical"));
        typicalMarks.edited(ConfigSetting.CHARGER_PHASES);

        var applied = typicalMarks.appliedTo(Set.of(ConfigSetting.CHARGER_VOLTAGE, ConfigSetting.HOUSE_BASELOAD));

        assertThat(applied).containsExactlyInAnyOrder(ConfigSetting.HOUSE_BASELOAD, ConfigSetting.CHARGER_VOLTAGE,
                ConfigSetting.CHARGER_MIN_CURRENT);
    }

    @Test
    void loadingAgainMakesTheNewMarksTheStoredOnes() {
        typicalMarks.load(Set.of(ConfigSetting.CHARGER_VOLTAGE), fill("stored"));
        typicalMarks.useTypical(fill(", typical"));

        typicalMarks.load(Set.of(ConfigSetting.CHARGER_PHASES), fill(", saved"));

        assertThat(typicalMarks.isChanged()).isFalse();
        assertThat(typicalMarks.marked()).containsExactly(ConfigSetting.CHARGER_PHASES);
    }
}
