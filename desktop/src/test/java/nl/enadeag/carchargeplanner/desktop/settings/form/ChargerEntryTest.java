package nl.enadeag.carchargeplanner.desktop.settings.form;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.engine.config.Charger;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting;
import org.junit.jupiter.api.Test;

class ChargerEntryTest {

    @Test
    void whatThePageShowsMakesTheSameChargerAgain() {
        assertThat(ChargerEntry.of(Charger.TYPICAL).charger()).isEqualTo(Charger.TYPICAL);
    }

    @Test
    void aValueTheChargerRefusesNamesItsSetting() {
        assertThatThrownBy(() -> new ChargerEntry(Phases.ONE, 16, 10, 230).charger())
                .isInstanceOfSatisfying(InvalidSetting.class, refused -> {
                    assertThat(refused.setting()).isEqualTo(ConfigSetting.CHARGER_MAX_CURRENT);
                    assertThat(refused.rule()).isEqualTo(InvalidSetting.Rule.BELOW_MINIMUM_CURRENT);
                });
    }
}
