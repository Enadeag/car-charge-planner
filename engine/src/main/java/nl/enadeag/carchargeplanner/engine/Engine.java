package nl.enadeag.carchargeplanner.engine;

import nl.enadeag.carchargeplanner.engine.away.AwayFile;
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod;
import nl.enadeag.carchargeplanner.engine.config.ConfigFile;
import nl.enadeag.carchargeplanner.engine.config.ConfigProblem;
import nl.enadeag.carchargeplanner.engine.config.EngineConfig;
import nl.enadeag.carchargeplanner.engine.config.HomeSystem;
import nl.enadeag.carchargeplanner.engine.config.ProviderId;
import nl.enadeag.carchargeplanner.engine.forecast.ConnectionCheck;
import nl.enadeag.carchargeplanner.engine.forecast.ConnectionResult;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastCache;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastProvider;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastResult;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastService;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastUnavailable;
import nl.enadeag.carchargeplanner.engine.forecast.HttpGet;
import nl.enadeag.carchargeplanner.engine.forecast.PlaceResults;
import nl.enadeag.carchargeplanner.engine.forecast.ProviderInfo;
import nl.enadeag.carchargeplanner.engine.forecast.Providers;
import nl.enadeag.carchargeplanner.engine.forecast.SolarSite;
import nl.enadeag.carchargeplanner.engine.notify.AnnouncedWindows;
import nl.enadeag.carchargeplanner.engine.notify.Announcer;
import nl.enadeag.carchargeplanner.engine.notify.Notifier;
import nl.enadeag.carchargeplanner.engine.plan.AwayTimes;
import nl.enadeag.carchargeplanner.engine.plan.Planner;
import nl.enadeag.carchargeplanner.engine.secrets.ApiKeys;
import nl.enadeag.carchargeplanner.engine.secrets.KeyChanges;
import nl.enadeag.carchargeplanner.engine.secrets.KeyStorage;
import nl.enadeag.carchargeplanner.engine.secrets.Secrets;
import nl.enadeag.carchargeplanner.engine.secrets.SecretsProblem;
import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting;
import nl.enadeag.carchargeplanner.engine.store.PrivateFiles;
import nl.enadeag.carchargeplanner.engine.store.Moments;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Plans, fetches forecasts and owns the stored data, without any user interface. Clients get plain records back.
 *
 * <p>The engine has no thread of its own: each app plans at moments of its own with a {@linkplain #round(ForecastUse)
 * round}, and learns of each change to the config, keys or away periods from the
 * {@linkplain #addChangeListener(ChangeListener) listeners} it adds. Each plan uses the stored files as they are on
 * disk, reading one again only when it changed; the forecast service decides whether a provider is asked or its cache
 * answers.
 *
 * <p>The changes to the away periods may be called from any thread, also at the same time: each reads, changes and
 * writes the file as one step, so no change is lost to another.
 */
public final class Engine {

    /** The name of the owner's settings file, which both apps keep in the same format. */
    public static final String CONFIG_FILE_NAME = "engine.json";

    private static final Logger LOG = LoggerFactory.getLogger(Engine.class);

    private final ConfigFile configFile;
    private final ForecastService forecasts;
    private final Providers providers;
    private final ApiKeys apiKeys;
    private final AwayFile awayFile;
    private final Clock clock;
    private final Announcer announcer;
    private final ConfigHealth configHealth = new ConfigHealth();
    // changes may come from any thread, also while a listener is added
    private final List<ChangeListener> listeners = new CopyOnWriteArrayList<>();

    /**
     * Makes the engine; nothing is read or fetched yet.
     *
     * @param configFile the owner's config file, read again for a plan when it changed on disk
     * @param forecasts gives the forecasts, from its cache or the providers
     * @param providers the providers known to this version, for the connection check and place search
     * @param apiKeys where the providers' secret settings are kept
     * @param awayFile where the away periods the owner enters by hand are kept, read again for a plan when it
     *     changed on disk
     * @param clock the time plans are made at, and that decides which away periods are old
     * @param announcer tells the owner about the plan's windows shortly before they start, and keeps the ones it told
     *     about as they were told
     */
    public Engine(ConfigFile configFile, ForecastService forecasts, Providers providers, ApiKeys apiKeys,
            AwayFile awayFile, Clock clock, Announcer announcer) {
        this.configFile = configFile;
        this.forecasts = forecasts;
        this.providers = providers;
        this.apiKeys = apiKeys;
        this.awayFile = awayFile;
        this.clock = clock;
        this.announcer = announcer;
    }

    /**
     * The engine on the files of one data folder, with the settings file {@value #CONFIG_FILE_NAME} in it too, and the
     * {@linkplain Providers#standard(HttpGet) built-in providers}; nothing is read, created or fetched yet. The files
     * of older versions that nothing reads any more are removed, as
     * {@link #inFolder(Path, Path, HttpGet, PrivateFiles, ApiKeys, Notifier, Clock)} says.
     *
     * @param dataFolder the folder that holds the settings file, the away periods, the forecast cache and what was
     *     told; it need not exist yet; never null
     * @param http the way to the network the providers ask through; never null
     * @param files how the engine writes its files; never null
     * @param apiKeys where the providers' secret settings are kept; never null
     * @param notifier tells the owner what a round finds due; never null
     * @param clock the time plans are made at, and a file that cannot be used is renamed with; never null
     * @return the engine, without listeners yet
     */
    public static Engine inFolder(Path dataFolder, HttpGet http, PrivateFiles files, ApiKeys apiKeys,
            Notifier notifier, Clock clock) {
        return inFolder(dataFolder, dataFolder.resolve(CONFIG_FILE_NAME), http, files, apiKeys, notifier, clock);
    }

    /**
     * The engine on the files of one data folder and a settings file kept elsewhere, with the
     * {@linkplain Providers#standard(HttpGet) built-in providers}; nothing is read, created or fetched yet. The files
     * of older versions that nothing reads any more are removed from the data folder: the battery level and battery
     * checks of 0.9, and the trips and what was told about them; one that cannot be removed is logged and left.
     *
     * @param dataFolder the folder that holds the away periods, the forecast cache and what was told; it need not
     *     exist yet; never null
     * @param configFile the owner's settings file, where the platform keeps it outside the data folder, such as in its
     *     own settings folder or where the owner named it; it need not exist yet; never null
     * @param http the way to the network the providers ask through; never null
     * @param files how the engine writes its files; never null
     * @param apiKeys where the providers' secret settings are kept; never null
     * @param notifier tells the owner what a round finds due; never null
     * @param clock the time plans are made at, and a file that cannot be used is renamed with; never null
     * @return the engine, without listeners yet
     */
    public static Engine inFolder(Path dataFolder, Path configFile, HttpGet http, PrivateFiles files,
            ApiKeys apiKeys, Notifier notifier, Clock clock) {
        removeDroppedFiles(dataFolder);
        var providers = Providers.standard(http);
        var announcer = new Announcer(new AnnouncedWindows(dataFolder.resolve("announced.json"), files, clock),
                notifier);
        return new Engine(new ConfigFile(configFile, files, clock),
                new ForecastService(providers, new ForecastCache(dataFolder.resolve("forecasts"), files, clock),
                        apiKeys),
                providers, apiKeys, new AwayFile(dataFolder.resolve("away.json"), files, clock), clock, announcer);
    }

    /**
     * Removes the files of older versions that nothing reads any more (ADR 0013): the battery level and the battery
     * checks of 0.9, and the trips and what was told about them from before 0.9, which hold old travel times.
     */
    private static void removeDroppedFiles(Path dataFolder) {
        for (var name : List.of("battery.json", "battery-checks.json", "trips.json", "trip-notices.json")) {
            try {
                Files.deleteIfExists(dataFolder.resolve(name));
            } catch (IOException e) {
                LOG.warn(dataFolder.resolve(name) + " could not be removed: " + e.getMessage());
            }
        }
    }

    /**
     * Adds a listener that is told after each change of the stored data the plan depends on, also one that failed:
     * {@link #saveConfig(EngineConfig)}, {@link #setConfigAside()}, the changes to the away periods and {@link #applyKeyChanges(KeyChanges)}. Each listener is told once per change, on the thread
     * that made it, in the order they were added; one that throws an exception (not an {@link Error}) is logged by its
     * class, and neither fails the change nor keeps the others from being told. A listener stays as long as the engine.
     *
     * @param listener told after each change; it must not block; never null
     */
    public void addChangeListener(ChangeListener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("the listener must not be null");
        }
        listeners.add(listener);
    }

    /**
     * Makes a plan from the config file and a forecast; nobody is told about a window, which only a
     * {@linkplain #round(ForecastUse) round} does. Blocks while the forecast is fetched.
     *
     * @return the plan, or why there is none: not set up, a config file that cannot be used, or no forecast
     */
    public Outlook outlook() {
        return outlook(ForecastUse.ASK_PROVIDERS);
    }

    /**
     * Makes a plan from the config file and a forecast from where it may come, as {@link #outlook()} does, such as
     * after the owner asked to refresh it.
     *
     * @param use where the forecast may come from
     * @return the plan, or why there is none: not set up, a config file that cannot be used, or no forecast
     */
    public Outlook outlook(ForecastUse use) {
        if (use == null) {
            throw new IllegalArgumentException("the forecast use must not be null");
        }
        try {
            return outlook(readConfig(), use);
        } catch (ConfigProblem e) {
            return withoutConfig(e);
        }
    }

    /**
     * One planning round, for a client that plans at moments of its own, such as every minute and after each change
     * its {@linkplain #addChangeListener(ChangeListener) listener} hears of: the outlook, and on a plan the owner is
     * told what is due: each window within the notification lead time before its start. What was told is kept, so no round tells it again. Blocks while the forecast is
     * fetched: call it away from the user interface's thread.
     *
     * @param use where the forecast may come from: the providers as their rules allow, or at once, or only the
     *     stored forecast, which never asks a provider; without a stored forecast that is still useful the outlook
     *     has no forecast, and nothing is told on one more than 6 hours old, nor on one whose provider failed when it
     *     was last asked, also by another process, as it is stale then
     * @return the plan, or why there is none: not set up, a config file that cannot be used, or no forecast
     */
    public Outlook round(ForecastUse use) {
        if (use == null) {
            throw new IllegalArgumentException("the forecast use must not be null");
        }
        EngineConfig config;
        try {
            config = readConfig();
        } catch (ConfigProblem e) {
            return withoutConfig(e);
        }
        var outlook = outlook(config, use);
        if (outlook instanceof Outlook.Planned planned) {
            announce(planned, config);
        }
        return outlook;
    }

    /**
     * When the next notice is due on a plan that a round made, for a client that wakes the device for it: a window
     * that was not announced yet, at its start minus the notification lead time, by the same rules a round tells
     * them. Reads the config file for the lead time.
     *
     * @param outlook what a round gave, after it told what was due
     * @return the earliest moment, now when a notice is due now; empty when nothing is to come, when the outlook has
     *     no plan, its forecast could not be refreshed or would be more than 6 hours old by then, or the config file
     *     cannot be used
     */
    public Optional<Instant> nextNoticeDue(Outlook outlook) {
        if (!(outlook instanceof Outlook.Planned planned)) {
            return Optional.empty();
        }
        EngineConfig config;
        try {
            config = readConfig();
        } catch (ConfigProblem e) {
            return Optional.empty();
        }
        var now = clock.instant();
        return announcer.nextDue(planned.days(), planned.forecastSource(), now, config);
    }

    /** Why there is no plan when the config file cannot be read: not set up yet, or a file that cannot be used. */
    private static Outlook withoutConfig(ConfigProblem problem) {
        return problem.kind() == ConfigProblem.Kind.MISSING ? new Outlook.NotSetUp(problem.file())
                : new Outlook.ConfigUnusable(problem.kind(), problem.file(), problem.detail());
    }

    /** The config file's config; whether it could be used is noted, and logged when that changed. */
    private EngineConfig readConfig() throws ConfigProblem {
        try {
            var config = configFile.read();
            configHealth.markUsable();
            return config;
        } catch (ConfigProblem e) {
            configHealth.markUnusable(e);
            throw e;
        }
    }

    private Outlook outlook(EngineConfig config, ForecastUse use) {
        var now = clock.instant();
        var site = SolarSite.of(config.system());
        try {
            var forecast = switch (use) {
                case ASK_PROVIDERS -> forecasts.get(site, config.forecast(), now);
                case REFRESH -> forecasts.refresh(site, config.forecast(), now);
                case STORED_ONLY -> forecasts.stored(site, config.forecast(), now);
            };
            return planned(config, forecast, now);
        } catch (ForecastUnavailable e) {
            return new Outlook.NoForecast(e.getMessage(), e.keyRefusedBy());
        }
    }

    /** Tells the owner about each window of the plan that is due. */
    private void announce(Outlook.Planned planned, EngineConfig config) {
        announcer.announceDue(planned.days(), planned.forecastSource(), planned.madeAt(), config);
    }

    /**
     * Makes a plan from a config that need not be saved, such as the one set-up shows before Finish, so the owner sees
     * their dashboard with their own data first. The config, the keys and the owner's other files stay as they are,
     * and nobody is told about a window; only a forecast that is fetched is cached, as for a plan, so the first plan
     * after saving the same system does not ask the provider again. A provider's failure is not kept in its cache file,
     * neither as a failed refresh nor as a cool-down, so a wrong key typed in the form does not mark the saved
     * system's forecast as stale. Blocks while the forecast is fetched: call it away from the user interface's
     * thread.
     *
     * @param config the whole config to plan with, as the owner entered it
     * @param keys every provider's secret settings as the owner entered them, in place of the stored ones; may be
     *     none
     * @return the plan, or why there is none: no forecast, with the providers that refused their API key; never
     *     {@link Outlook.NotSetUp} or {@link Outlook.ConfigUnusable}
     */
    public Outlook preview(EngineConfig config, Secrets keys) {
        var now = clock.instant();
        try {
            var forecast = forecasts.getWithKeys(SolarSite.of(config.system()), config.forecast(), keys, now);
            return planned(config, forecast, now);
        } catch (ForecastUnavailable e) {
            return new Outlook.NoForecast(e.getMessage(), e.keyRefusedBy());
        }
    }

    /** The plan for a config and a forecast, from the stored away periods. */
    private Outlook.Planned planned(EngineConfig config, ForecastResult forecast, Instant now) {
        var system = config.system();
        var away = new AwayTimes(config.away().weekly(), awayPeriods());
        var days = new Planner(system, config.planning(), away).plan(forecast.steps(), now, announcer.announced());
        return new Outlook.Planned(now, system.timezone(), days, forecast.source(), system.house().baseloadKw());
    }

    /**
     * The config as the file holds it now, for a client that shows it to be changed.
     *
     * @return the whole config, every value present and valid
     * @throws ConfigProblem when the file is missing, unreadable, not valid, or written by a newer version of the app
     *     ({@link ConfigProblem.Kind#NEWER_VERSION}); the problem names the file and the setting
     */
    public EngineConfig config() throws ConfigProblem {
        return configFile.read();
    }

    /**
     * Replaces the config file by this config, at once and whole, so the next plan uses it; a provider that failed
     * before is asked again at the next plan instead of after its wait, as a corrected setting deserves a try. A value
     * the owner entered is checked as the config's records are made, which refuse it with an {@link InvalidSetting}
     * that names the setting. Its listeners are told after it, also when it fails.
     *
     * @param config the whole config to keep
     * @throws IOException when the file was written by a newer version of the app
     *     ({@link ConfigProblem.Kind#NEWER_VERSION}), which is never written over, or could not be written; it is then
     *     left as it was
     */
    public void saveConfig(EngineConfig config) throws IOException {
        thenTell(() -> {
            configFile.write(config);
            forecasts.forgetFailures();
            return null;
        });
    }

    /**
     * Moves the config file aside to {@code <name>.damaged-<time>}, so the owner can set up again over a file that
     * cannot be used while what it held is kept; the engine is then not set up. A file of a newer version is never
     * moved ({@link ConfigProblem.Kind#NEWER_VERSION}). Its listeners are told after it, also when it fails.
     *
     * @return where the file is kept now, so the owner can be told
     * @throws java.nio.file.NoSuchFileException when there is no config file
     * @throws IOException when something other than a plain file is in its place, the file was written by a newer
     *     version, or it could not be moved; it is then left as it was
     */
    public Path setConfigAside() throws IOException {
        return thenTell(() -> configFile.setAside());
    }

    /**
     * The away periods the owner entered by hand; the weekly ones are in the config file.
     *
     * @return the stored periods in order of their start, including any that ended in the last day
     */
    public List<OneOffAwayPeriod> awayPeriods() {
        return awayFile.periods();
    }

    /**
     * Stores an away period entered by hand, so the next plan leaves that time free. Periods that ended more than a
     * day ago are forgotten at the same time. Its listeners are told after it, also when it fails.
     *
     * @param period the time the car is away, starting at {@link Moments#EARLIEST} or
     *     later and ending before {@link Moments#END}; one that is stored already is kept once
     * @return the stored periods after the change, in order of their start
     * @throws IOException when the period starts or ends outside that range of moments, when the periods could not be
     *     saved, or when the stored file could not be used and is left as it is; the stored ones are then unchanged. A
     *     damaged entry in the file is dropped by the change, and logged.
     */
    public List<OneOffAwayPeriod> addAwayPeriod(OneOffAwayPeriod period) throws IOException {
        return thenTell(() -> awayFile.add(period, clock.instant()));
    }

    /**
     * Forgets an away period entered by hand, so the next plan may use that time again. Its listeners are told after
     * it, also when it fails.
     *
     * @param period the period as {@link #awayPeriods()} gave it; one that is not stored changes nothing
     * @return the stored periods after the change, in order of their start
     * @throws IOException when the periods could not be saved, or the stored file could not be used and is left as
     *     it is; the stored ones are then unchanged. A damaged entry in the file is dropped by the change, and logged.
     */
    public List<OneOffAwayPeriod> removeAwayPeriod(OneOffAwayPeriod period) throws IOException {
        return thenTell(() -> awayFile.remove(period));
    }

    /**
     * Asks a provider for one forecast with these settings, for set-up's and Settings' connection check. Nothing is
     * cached or saved. Blocks while the provider is asked.
     *
     * @param providerId the provider to try; one this version does not know gives a failed result
     * @param system the system as the owner entered it, which need not be saved yet
     * @param settings as the owner entered them, secret ones included; a secret one left out comes from the stored
     *     keys, in the keychain or the private file
     * @return whether it worked, the days of forecast, and a message for the owner
     */
    public ConnectionResult checkConnection(ProviderId providerId, HomeSystem system, Map<String, String> settings) {
        var found = providers.find(providerId);
        if (found.isEmpty()) {
            return new ConnectionResult(false, 0,
                    "The forecast provider '" + providerId + "' is not known to this version of the app.");
        }
        var stored = storedSecrets();
        var secret = new HashMap<>(stored.of(providerId));
        secret.putAll(settings);
        var values = found.get().info().settingsFrom(settings, secret);
        return ConnectionCheck.attempt(found.get(), SolarSite.of(system), values, clock.instant(),
                stored.values());
    }

    /**
     * The current year on the device's clock, which a client checks a panel array's year placed against
     * ({@link nl.enadeag.carchargeplanner.engine.config.PanelSize.Panels#notPlacedAfter(Year)}): the engine's clock in
     * the device's time zone, so the owner can enter the new year from midnight on 1 January, local time. Reads
     * nothing.
     *
     * @param deviceZone the device's time zone as it is now, which the owner may change while the app runs; never null
     * @return this year in that zone
     */
    public Year thisYear(ZoneId deviceZone) {
        return Year.from(clock.instant().atZone(deviceZone));
    }

    /**
     * Places for what the owner typed, from the provider's place search; empty when the provider has none, and then
     * the owner types coordinates. Blocks while the service is asked.
     *
     * @param providerId the provider whose search to use, normally the primary
     * @param text what the owner typed: a name or a postcode
     * @param language the language the names should come in, such as "nl"; empty means English
     * @return the results, or empty when the provider is unknown or has no place search
     */
    public Optional<PlaceResults> searchPlaces(ProviderId providerId, String text, String language) {
        return providers.find(providerId).flatMap(ForecastProvider::placeSearch)
                .map(search -> search.search(text, language));
    }

    /**
     * Whether a provider has a place search, so a client can tell the owner that what they type is sent to it.
     *
     * @param providerId the provider to ask about; one this version does not know has none
     * @return true when {@link #searchPlaces(ProviderId, String, String)} asks it
     */
    public boolean hasPlaceSearch(ProviderId providerId) {
        return providers.find(providerId).flatMap(ForecastProvider::placeSearch).isPresent();
    }

    /**
     * Where the API keys are kept, so a client can tell the owner when it is a file rather than the keychain. May ask
     * the keychain, which can take a few seconds: call it away from the user interface's thread.
     *
     * @return the keychain, or the private file
     */
    public KeyStorage keyStorage() {
        return apiKeys.storage();
    }

    /**
     * The private file that still holds older API keys after a save put them in the keychain, as it could not be
     * removed; this engine ignores it, but after a restart it would be read again, so the owner should remove it.
     *
     * @return the file; empty when there is none
     */
    public Optional<Path> keysFileLeftBehind() {
        return apiKeys.fileLeftBehind();
    }

    /**
     * What the known forecast providers tell about themselves, for a client that lets the owner choose.
     *
     * @return their information, in the order they are offered
     */
    public List<ProviderInfo> providers() {
        return providers.ids().stream().flatMap(id -> providers.find(id).stream()).map(ForecastProvider::info)
                .toList();
    }

    /**
     * The providers' secret settings as they are stored, for a client that shows them to be changed. May ask the
     * keychain, which can take a few seconds: call it away from the user interface's thread.
     *
     * @return every provider's secret settings, possibly none
     * @throws SecretsProblem when the keychain or the private file could not be read, also while the keychain is
     *     locked; the message says so in words for the owner
     */
    public Secrets storedApiKeys() throws SecretsProblem {
        return apiKeys.load();
    }

    /**
     * Applies the owner's changes to the stored secret settings: every key they did not enter or empty stays, also one
     * that could not be read. A provider that failed before is asked again at the next plan instead of after its wait.
     * Its listeners are told after it, also when it fails. May ask the keychain, which can take a few seconds: call it
     * away from the user interface's thread.
     *
     * @param changes what the owner entered and emptied
     * @throws SecretsProblem when nothing was stored, such as while the keychain is locked; the message says why in
     *     words for the owner
     */
    public void applyKeyChanges(KeyChanges changes) throws SecretsProblem {
        thenTell(() -> {
            apiKeys.applyChanges(changes);
            forecasts.forgetFailures();
            return null;
        });
    }

    /** Runs a change of the stored data, then tells the listeners, also when the change failed. */
    private <T, X extends Exception> T thenTell(Change<T, X> change) throws X {
        try {
            return change.run();
        } finally {
            tellListeners();
        }
    }

    private void tellListeners() {
        for (var listener : listeners) {
            try {
                listener.changed();
            } catch (RuntimeException e) {
                LOG.error("a listener to the engine's changes failed with {}; the change stands",
                        e.getClass().getName());
            }
        }
    }

    @FunctionalInterface
    private interface Change<T, X extends Exception> {
        T run() throws X;
    }

    private Secrets storedSecrets() {
        try {
            return apiKeys.load();
        } catch (SecretsProblem ignored) {
            return Secrets.NONE; // the check then says which key is missing
        }
    }
}
