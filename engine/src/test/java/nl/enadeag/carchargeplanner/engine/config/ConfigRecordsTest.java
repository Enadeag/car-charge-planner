package nl.enadeag.carchargeplanner.engine.config;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.engine.away.WeeklyAwayPeriod;
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** What the config records offer beside their checks: the copies with one part changed, and the lookups. */
class ConfigRecordsTest {

    private static final PlaceName BRUSSELS = new PlaceName("Brussels, Belgium");
    private static final HomeSystem SYSTEM = new HomeSystem(new Coordinates(50.8503, 4.3517), Optional.of(BRUSSELS),
            ZoneId.of("Europe/Brussels"), List.of(PanelArray.TYPICAL), House.TYPICAL, Car.TYPICAL, Charger.TYPICAL);
    private static final EngineConfig CONFIG = new EngineConfig(SYSTEM, PlanningPreferences.RECOMMENDED,
            new ForecastSelection(new ProviderId("open-meteo"), Optional.empty(), Map.of()), WeeklyAwaySchedule.NONE,
            TypicalValues.NONE);

    @Test
    void eachWithMethodChangesItsOwnPartOnly() {
        var panels = List.of(new PanelArray("East", 3, 20, -90, 0.1), new PanelArray("West", 3, 20, 90, 0.1));
        var house = new House(0.3);
        var car = new Car(77, 16, 50);
        var charger = new Charger(Phases.THREE, 6, 32, 230, 0.95);

        assertThat(SYSTEM.withPanels(panels)).isEqualTo(new HomeSystem(SYSTEM.location(), Optional.of(BRUSSELS),
                SYSTEM.timezone(), panels, SYSTEM.house(), SYSTEM.car(), SYSTEM.charger()));
        assertThat(SYSTEM.withHouseAndCar(house, car)).isEqualTo(new HomeSystem(SYSTEM.location(),
                Optional.of(BRUSSELS), SYSTEM.timezone(), SYSTEM.panels(), house, car, SYSTEM.charger()));
        assertThat(SYSTEM.withCharger(charger)).isEqualTo(new HomeSystem(SYSTEM.location(), Optional.of(BRUSSELS),
                SYSTEM.timezone(), SYSTEM.panels(), SYSTEM.house(), SYSTEM.car(), charger));

        var forecast = new ForecastSelection(new ProviderId("forecast-solar"), Optional.of(new ProviderId("open-meteo")),
                Map.of());
        var away = new WeeklyAwaySchedule(List.of(new WeeklyAwayPeriod(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(17, 0))));
        assertThat(CONFIG.withForecast(forecast)).isEqualTo(new EngineConfig(SYSTEM, CONFIG.planning(), forecast,
                WeeklyAwaySchedule.NONE, TypicalValues.NONE));
        assertThat(CONFIG.withAway(away)).isEqualTo(new EngineConfig(SYSTEM, CONFIG.planning(), CONFIG.forecast(), away,
                TypicalValues.NONE));
    }

    @Test
    void anotherLocationSaysWhatBecomesOfThePlaceName() {
        var lisbon = new Coordinates(38.7223, -9.1393);
        var zone = ZoneId.of("Europe/Lisbon");
        var named = new PlaceName("Lisbon, Portugal");

        var typed = SYSTEM.withUnnamedLocation(lisbon, zone);
        var chosen = SYSTEM.withPlace(lisbon, zone, named);

        assertThat(typed.place()).isEmpty();
        assertThat(typed.location()).isEqualTo(lisbon);
        assertThat(typed.timezone()).isEqualTo(zone);
        assertThat(chosen.place()).contains(named);
        assertThat(chosen.location()).isEqualTo(lisbon);
        assertThat(chosen.timezone()).isEqualTo(zone);
        assertThat(typed.withPanels(SYSTEM.panels())).isEqualTo(typed);
    }

    @Test
    void aProvidersSettingsAreKeptAndAnotherHasNone() {
        var openMeteo = new ProviderId("open-meteo");
        var selection = new ForecastSelection(openMeteo, Optional.empty(), Map.of(openMeteo, Map.of("base_url", "x")));

        assertThat(selection.settings()).isEqualTo(Map.of(openMeteo, Map.of("base_url", "x")));
        assertThat(selection.settingsOf(openMeteo)).isEqualTo(Map.of("base_url", "x"));
        assertThat(selection.settingsOf(new ProviderId("forecast-solar"))).isEmpty();
    }

    @Test
    void anArrayTheTypicalValuesDoNotReachHasNone() {
        var typical = new TypicalValues(Set.of(), List.of(Set.of(ConfigSetting.PANEL_SIZE)));

        assertThat(typical.ofPanel(0)).containsExactly(ConfigSetting.PANEL_SIZE);
        assertThat(typical.ofPanel(1)).isEmpty();
    }
}
