package nl.enadeag.carchargeplanner.engine;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.ConfigFile;
import nl.enadeag.carchargeplanner.engine.config.ConfigProblem;
import nl.enadeag.carchargeplanner.engine.forecast.HttpGet;
import nl.enadeag.carchargeplanner.engine.forecast.HttpGet.Reply;
import nl.enadeag.carchargeplanner.engine.forecast.Recorded;
import nl.enadeag.carchargeplanner.engine.forecast.ReplayHttp;
import nl.enadeag.carchargeplanner.engine.secrets.ApiKeys;
import nl.enadeag.carchargeplanner.engine.secrets.KeyFallback;
import nl.enadeag.carchargeplanner.engine.secrets.NoKeychain;
import nl.enadeag.carchargeplanner.engine.secrets.SecretsFile;
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting;
import nl.enadeag.carchargeplanner.engine.store.FilePrivacy;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EngineInFolderTest {

    private static final PrivateFiles FILES = new PrivateFiles(FilePrivacy.NONE);
    private static final Path EXAMPLE = Path.of("docs", "example-engine.json");
    /** The morning the recorded Open-Meteo answer starts on. */
    private static final Instant NOW = Instant.parse("2026-10-06T07:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    /** The next morning, at eight in the example's home. */
    private static final Instant DEPARTURE = Instant.parse("2026-10-07T06:00:00Z");
    private static final HttpGet SUNNY = ReplayHttp.always(new Reply(200, Recorded.answer("open_meteo_3days.json")));

    @TempDir
    Path folder;

    private Engine inFolder(Instant now) {
        return Engine.inFolder(folder, SUNNY, FILES, apiKeys(), notice -> { }, Clock.fixed(now, ZoneOffset.UTC));
    }

    private Engine inFolder() {
        return inFolder(NOW);
    }

    private ApiKeys apiKeys() {
        return new ApiKeys(new NoKeychain(), new SecretsFile(folder.resolve("secrets.json"), FILES, CLOCK),
                KeyFallback.PRIVATE_FILE, Clock.systemUTC());
    }

    @Test
    void theSettingsFileIsReadFromTheDataFolder() throws IOException, ConfigProblem {
        Files.copy(EXAMPLE, folder.resolve("engine.json"));

        assertThat(inFolder().config()).isEqualTo(new ConfigFile(EXAMPLE, FILES, CLOCK).read());
    }

    @Test
    void aSettingsFileKeptElsewhereIsReadFromThere() throws IOException, ConfigProblem {
        var configFile = folder.resolve("config").resolve("planner.json");
        var data = folder.resolve("data");
        Files.createDirectories(configFile.getParent());
        Files.copy(EXAMPLE, configFile);
        var engine = Engine.inFolder(data, configFile, SUNNY, FILES, apiKeys(), notice -> { },
                CLOCK);

        assertThat(engine.config()).isEqualTo(new ConfigFile(EXAMPLE, FILES, CLOCK).read());
        assertThat(data.resolve("engine.json")).doesNotExist();
    }

    @Test
    void aSettingsFileKeptElsewhereIsSavedThereAndNotInTheDataFolder() throws IOException, ConfigProblem {
        var configFile = folder.resolve("config").resolve("planner.json");
        var data = folder.resolve("data");
        var example = new ConfigFile(EXAMPLE, FILES, CLOCK).read();
        var engine = Engine.inFolder(data, configFile, SUNNY, FILES, apiKeys(), notice -> { },
                CLOCK);

        engine.saveConfig(example);

        assertThat(new ConfigFile(configFile, FILES, CLOCK).read()).isEqualTo(example);
        assertThat(data.resolve("engine.json")).doesNotExist();
    }

    // The away file has no such test: the engine leaves a damaged one as it is, so none can set one aside.
    @Test
    void aSettingsFileSetAsideIsNamedWithTheEnginesClock() throws IOException {
        Files.writeString(folder.resolve("engine.json"), "{oops");

        var aside = inFolder().setConfigAside();

        assertThat(aside).hasFileName("engine.json.damaged-20261006-070000").hasContent("{oops");
    }

    @Test
    void aDamagedCachedForecastIsSetAsideUnderTheEnginesClock() throws IOException {
        Files.copy(EXAMPLE, folder.resolve("engine.json"));
        Files.createDirectories(folder.resolve("forecasts"));
        Files.writeString(folder.resolve("forecasts").resolve("forecast-open-meteo.json"), "{oops");

        inFolder().round(ForecastUse.ASK_PROVIDERS);

        assertThat(folder.resolve("forecasts").resolve("forecast-open-meteo.json.damaged-20261006-070000"))
                .hasContent("{oops");
    }

    @Test
    void aDamagedFileOfTheAnnouncedWindowsIsSetAsideUnderTheEnginesClock() throws IOException {
        var engine = onTheExample(NOW);
        var windowDue = engine.nextNoticeDue(engine.round(ForecastUse.ASK_PROVIDERS)).orElseThrow();
        Files.writeString(folder.resolve("announced.json"), "{oops");

        inFolder(windowDue).round(ForecastUse.ASK_PROVIDERS);

        var at = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);
        assertThat(folder.resolve("announced.json.damaged-" + at.format(windowDue))).hasContent("{oops");
    }

    /** The engine on the example settings. */
    private Engine onTheExample(Instant now) throws IOException {
        Files.copy(EXAMPLE, folder.resolve("engine.json"));
        return inFolder(now);
    }

    @Test
    void anAwayPeriodIsKeptInAwayJson() throws IOException {
        var period = new OneOffAwayPeriod(NOW.plus(Duration.ofHours(2)), NOW.plus(Duration.ofHours(12)));

        inFolder().addAwayPeriod(period);

        assertThat(folder.resolve("away.json")).exists();
        assertThat(inFolder().awayPeriods()).containsExactly(period);
    }

    @Test
    void aRoundKeepsTheForecastAndWhatItToldInTheDataFolder() throws IOException {
        var engine = onTheExample(NOW);

        var outlook = engine.round(ForecastUse.ASK_PROVIDERS);

        assertThat(folder.resolve("forecasts")).isNotEmptyDirectory();

        var windowDue = engine.nextNoticeDue(outlook).orElseThrow();
        inFolder(windowDue).round(ForecastUse.ASK_PROVIDERS);

        assertThat(folder.resolve("announced.json")).exists();
    }

    /**
     * The settings file as 0.9.2 wrote it: the car, the charge levels, charging hours, the efficiency and their
     * typical values.
     */
    private static final String SETTINGS_OF_0_9_2 = """
            {
              "version": 2,
              "system": {
                "latitude": 51.0, "longitude": 5.0, "placeName": "Zonnedorp, Belgium", "timezone": "Europe/Brussels",
                "panels": [{"name": "South roof", "count": 20, "wpPerPanel": 250, "yearPlaced": 2013,
                            "tiltDeg": 35, "azimuthDeg": 0, "systemLosses": 0.14}],
                "house": {"baseloadKw": 0.5},
                "car": {"usableBatteryKwh": 60, "consumptionKwhPer100km": 18, "kmPerDay": 40},
                "charger": {"phases": 1, "minAmps": 6, "maxAmps": 16, "volts": 230, "efficiency": 0.9}
              },
              "planning": {"minimumPct": 30, "targetPct": 80, "margin": 0.85, "importToleranceKwh": 0.2,
                           "minWindowMinutes": 45, "notifyLeadMinutes": 15,
                           "chargingHours": {"start": "06:30", "end": "23:00"}},
              "forecast": {"primary": "open-meteo", "fallback": "", "settings": {}},
              "away": {"recurring": [{"weekday": "THURSDAY", "start": "06:00", "end": "19:00"}]},
              "typical": {"system": ["CAR_CONSUMPTION", "CAR_DAILY_DISTANCE", "CHARGER_EFFICIENCY", "HOUSE_BASELOAD"],
                          "panels": [[]]}
            }
            """;

    @Test
    void theFilesOf092LoadAndPlanAndTheNextSaveDropsWhatIsGone() throws IOException, ConfigProblem {
        Files.writeString(folder.resolve("engine.json"), SETTINGS_OF_0_9_2);
        Files.writeString(folder.resolve("away.json"), """
                {"version": 1, "periods": [{"start": "%s", "end": "%s", "distanceKm": 300}], "tripsConverted": true}"""
                .formatted(DEPARTURE, DEPARTURE.plus(Duration.ofHours(8))));
        Files.writeString(folder.resolve("battery.json"),
                "{\"version\": 1, \"levelPct\": 64.5, \"enteredAt\": \"2026-10-05T19:00:00Z\"}");
        Files.writeString(folder.resolve("battery-checks.json"), "{\"version\": 1, \"checked\": []}");
        Files.writeString(folder.resolve("trips.json"), "{\"version\": 1, \"trips\": []}");
        Files.writeString(folder.resolve("trip-notices.json"), "{\"version\": 1, \"told\": []}");
        var engine = inFolder();

        var outlook = engine.round(ForecastUse.ASK_PROVIDERS);

        assertThat(outlook).isInstanceOfSatisfying(Outlook.Planned.class,
                planned -> assertThat(planned.nextWindow()).isPresent());
        assertThat(engine.awayPeriods())
                .containsExactly(new OneOffAwayPeriod(DEPARTURE, DEPARTURE.plus(Duration.ofHours(8))));
        var config = engine.config();
        assertThat(config.typical().system()).containsExactly(ConfigSetting.HOUSE_BASELOAD);

        engine.saveConfig(config);

        assertThat(Files.readString(folder.resolve("engine.json"))).contains("\"version\" : 3")
                .doesNotContain("car\"", "minimumPct", "targetPct", "chargingHours", "efficiency", "EFFICIENCY", "CAR_");
        assertThat(engine.config()).isEqualTo(config);
        for (var gone : List.of("battery.json", "battery-checks.json", "trips.json", "trip-notices.json")) {
            assertThat(folder.resolve(gone)).doesNotExist();
        }

        engine.addAwayPeriod(new OneOffAwayPeriod(DEPARTURE.plus(Duration.ofDays(1)),
                DEPARTURE.plus(Duration.ofDays(1)).plus(Duration.ofHours(8))));

        assertThat(Files.readString(folder.resolve("away.json"))).doesNotContain("tripsConverted", "distanceKm");
    }
}
