package nl.enadeag.carchargeplanner.engine.secrets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import nl.enadeag.carchargeplanner.LogCapture;
import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import nl.enadeag.carchargeplanner.engine.store.FilePrivacy;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ApiKeysTest {

    private static final ProviderId OPEN_METEO = new ProviderId("open-meteo");
    private static final ProviderId FORECAST_SOLAR = new ProviderId("forecast-solar");
    private static final ProviderId SOLCAST = new ProviderId("solcast");
    private static final String OPEN_METEO_ENTRY = "forecast/open-meteo/api_key";
    private static final String FORECAST_SOLAR_ENTRY = "forecast/forecast-solar/api_key";
    private static final Secrets KEYS = new Secrets(Map.of(
            OPEN_METEO, Map.of("api_key", "OM-SECRET-1"),
            FORECAST_SOLAR, Map.of("api_key", "FS-SECRET-2")));
    private static final KeyChanges NEW_OPEN_METEO_KEY =
            KeyChanges.entering(new Secrets(Map.of(OPEN_METEO, Map.of("api_key", "OM-NEW"))));

    @TempDir
    Path folder;

    private Instant now = Instant.parse("2026-12-07T07:00:00Z");

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private SecretsFile file() {
        return new SecretsFile(folder.resolve("secrets.json"), new PrivateFiles(FilePrivacy.NONE), clock);
    }

    private ApiKeys keys(Keychain keychain) {
        return new ApiKeys(keychain, file(), KeyFallback.PRIVATE_FILE, clock);
    }

    /** Fills the keychain with {@link #KEYS} as earlier versions of the app stored them. */
    private static <K extends MemoryKeychain> K holdingTheKeys(K keychain) {
        keychain.entries.put("index", "[\"" + FORECAST_SOLAR_ENTRY + "\",\"" + OPEN_METEO_ENTRY + "\"]");
        keychain.entries.put(FORECAST_SOLAR_ENTRY, "FS-SECRET-2");
        keychain.entries.put(OPEN_METEO_ENTRY, "OM-SECRET-1");
        return keychain;
    }

    @Test
    void aUsableKeychainKeepsTheKeys() throws SecretsProblem {
        var keychain = new MemoryKeychain();

        keys(keychain).applyChanges(KeyChanges.entering(KEYS));

        assertThat(keychain.entries).containsEntry(OPEN_METEO_ENTRY, "OM-SECRET-1")
                .containsEntry(FORECAST_SOLAR_ENTRY, "FS-SECRET-2");
        assertThat(file().path()).doesNotExist();
        assertThat(keys(keychain).load()).isEqualTo(KEYS);
        assertThat(keys(keychain).storage()).isEqualTo(KeyStorage.KEYCHAIN);
    }

    @Test
    void withoutAUsableKeychainTheKeysGoToThePrivateFile() throws SecretsProblem {
        keys(new NoKeychain()).applyChanges(KeyChanges.entering(KEYS));

        assertThat(file().read()).isEqualTo(KEYS);
        assertThat(keys(new NoKeychain()).load()).isEqualTo(KEYS);
        assertThat(keys(new NoKeychain()).storage()).isEqualTo(KeyStorage.FILE);
    }

    @Test
    void keysStoredInTheKeychainBeforeStayReadable() throws SecretsProblem {
        assertThat(keys(holdingTheKeys(new MemoryKeychain())).load()).isEqualTo(KEYS);
    }

    @Test
    void whileTheFileExistsItsKeysAreReadAndTheKeychainIsLeftAlone() throws SecretsProblem {
        file().write(KEYS);
        var asked = new AtomicInteger();
        var keychain = new MemoryKeychain() {
            @Override
            public Optional<String> read(String name) throws KeychainException {
                asked.incrementAndGet();
                return super.read(name);
            }
        };

        var keys = keys(keychain);
        keys.load();

        assertThat(keys.load()).isEqualTo(KEYS);
        assertThat(keys.storage()).isEqualTo(KeyStorage.FILE);
        assertThat(file().path()).exists();
        assertThat(asked).hasValue(0);
    }

    @Test
    void aSaveIntoAUsableKeychainStoresWhatTheOwnerSawAndThenRemovesTheFile() throws SecretsProblem {
        file().write(KEYS);
        var keychain = new MemoryKeychain();
        keychain.entries.put("index", "[\"forecast/solcast/api_key\"]");
        keychain.entries.put("forecast/solcast/api_key", "SC-SECRET-3");
        var keys = keys(keychain);

        keys.applyChanges(NEW_OPEN_METEO_KEY);

        assertThat(file().path()).doesNotExist();
        assertThat(keys.load()).isEqualTo(new Secrets(Map.of(
                OPEN_METEO, Map.of("api_key", "OM-NEW"),
                FORECAST_SOLAR, Map.of("api_key", "FS-SECRET-2"))));
        assertThat(keychain.entries).doesNotContainKey("forecast/solcast/api_key");
    }

    @Test
    void keysRemovedWhileTheFileExistsDoNotComeBack() throws SecretsProblem {
        file().write(KEYS);
        var keychain = new MemoryKeychain();
        keychain.entries.put("index", "[\"forecast/solcast/api_key\"]");
        keychain.entries.put("forecast/solcast/api_key", "SC-SECRET-3");

        keys(keychain).applyChanges(new KeyChanges(Secrets.NONE,
                Map.of(FORECAST_SOLAR, Set.of("api_key"), SOLCAST, Set.of("api_key"))));

        assertThat(file().path()).doesNotExist();
        assertThat(keys(keychain).load()).isEqualTo(new Secrets(Map.of(OPEN_METEO, Map.of("api_key", "OM-SECRET-1"))));
        assertThat(keychain.entries).containsOnlyKeys("index", OPEN_METEO_ENTRY);
    }

    @ParameterizedTest
    @EnumSource(value = KeychainException.Kind.class, names = {"NO_ANSWER", "REFUSED"})
    void anIndexThatDoesNotAnswerOrIsRefusedFailsTheSaveAndNothingGoesToTheFile(KeychainException.Kind kind) {
        var keychain = holdingTheKeys(new MemoryKeychain() {
            @Override
            public Optional<String> read(String name) throws KeychainException {
                if (name.equals("index")) {
                    throw new KeychainException(kind, "no index now");
                }
                return super.read(name);
            }
        });
        var before = Map.copyOf(keychain.entries);

        assertThatThrownBy(() -> keys(keychain).applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class)
                .hasMessage("The system keychain cannot be used now, so the API keys were not stored.");

        assertThat(file().path()).doesNotExist();
        assertThat(keychain.entries).isEqualTo(before);
    }

    @Test
    void aKeychainThatWasFoundBeforeAndIsGoneNowFailsTheSaveAndNothingGoesToTheFile() throws SecretsProblem {
        var gone = new AtomicInteger();
        var keychain = holdingTheKeys(new MemoryKeychain() {
            @Override
            public Optional<String> read(String name) throws KeychainException {
                if (gone.get() > 0) {
                    throw new KeychainException(KeychainException.Kind.UNAVAILABLE, "the service went away");
                }
                return super.read(name);
            }
        });
        var keys = keys(keychain);
        assertThat(keys.load()).isEqualTo(KEYS);
        gone.set(1);

        assertThatThrownBy(() -> keys.applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class);

        assertThat(file().path()).doesNotExist();
        assertThat(keychain.entries).containsEntry(OPEN_METEO_ENTRY, "OM-SECRET-1");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aFileThatCannotBeRemovedAfterTheKeysWentIntoTheKeychainGivesNoOldKeysBack() throws Exception {
        file().write(KEYS);
        var before = Files.readString(file().path());
        var keychain = new MemoryKeychain();
        var keys = keys(keychain);
        Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("r-x------"));
        try {
            keys.applyChanges(NEW_OPEN_METEO_KEY);

            assertThat(file().path()).hasContent(before);
            assertThat(keys.fileLeftBehind()).contains(file().path());
            assertThat(keychain.entries).containsEntry(OPEN_METEO_ENTRY, "OM-NEW")
                    .containsEntry(FORECAST_SOLAR_ENTRY, "FS-SECRET-2");
            assertThat(keys.storage()).isEqualTo(KeyStorage.KEYCHAIN);

            keys.applyChanges(KeyChanges.entering(new Secrets(Map.of(SOLCAST, Map.of("api_key", "SC-NEW")))));

            assertThat(keys.load()).isEqualTo(new Secrets(Map.of(
                    OPEN_METEO, Map.of("api_key", "OM-NEW"),
                    FORECAST_SOLAR, Map.of("api_key", "FS-SECRET-2"),
                    SOLCAST, Map.of("api_key", "SC-NEW"))));
            assertThat(file().path()).hasContent(before);
        } finally {
            Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void withoutTheFileAsFallbackAUsableKeychainTakesTheSaveAndTheFileIsLeftAlone() throws Exception {
        file().write(KEYS);
        var before = Files.readString(file().path());
        var keychain = new MemoryKeychain();

        new ApiKeys(keychain, file(), KeyFallback.NONE, clock).applyChanges(NEW_OPEN_METEO_KEY);

        assertThat(keychain.entries).containsEntry(OPEN_METEO_ENTRY, "OM-NEW")
                .doesNotContainKey(FORECAST_SOLAR_ENTRY);
        assertThat(file().path()).hasContent(before);
    }

    @Test
    void aFailedSaveLogsWhyAndNeverAValue() {
        var locked = holdingTheKeys(new LockableKeychain());
        locked.locked = true;
        var refusing = new MemoryKeychain() {
            @Override
            public void write(String name, String value) throws KeychainException {
                throw new KeychainException(KeychainException.Kind.REFUSED, "the value cannot be encrypted");
            }
        };
        try (var log = LogCapture.of(ApiKeys.class)) {
            assertThatThrownBy(() -> keys(locked).applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class);
            assertThatThrownBy(() -> keys(refusing).applyChanges(NEW_OPEN_METEO_KEY))
                    .isInstanceOf(SecretsProblem.class);

            assertThat(log.lines()).containsExactly(
                    "WARNING the API keys were not stored: the system keychain could not be used: the keychain is "
                            + "locked",
                    "WARNING the API keys could not be stored in the system keychain: the value cannot be encrypted");
            assertThat(String.join("\n", log.lines())).doesNotContain("OM-SECRET-1", "FS-SECRET-2", "OM-NEW");
        }
    }

    @Test
    void aLockedKeychainFailsTheSaveAndNothingGoesToTheFile() throws SecretsProblem {
        var keychain = holdingTheKeys(new LockableKeychain());
        keychain.locked = true;
        var before = Map.copyOf(keychain.entries);

        assertThatThrownBy(() -> keys(keychain).applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class)
                .hasMessage("The system keychain is locked. Unlock it and save again.");
        assertThatThrownBy(() -> keys(keychain).load()).isInstanceOf(SecretsProblem.class)
                .hasMessage("The system keychain is locked, so the API keys could not be read. Unlock it.");

        assertThat(file().path()).doesNotExist();
        assertThat(keychain.entries).isEqualTo(before);
        keychain.locked = false;
        assertThat(keys(keychain).load()).isEqualTo(KEYS);
    }

    @Test
    void whileTheKeychainIsLockedTheKeysInTheFileAreStillReadAndTheFileIsNotWritten() throws Exception {
        file().write(KEYS);
        var before = Files.readString(file().path());
        var keychain = new LockableKeychain();
        keychain.locked = true;

        assertThat(keys(keychain).load()).isEqualTo(KEYS);
        assertThatThrownBy(() -> keys(keychain).applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class);
        assertThat(file().path()).hasContent(before);
    }

    @Test
    void aKeychainThatRefusesAWriteFailsTheSaveAndNothingGoesToTheFile() {
        var refusing = new MemoryKeychain() {
            @Override
            public void write(String name, String value) throws KeychainException {
                throw new KeychainException(KeychainException.Kind.REFUSED, "the value cannot be encrypted");
            }
        };

        assertThatThrownBy(() -> keys(refusing).applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class)
                .hasMessage("The API keys could not be stored in the system keychain (the value cannot be encrypted).");
        assertThat(file().path()).doesNotExist();
    }

    @Test
    void aFileThatCannotBeReadFailsTheSaveAndStays() throws Exception {
        Files.writeString(file().path(), "{\"open-meteo\": oops}");

        assertThatThrownBy(() -> keys(new MemoryKeychain()).applyChanges(NEW_OPEN_METEO_KEY))
                .isInstanceOf(SecretsProblem.class)
                .hasMessageEndingWith("Fix it or delete it and enter the keys again.");
        assertThat(file().path()).hasContent("{\"open-meteo\": oops}");
    }

    @Test
    void anEntryTheKeychainCannotReadStaysWhenOtherKeysAreSaved() throws SecretsProblem {
        var keychain = holdingTheKeys(new UnreadableEntryKeychain(FORECAST_SOLAR_ENTRY));
        assertThatThrownBy(() -> keys(keychain).load()).isInstanceOf(SecretsProblem.class);

        keys(keychain).applyChanges(KeyChanges.entering(new Secrets(Map.of(SOLCAST, Map.of("api_key", "SC-NEW")))));

        assertThat(keychain.entries).containsEntry(FORECAST_SOLAR_ENTRY, "FS-SECRET-2")
                .containsEntry("index", "[\"forecast/forecast-solar/api_key\",\"forecast/open-meteo/api_key\","
                        + "\"forecast/solcast/api_key\"]");
    }

    @Test
    void aRemovedKeyLeavesTheKeychainAndItsIndex() throws SecretsProblem {
        var keychain = holdingTheKeys(new MemoryKeychain());

        keys(keychain).applyChanges(new KeyChanges(Secrets.NONE, Map.of(FORECAST_SOLAR, Set.of("api_key"))));

        assertThat(keychain.entries).doesNotContainKey(FORECAST_SOLAR_ENTRY)
                .containsEntry("index", "[\"" + OPEN_METEO_ENTRY + "\"]");
    }

    @Test
    void withoutTheFileAsFallbackAKeychainThatCannotBeUsedFailsAndTheFileIsLeftAlone() throws Exception {
        file().write(KEYS);
        var before = Files.readString(file().path());
        var keys = new ApiKeys(new NoKeychain(), file(), KeyFallback.NONE, clock);

        assertThatThrownBy(keys::load).isInstanceOf(SecretsProblem.class)
                .hasMessage("The system keychain cannot be used now, so the API keys could not be read.");
        assertThatThrownBy(() -> keys.applyChanges(NEW_OPEN_METEO_KEY)).isInstanceOf(SecretsProblem.class)
                .hasMessage("The system keychain cannot be used now, so the API keys were not stored.");
        assertThat(file().path()).hasContent(before);
    }

    @Test
    void aKeychainThatFailedIsAskedAgainOnlyAfterTheWait() throws SecretsProblem {
        var asked = new AtomicInteger();
        var away = new MemoryKeychain() {
            @Override
            public Optional<String> read(String name) throws KeychainException {
                asked.incrementAndGet();
                throw new KeychainException(KeychainException.Kind.UNAVAILABLE, "did not answer");
            }
        };
        var keys = keys(away);

        keys.load();
        keys.load();
        now = now.plus(ApiKeys.RETRY_AFTER);
        keys.load();

        assertThat(asked).hasValue(2);
    }

    @Test
    void whereTheKeysAreKeptIsLoggedWhenItChangesAndNeverAValue() throws SecretsProblem {
        try (var log = LogCapture.of(ApiKeys.class)) {
            file().write(KEYS);
            var keys = keys(new MemoryKeychain());
            keys.load();
            keys.load();
            keys.applyChanges(NEW_OPEN_METEO_KEY);

            assertThat(log.lines()).containsExactly(
                    "WARNING API keys are kept in " + file().path() + ", readable only by you: there is no usable "
                            + "system keychain, or the keys were stored in the file before",
                    "INFO the API keys from " + file().path() + " are in the system keychain now; the file was "
                            + "removed",
                    "INFO API keys are kept in the system keychain");
            assertThat(String.join("\n", log.lines())).doesNotContain("OM-SECRET-1", "FS-SECRET-2", "OM-NEW");
        }
    }
}
