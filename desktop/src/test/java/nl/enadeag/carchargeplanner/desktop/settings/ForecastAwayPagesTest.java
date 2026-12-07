package nl.enadeag.carchargeplanner.desktop.settings;

import static org.assertj.core.api.Assertions.assertThat;

import nl.enadeag.carchargeplanner.LogCapture;
import nl.enadeag.carchargeplanner.desktop.Fx;
import nl.enadeag.carchargeplanner.desktop.FxTest;
import nl.enadeag.carchargeplanner.desktop.Scenes;
import nl.enadeag.carchargeplanner.desktop.app.Background;
import nl.enadeag.carchargeplanner.desktop.settings.page.Category;
import nl.enadeag.carchargeplanner.desktop.settings.page.Fold;
import nl.enadeag.carchargeplanner.desktop.settings.store.SettingsStorage;
import nl.enadeag.carchargeplanner.desktop.system.PosixFilePrivacy;
import nl.enadeag.carchargeplanner.desktop.text.Language;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.away.WeeklyAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.ConfigFile;
import nl.enadeag.carchargeplanner.engine.config.EngineConfig;
import nl.enadeag.carchargeplanner.engine.config.ForecastSelection;
import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import nl.enadeag.carchargeplanner.engine.forecast.FakeProvider;
import nl.enadeag.carchargeplanner.engine.forecast.ProviderError;
import nl.enadeag.carchargeplanner.engine.forecast.SettingFormat;
import nl.enadeag.carchargeplanner.engine.forecast.SettingSpec;
import nl.enadeag.carchargeplanner.engine.forecast.SunnyDays;
import nl.enadeag.carchargeplanner.engine.secrets.LockableKeychain;
import nl.enadeag.carchargeplanner.engine.secrets.MemoryKeychain;
import nl.enadeag.carchargeplanner.engine.secrets.NoKeychain;
import nl.enadeag.carchargeplanner.engine.secrets.KeyChanges;
import nl.enadeag.carchargeplanner.engine.secrets.KeychainException;
import nl.enadeag.carchargeplanner.engine.secrets.Secrets;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** The forecast providers with their keys, the weekly away periods, and running set-up again. */
@FxTest
class ForecastAwayPagesTest {

    private static final PrivateFiles FILES = new PrivateFiles(new PosixFilePrivacy());

    private static final Clock CLOCK = Clock.systemUTC();

    private static final ProviderId OPEN_METEO = new ProviderId("open-meteo");
    private static final ProviderId FORECAST_SOLAR = new ProviderId("forecast-solar");

    @TempDir
    Path folder;

    private SettingsFixture settings;

    @AfterEach
    void close() throws Exception {
        settings.close();
    }

    private static FakeProvider provider(String id, String name) {
        var settings = List.of(new SettingSpec("api_key", "API key", "", true, true));
        return new FakeProvider(FakeProvider.info(id, name, settings),
                FakeProvider.steps(SunnyDays.days(LocalDate.now(SunnyDays.TZ), 3, 4.0)));
    }

    private SettingsView open() throws Exception {
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(provider("open-meteo", "Open-Meteo"), provider("forecast-solar", "Forecast.Solar")));
        return settings.open();
    }

    private EngineConfig stored() throws Exception {
        return new ConfigFile(settings.configPath, FILES, CLOCK).read();
    }

    private <T> List<T> all(SettingsView view, Class<T> type) {
        return view.pages().stream().flatMap(page -> Scenes.all(page.view()).stream())
                .filter(type::isInstance).map(type::cast).toList();
    }

    private Button button(SettingsView view, TextKey text) {
        return all(view, Button.class).stream().filter(button -> button.getText().equals(settings.messages.text(text)))
                .findFirst().orElseThrow();
    }

    @Test
    void aKeyGoesToTheKeyStoreAndTheChoiceToTheConfigFile() throws Exception {
        var view = open();

        Fx.call(() -> {
            settings.choose(view, TextKey.FIELD_FALLBACK, Optional.empty());
            ((TextInputControl) SettingsFixture.field(view, "API key")).setText(" secret-key\n");
            return SettingsFixture.save(view);
        });

        assertThat(stored().forecast().fallback()).isEmpty();
        assertThat(settings.engine.storedApiKeys().of(OPEN_METEO)).isEqualTo(Map.of("api_key", "secret-key"));
        assertThat(Files.readString(settings.configPath)).doesNotContain("secret-key");
    }

    @Test
    void aSaveThatPutsTheKeysInTheFileSaysSo() throws Exception {
        var view = open();

        Fx.call(() -> {
            ((TextInputControl) SettingsFixture.field(view, "API key")).setText("secret-key");
            return SettingsFixture.save(view);
        });

        assertThat(Fx.call(() -> Scenes.visibleTexts(view))).contains(settings.messages.text(
                TextKey.SETTINGS_SAVED_IN_FILE, folder.resolve("secrets.json").toString()))
                .doesNotContain(settings.messages.text(TextKey.SETTINGS_SAVED));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aFileThatCannotBeRemovedAfterASaveIntoTheKeychainIsLeftAsItWasAndTheStatusSaysSo() throws Exception {
        var secrets = folder.resolve("secrets.json");
        Files.writeString(secrets, "{\"open-meteo\": {\"api_key\": \"OM-SECRET-1\"}}");
        Files.setPosixFilePermissions(secrets, PosixFilePermissions.fromString("rw-------"));
        // the folder is read-only from the index's write until the index is read for the second time after it, after
        // its read-back: then the save has tried to remove the file and reads the keys again, so only the removal fails
        var indexReads = new AtomicInteger(-1);
        var keychain = new MemoryKeychain() {
            @Override
            public void write(String name, String value) throws KeychainException {
                super.write(name, value);
                if (name.equals("index")) {
                    indexReads.set(0);
                    setMode("r-x------");
                }
            }

            @Override
            public Optional<String> read(String name) throws KeychainException {
                if (name.equals("index") && indexReads.get() >= 0 && indexReads.incrementAndGet() == 2) {
                    setMode("rwx------");
                }
                return super.read(name);
            }
        };
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(provider("open-meteo", "Open-Meteo"), provider("forecast-solar", "Forecast.Solar")), keychain,
                new Background(Runnable::run, Runnable::run));
        var view = settings.open();
        var before = Files.readString(secrets);

        boolean saved;
        try {
            saved = Fx.call(() -> {
                ((TextInputControl) SettingsFixture.field(view, "API key")).setText("OM-NEW");
                return SettingsFixture.save(view);
            });
        } finally {
            setMode("rwx------");
        }

        assertThat(saved).isTrue();
        assertThat(keychain.entries).containsEntry("forecast/open-meteo/api_key", "OM-NEW");
        assertThat(secrets).hasContent(before);
        assertThat(Fx.call(() -> Scenes.visibleTexts(view))).contains(
                settings.messages.text(TextKey.SETTINGS_SAVED_FILE_LEFT, secrets.toString()));
    }

    private void setMode(String mode) {
        try {
            Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString(mode));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void aLockedKeychainShowsEmptyKeysWithANoteAndASaveOfAnotherValueLeavesTheKeysAlone() throws Exception {
        var keychain = new LockableKeychain();
        keychain.entries.put("index", "[\"forecast/open-meteo/api_key\"]");
        keychain.entries.put("forecast/open-meteo/api_key", "OM-SECRET-1");
        keychain.locked = true;
        var before = Map.copyOf(keychain.entries);
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(provider("open-meteo", "Open-Meteo"), provider("forecast-solar", "Forecast.Solar")), keychain,
                new Background(Runnable::run, Runnable::run));
        var view = settings.open();
        Fx.run(() -> view.show(Category.FORECAST));

        assertThat(Fx.call(() -> Scenes.visibleTexts(view))).contains(settings.messages.text(TextKey.KEYS_PROBLEM)
                + " " + settings.messages.text(TextKey.KEYS_IN_KEYCHAIN));
        assertThat(Fx.call(() -> ((TextInputControl) SettingsFixture.field(view, "API key")).getText())).isEmpty();

        var saved = Fx.call(() -> {
            settings.choose(view, TextKey.FIELD_FALLBACK, Optional.empty());
            return SettingsFixture.save(view);
        });

        assertThat(saved).isTrue();
        assertThat(stored().forecast().fallback()).isEmpty();
        assertThat(keychain.entries).isEqualTo(before);
        assertThat(folder.resolve("secrets.json")).doesNotExist();
    }

    @Test
    void aServerAddressAKeyMayNotGoToAndAKeyWithOtherCharactersAreRefusedWhenSaved() throws Exception {
        var checked = new FakeProvider(FakeProvider.info("open-meteo", "Open-Meteo", List.of(
                        new SettingSpec("base_url", "Server address", "", true, false, SettingFormat.SERVER_ADDRESS),
                        new SettingSpec("api_key", "API key", "", true, true, SettingFormat.LETTERS_AND_DIGITS))),
                FakeProvider.steps(SunnyDays.days(LocalDate.now(SunnyDays.TZ), 3, 4.0)));
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(checked, provider("forecast-solar", "Forecast.Solar")));
        var view = settings.open();
        var address = (TextInputControl) SettingsFixture.field(view, "Server address");
        var key = (TextInputControl) SettingsFixture.field(view, "API key");

        boolean saved = Fx.call(() -> {
            address.setText("http://localhost@evil.example");
            key.setText("my-key/../x");
            return SettingsFixture.save(view);
        });

        assertThat(saved).isFalse();
        assertThat(Fx.call(() -> SettingsFixture.shownWith(address)))
                .contains(settings.messages.text(TextKey.PROBLEM_SERVER_ADDRESS));
        assertThat(Fx.call(() -> SettingsFixture.shownWith(key)))
                .contains(settings.messages.text(TextKey.PROBLEM_LETTERS_AND_DIGITS));
        assertThat(settings.engine.storedApiKeys().of(OPEN_METEO)).isEmpty();

        boolean savedAfterwards = Fx.call(() -> {
            address.setText("http://[::1]:8080/");
            key.setText("MyKey42");
            return SettingsFixture.save(view);
        });

        assertThat(savedAfterwards).isTrue();
        assertThat(settings.engine.storedApiKeys().of(OPEN_METEO)).isEqualTo(Map.of("api_key", "MyKey42"));
        assertThat(stored().forecast().settingsOf(OPEN_METEO)).containsEntry("base_url", "http://[::1]:8080/");
    }

    @Test
    void aSaveMarksTheRefusedValuesOfThePrimaryAndTheFallbackProviderAlike() throws Exception {
        var withAddress = List.of(
                new SettingSpec("base_url", "Server address", "", true, false, SettingFormat.SERVER_ADDRESS));
        var steps = FakeProvider.steps(SunnyDays.days(LocalDate.now(SunnyDays.TZ), 3, 4.0));
        settings = new SettingsFixture(folder, Language.ENGLISH, List.of(
                new FakeProvider(FakeProvider.info("open-meteo", "Open-Meteo", withAddress), steps),
                new FakeProvider(FakeProvider.info("forecast-solar", "Forecast.Solar", withAddress), steps)));
        var view = settings.open();
        var address = settings.messages.text(TextKey.PROVIDER_BASE_URL);
        var primary = (TextInputControl) onCard(view, "Open-Meteo", address);
        var fallback = (TextInputControl) onCard(view, "Forecast.Solar", address);
        var problem = settings.messages.text(TextKey.PROBLEM_SERVER_ADDRESS);

        boolean saved = Fx.call(() -> {
            primary.setText("http://localhost@evil.example");
            fallback.setText("http://localhost@evil.example");
            return SettingsFixture.save(view);
        });

        assertThat(saved).isFalse();
        assertThat(Fx.call(() -> SettingsFixture.shownWith(primary))).contains(problem);
        assertThat(Fx.call(() -> SettingsFixture.shownWith(fallback))).contains(problem);

        Fx.run(() -> {
            fallback.setText("http://[::1]:8080/");
            SettingsFixture.save(view);
        });

        assertThat(Fx.call(() -> SettingsFixture.shownWith(primary))).contains(problem);
        assertThat(Fx.call(() -> SettingsFixture.shownWith(fallback))).as("the fixed fallback is marked no more")
                .doesNotContain(problem);
    }

    @Test
    void theFallbackCannotBeThePrimary() throws Exception {
        var view = open();

        boolean saved = Fx.call(() -> {
            settings.choose(view, TextKey.FIELD_PRIMARY, FORECAST_SOLAR);
            return SettingsFixture.save(view);
        });

        assertThat(saved).isFalse();
        assertThat(Fx.call(view::shown)).isEqualTo(Category.FORECAST);
        assertThat(Fx.call(() -> SettingsFixture.shownWith(settings.control(view, TextKey.FIELD_FALLBACK))))
                .startsWith(settings.messages.text(TextKey.PROBLEM_SAME_AS_PRIMARY));
        assertThat(stored().forecast().primary()).isEqualTo(OPEN_METEO);
    }

    @Test
    void thePageSaysWhereTheKeysAreKept() throws Exception {
        var view = open();
        Fx.run(() -> view.show(Category.FORECAST));

        assertThat(Fx.call(() -> Scenes.visibleTexts(view))).contains(
                settings.messages.text(TextKey.KEYS_IN_FILE, folder.resolve("secrets.json").toString()));
    }

    @Test
    void keysThatCannotBeReadAreSaidInTheOwnersLanguageAndTheEnginesWordsGoToTheLog() throws Exception {
        Files.writeString(folder.resolve("secrets.json"), "not json");
        settings = new SettingsFixture(folder, Language.DUTCH, List.of(provider("open-meteo", "Open-Meteo")));

        try (var log = LogCapture.of(SettingsStorage.class)) {
            var view = settings.open();
            Fx.run(() -> view.show(Category.FORECAST));

            var note = settings.messages.text(TextKey.KEYS_PROBLEM) + " "
                    + settings.messages.text(TextKey.KEYS_IN_FILE, folder.resolve("secrets.json").toString());
            assertThat(Fx.call(() -> Scenes.visibleTexts(view))).contains(note);
            assertThat(log.lines()).anySatisfy(line -> assertThat(line)
                    .startsWith("WARNING The API keys could not be read for Settings: ").contains("secrets.json"));
        }
    }

    @Test
    void theTestAsksTheProviderWithWhatIsEntered() throws Exception {
        var view = open();
        Fx.run(() -> view.show(Category.FORECAST));

        Fx.run(() -> {
            ((TextInputControl) SettingsFixture.field(view, "API key")).setText("typed-key");
            all(view, Button.class).stream()
                    .filter(button -> button.getText().equals(settings.messages.text(TextKey.PROVIDER_TEST)))
                    .findFirst().orElseThrow().fire();
        });

        SettingsFixture.waitFor(() -> Scenes.visibleTexts(view).stream()
                .anyMatch(text -> text.startsWith(settings.messages.text(TextKey.PROVIDER_WORKS, 3).substring(0, 5))));
        assertThat(settings.engine.storedApiKeys().of(OPEN_METEO)).as("nothing saved").isEmpty();
    }

    @Test
    void editingAProvidersValueDropsTheResultOfItsTest() throws Exception {
        var view = open();
        Fx.run(() -> view.show(Category.FORECAST));
        var works = settings.messages.text(TextKey.PROVIDER_WORKS, 3).substring(0, 5);
        Fx.run(() -> button(view, TextKey.PROVIDER_TEST).fire());
        SettingsFixture.waitFor(() -> Scenes.visibleTexts(view).stream().anyMatch(text -> text.startsWith(works)));

        Fx.run(() -> ((TextInputControl) SettingsFixture.field(view, "API key")).setText("another-key"));

        assertThat(Fx.call(() -> Scenes.visibleTexts(view).stream().anyMatch(text -> text.startsWith(works))))
                .as("the result was for the earlier key").isFalse();
    }

    @Test
    void editingAValueWhileItsTestIsAskingDropsTheTestAndTheLateAnswerIsNotShown() throws Exception {
        var held = new BusyScreens.Held();
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(provider("open-meteo", "Open-Meteo"), provider("forecast-solar", "Forecast.Solar")),
                new NoKeychain(), held.background);
        var view = settings.open();
        Fx.run(held::runAll);
        Fx.run(() -> view.show(Category.FORECAST));
        var works = settings.messages.text(TextKey.PROVIDER_WORKS, 3).substring(0, 5);
        var test = Fx.call(() -> button(view, TextKey.PROVIDER_TEST));
        Fx.run(test::fire);
        assertThat(Fx.call(test::isDisabled)).as("asking").isTrue();

        Fx.run(() -> ((TextInputControl) SettingsFixture.field(view, "API key")).setText("another-key"));

        assertThat(Fx.call(test::isDisabled)).as("the Test button is usable again after the edit").isFalse();
        Fx.run(held::runAll);
        assertThat(Fx.call(() -> Scenes.visibleTexts(view).stream().anyMatch(text -> text.startsWith(works))))
                .as("the late answer was for the earlier key").isFalse();
        assertThat(Fx.call(test::isDisabled)).as("the late answer leaves the button alone").isFalse();
    }

    /** The folds on the Forecast page, in the order of the cards shown. */
    private static List<Fold> folds(SettingsView view) {
        return view.pages().stream().filter(page -> page.category() == Category.FORECAST)
                .flatMap(page -> Scenes.all(page.view()).stream())
                .filter(Fold.class::isInstance).map(Fold.class::cast).toList();
    }

    /** The field this name is the label of, on the card under the provider's title. */
    private static Node onCard(SettingsView view, String provider, String name) {
        return view.pages().stream().flatMap(page -> Scenes.all(page.view()).stream())
                .filter(node -> node.getStyleClass().contains("settings-card") && node instanceof Parent card
                        && card.getChildrenUnmodifiable().stream().anyMatch(child -> child instanceof Label title
                                && title.getStyleClass().contains("card-title") && provider.equals(title.getText())))
                .flatMap(card -> Scenes.all(card).stream())
                .filter(node -> SettingsFixture.named(node, name))
                .findFirst().orElseThrow(() -> new AssertionError("no field " + name + " for " + provider));
    }

    private static Button row(Fold fold) {
        return Scenes.all(fold).stream().filter(Button.class::isInstance).map(Button.class::cast).findFirst()
                .orElseThrow();
    }

    private static List<Boolean> open(List<Fold> folds) {
        return folds.stream().map(Fold::isOpen).toList();
    }

    private static FakeProvider withAddressAndKey() {
        return new FakeProvider(FakeProvider.info("open-meteo", "Open-Meteo", List.of(
                        new SettingSpec("base_url", "Server address", "", true, false, SettingFormat.SERVER_ADDRESS),
                        new SettingSpec("api_key", "API key", "", true, true))),
                FakeProvider.steps(SunnyDays.days(LocalDate.now(SunnyDays.TZ), 3, 4.0)));
    }

    @Test
    void theKeysFoldAwayClosedWhileNothingIsStoredWithTheTestOutside() throws Exception {
        var view = open();
        Fx.run(() -> view.show(Category.FORECAST));
        var key = onCard(view, "Open-Meteo", "API key");

        var folds = Fx.call(() -> folds(view));

        assertThat(Fx.call(() -> open(folds))).containsExactly(false, false);
        assertThat(Fx.call(() -> Scenes.reallyVisible(key))).isFalse();
        assertThat(Fx.call(() -> all(view, Button.class).stream()
                .filter(button -> button.getText().equals(settings.messages.text(TextKey.PROVIDER_TEST)))
                .filter(Scenes::reallyVisible).count())).isEqualTo(2);
        assertThat(Fx.call(() -> folds.stream().map(Fold::name).toList())).containsExactly("API key", "API key");

        Fx.run(() -> row(folds.getFirst()).fire());
        assertThat(Fx.call(() -> Scenes.reallyVisible(key))).isTrue();
    }

    @Test
    void aStoredKeyOrServerAddressOpensItsFoldAndAFoldTheOwnerClosedKeepsThemOnSaveAndStaysClosed()
            throws Exception {
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(withAddressAndKey(), provider("forecast-solar", "Forecast.Solar")));
        var ownServer = Map.of(OPEN_METEO, Map.of("base_url", "https://forecast.example.org"));
        settings.engine.saveConfig(stored().withForecast(
                new ForecastSelection(OPEN_METEO, Optional.of(FORECAST_SOLAR), ownServer)));
        settings.engine.applyKeyChanges(KeyChanges.entering(new Secrets(Map.of(
                OPEN_METEO, Map.of("api_key", "OMSTORED"), FORECAST_SOLAR, Map.of("api_key", "FSSTORED")))));
        var view = settings.open();
        Fx.run(() -> view.show(Category.FORECAST));
        var folds = Fx.call(() -> folds(view));
        assertThat(Fx.call(() -> folds.stream().map(Fold::name).toList()))
                .containsExactly("API key and server", "API key");
        assertThat(Fx.call(() -> open(folds))).containsExactly(true, true);

        boolean saved = Fx.call(() -> {
            folds.forEach(fold -> row(fold).fire());
            settings.choose(view, TextKey.FIELD_PRIMARY, FORECAST_SOLAR);
            settings.choose(view, TextKey.FIELD_FALLBACK, Optional.of(OPEN_METEO));
            return SettingsFixture.save(view);
        });

        assertThat(saved).isTrue();
        assertThat(stored().forecast().primary()).isEqualTo(FORECAST_SOLAR);
        assertThat(stored().forecast().settingsOf(OPEN_METEO))
                .isEqualTo(Map.of("base_url", "https://forecast.example.org"));
        assertThat(settings.engine.storedApiKeys().of(OPEN_METEO)).isEqualTo(Map.of("api_key", "OMSTORED"));
        assertThat(settings.engine.storedApiKeys().of(FORECAST_SOLAR)).isEqualTo(Map.of("api_key", "FSSTORED"));
        assertThat(Fx.call(() -> open(folds))).as("closed by the owner, also after the save").containsExactly(false,
                false);
    }

    @Test
    void aServerAddressInTheWrongFormOpensItsFoldAndHoldsItOpenWhileTheProblemShows() throws Exception {
        settings = new SettingsFixture(folder, Language.ENGLISH,
                List.of(withAddressAndKey(), provider("forecast-solar", "Forecast.Solar")));
        var view = settings.open();
        Fx.run(() -> view.show(Category.FORECAST));
        var address = (TextInputControl) SettingsFixture.field(view, "Server address");
        var fold = Fx.call(() -> folds(view).getFirst());
        assertThat(Fx.call(fold::isOpen)).isFalse();

        boolean saved = Fx.call(() -> {
            address.setText("http://localhost@evil.example");
            return SettingsFixture.save(view);
        });

        assertThat(saved).isFalse();
        assertThat(Fx.call(() -> Scenes.reallyVisible(address))).isTrue();
        Fx.run(() -> row(fold).fire());
        assertThat(Fx.call(fold::isOpen)).as("held open while the problem shows").isTrue();

        boolean savedAfterwards = Fx.call(() -> {
            address.setText("https://forecast.example.org");
            var result = SettingsFixture.save(view);
            row(fold).fire();
            return result;
        });
        assertThat(savedAfterwards).isTrue();
        assertThat(Fx.call(fold::isOpen)).as("no longer held open").isFalse();
    }

    private static FakeProvider required(String id, String name, FakeProvider.Answer answer,
            SettingSpec... settings) {
        return new FakeProvider(FakeProvider.info(id, name, List.of(settings)), answer);
    }

    @Test
    void aProviderWithOnlyARequiredSettingShowsNoFold() throws Exception {
        var answer = FakeProvider.steps(SunnyDays.days(LocalDate.now(SunnyDays.TZ), 3, 4.0));
        var region = new SettingSpec("region", "Region", "", false, false);
        settings = new SettingsFixture(folder, Language.ENGLISH, List.of(
                required("open-meteo", "Open-Meteo", answer, region),
                required("forecast-solar", "Forecast.Solar", answer, region)));
        var view = settings.open();
        Fx.run(() -> view.show(Category.FORECAST));

        assertThat(Fx.call(() -> folds(view))).isEmpty();
        assertThat(Fx.call(() -> Scenes.reallyVisible(onCard(view, "Open-Meteo", "Region")))).isTrue();
    }

    @Test
    void aRequiredSettingStaysVisibleAndAValueInItAloneLeavesTheFoldClosed() throws Exception {
        var answer = FakeProvider.steps(SunnyDays.days(LocalDate.now(SunnyDays.TZ), 3, 4.0));
        var region = new SettingSpec("region", "Region", "", false, false);
        var key = new SettingSpec("api_key", "API key", "", true, true);
        settings = new SettingsFixture(folder, Language.ENGLISH, List.of(
                required("open-meteo", "Open-Meteo", answer, region, key), provider("forecast-solar", "Forecast.Solar")));
        settings.engine.saveConfig(stored().withForecast(new ForecastSelection(OPEN_METEO,
                Optional.of(FORECAST_SOLAR), Map.of(OPEN_METEO, Map.of("region", "north")))));
        var view = settings.open();
        Fx.run(() -> view.show(Category.FORECAST));
        var region1 = onCard(view, "Open-Meteo", "Region");
        var key1 = onCard(view, "Open-Meteo", "API key");

        var folds = Fx.call(() -> folds(view));

        assertThat(folds).hasSize(2);
        assertThat(Fx.call(() -> open(folds))).containsExactly(false, false);
        assertThat(Fx.call(() -> Scenes.reallyVisible(region1))).isTrue();
        assertThat(Fx.call(() -> ((TextInputControl) region1).getText())).isEqualTo("north");
        assertThat(Fx.call(() -> Scenes.reallyVisible(key1))).isFalse();
    }

    @Test
    void aTestThatDidNotWorkLeavesTheFoldClosedAndShowsItsResultOutsideIt() throws Exception {
        var key = new SettingSpec("api_key", "API key", "", true, true);
        var broken = required("open-meteo", "Open-Meteo",
                FakeProvider.error(new ProviderError.Unavailable("no connection")), key);
        settings = new SettingsFixture(folder, Language.ENGLISH, List.of(broken));
        var view = settings.open();
        Fx.run(() -> view.show(Category.FORECAST));
        var fold = Fx.call(() -> folds(view).getFirst());

        Fx.run(() -> button(view, TextKey.PROVIDER_TEST).fire());

        var failed = settings.messages.text(TextKey.PROVIDER_FAILED, "").trim();
        SettingsFixture.waitFor(() -> Scenes.visibleTexts(view).stream().anyMatch(text -> text.startsWith(failed)));
        assertThat(Fx.call(fold::isOpen)).isFalse();
        assertThat(Fx.call(() -> Scenes.all(fold).stream().filter(Label.class::isInstance)
                .map(Label.class::cast).map(Label::getText)
                .anyMatch(text -> text.startsWith(failed)))).as("the result is not inside the fold").isFalse();
    }

    @Test
    void anAddedAwayPeriodIsSaved() throws Exception {
        var view = open();

        Fx.call(() -> {
            button(view, TextKey.AWAY_ADD).fire();
            var weekdays = all(view, ComboBox.class).stream()
                    .filter(box -> box.getParent() != null && box.getParent().getStyleClass().contains("away-line"))
                    .toList();
            @SuppressWarnings("unchecked")
            var added = (ComboBox<DayOfWeek>) weekdays.getLast();
            added.setValue(DayOfWeek.WEDNESDAY);
            times(view, TextKey.AWAY_FROM).getLast().setText("07:30");
            times(view, TextKey.AWAY_TO).getLast().setText("18:00");
            return SettingsFixture.save(view);
        });

        assertThat(stored().away().weekly()).containsExactly(
                new WeeklyAwayPeriod(DayOfWeek.THURSDAY, LocalTime.of(6, 0), LocalTime.of(19, 0)),
                new WeeklyAwayPeriod(DayOfWeek.WEDNESDAY, LocalTime.of(7, 30), LocalTime.of(18, 0)));
    }

    @Test
    void aPeriodThatEndsBeforeItStartsIsRefusedAndNothingIsWritten() throws Exception {
        var view = open();
        var original = Files.readString(settings.configPath);

        boolean saved = Fx.call(() -> {
            times(view, TextKey.AWAY_FROM).getFirst().setText("20:00");
            return SettingsFixture.save(view);
        });

        assertThat(saved).isFalse();
        assertThat(settings.configPath).hasContent(original);
        assertThat(Fx.call(view::shown)).isEqualTo(Category.AWAY);
        assertThat(Fx.call(() -> SettingsFixture.shownWith(times(view, TextKey.AWAY_FROM).getFirst())))
                .isEqualTo(settings.messages.text(TextKey.PROBLEM_NOT_AFTER_START));
    }

    @Test
    void aTimeThatIsNotATimeIsRefused() throws Exception {
        var view = open();

        boolean saved = Fx.call(() -> {
            times(view, TextKey.AWAY_TO).getFirst().setText("seven");
            return SettingsFixture.save(view);
        });

        assertThat(saved).isFalse();
        assertThat(Fx.call(() -> SettingsFixture.shownWith(times(view, TextKey.AWAY_TO).getFirst())))
                .isEqualTo(settings.messages.text(TextKey.PROBLEM_NOT_A_TIME));
    }

    @Test
    void removingTheOnlyPeriodLeavesTheCarHomeAllWeek() throws Exception {
        var view = open();

        Fx.call(() -> {
            button(view, TextKey.AWAY_REMOVE).fire();
            return SettingsFixture.save(view);
        });

        assertThat(stored().away().weekly()).isEmpty();
    }

    @Test
    void runningSetUpAgainAsksFirstWhenSomethingIsUnsaved() throws Exception {
        settings = new SettingsFixture(folder, Language.ENGLISH);
        var setUps = new AtomicInteger();
        var view = settings.open(true, Optional.of(setUps::incrementAndGet));

        Fx.run(() -> {
            settings.type(view, TextKey.FIELD_TARGET_CHARGE, "90");
            button(view, TextKey.RUN_SET_UP).fire();
        });
        assertThat(setUps).hasValue(0);
        Fx.run(() -> settings.button(view, TextKey.SETTINGS_DISCARD).fire());

        assertThat(setUps).hasValue(1);
        assertThat(settings.closed).isEqualTo(1);
    }

    private List<TextField> times(SettingsView view, TextKey name) {
        return all(view, TextField.class).stream()
                .filter(field -> SettingsFixture.named(field, settings.messages.text(name))).toList();
    }
}
