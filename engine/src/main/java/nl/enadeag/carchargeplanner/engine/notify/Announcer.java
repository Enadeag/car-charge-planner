package nl.enadeag.carchargeplanner.engine.notify;

import nl.enadeag.carchargeplanner.engine.config.EngineConfig;
import nl.enadeag.carchargeplanner.engine.forecast.ForecastSource;
import nl.enadeag.carchargeplanner.engine.forecast.Freshness;
import nl.enadeag.carchargeplanner.engine.plan.DayPlan;
import nl.enadeag.carchargeplanner.engine.plan.Window;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides when the owner is told about a charge window: once, within the notification lead time before it starts (with
 * a lead time of 0, when a round first sees it begun); and, by the same rules, when the next window is due, for a
 * client that wakes the device for it. Each announcement is logged, with the window's start.
 *
 * <p>Only windows that have not started are announced, or, with a lead time of 0, that a round sees running. A window
 * that overlaps one announced before counts as announced, for a newer forecast can move a start by a few minutes.
 * Nothing is announced while the forecast could not be refreshed or is older than {@link #MAX_FORECAST_AGE}: the owner
 * would act on a plan that may be wrong.
 */
public final class Announcer {

    /** The oldest forecast that announcements are made on. */
    static final Duration MAX_FORECAST_AGE = Duration.ofHours(6);
    /** How long after its end an announced window is kept, so that a window running past midnight is still known. */
    static final Duration KEEP_AFTER_END = Duration.ofDays(1);

    private static final Logger LOG = LoggerFactory.getLogger(Announcer.class);

    private final AnnouncedWindows store;
    private final Notifier notifier;
    private List<Window> announced;

    /**
     * Makes the announcer and reads the windows announced before the app was last stopped.
     *
     * @param store where the announced windows are kept between runs
     * @param notifier what tells the owner
     */
    public Announcer(AnnouncedWindows store, Notifier notifier) {
        this.store = store;
        this.notifier = notifier;
        this.announced = store.load();
    }

    /**
     * The windows the owner has been told about, for the planner, which keeps a running one as it was announced.
     *
     * @return the announced windows, possibly none; those that had ended a day before the latest announcement are
     *     left out
     */
    public synchronized List<Window> announced() {
        return announced;
    }

    /**
     * Tells the owner about each window of the plan that is due, and remembers it.
     *
     * @param days the plan's days, whose charge windows are announced
     * @param source where the plan's forecast came from; announcements wait while it is stale or too old
     * @param now the current moment
     * @param config the system and preferences the plan was made for: the lead time, the time zone and the phases
     */
    public void announceDue(List<DayPlan> days, ForecastSource source, Instant now, EngineConfig config) {
        announce(candidates(days, config), source, now, config);
    }

    /**
     * When the next notice is due that a moment the device wakes for could tell: a window of the plan not announced
     * yet, at its start minus the lead time, by the rules {@link #announceDue(List, ForecastSource, Instant,
     * EngineConfig)} follows. Nothing is announced by asking.
     *
     * @param days the plan's days, whose charge windows are announced
     * @param source where the plan's forecast came from; nothing is due while it is stale, or once it would be too old
     * @param now the current moment
     * @param config the system and preferences the plan was made for: the lead time
     * @return the earliest moment, now when a notice is due now; empty when nothing is to come
     */
    public synchronized Optional<Instant> nextDue(List<DayPlan> days, ForecastSource source, Instant now,
            EngineConfig config) {
        return firstDue(candidates(days, config), source, now, config);
    }

    /**
     * The earliest moment from now on at which a candidate not announced yet is due, on a forecast that is still fit
     * to announce on then.
     */
    private Optional<Instant> firstDue(List<Announcement> candidates, ForecastSource source, Instant now,
            EngineConfig config) {
        var lead = config.planning().notifyLead();
        return candidates.stream().map(Announcement::window).filter(window -> !wasAnnounced(window))
                .flatMap(window -> span(window, lead).firstFrom(now).stream())
                .filter(due -> fitToAnnounceOn(source, due))
                .min(Comparator.naturalOrder());
    }

    /** Announces the candidates that are due, in the order they start. */
    private synchronized void announce(List<Announcement> candidates, ForecastSource source, Instant now,
            EngineConfig config) {
        if (!fitToAnnounceOn(source, now)) {
            return;
        }
        candidates.sort(Comparator.comparing(announcement -> announcement.window().start()));
        var lead = config.planning().notifyLead();
        for (var candidate : candidates) {
            var window = candidate.window();
            if (span(window, lead).contains(now) && !wasAnnounced(window)) {
                notifier.announce(candidate);
                LOG.info("announced a charge window");
                // the owner's time only at DEBUG, which neither the release build on Android nor the desktop by
                // default writes
                LOG.debug("that window starts at " + window.start().atZone(candidate.zone()).toOffsetDateTime());
                rememberAndSave(window, now);
            }
        }
    }

    private static NoticeSpan span(Window window, Duration lead) {
        return NoticeSpan.beforeStart(window.start(), lead, window.end());
    }

    private static boolean fitToAnnounceOn(ForecastSource source, Instant now) {
        return source.freshness() != Freshness.STALE
                && Duration.between(source.fetchedAt(), now).compareTo(MAX_FORECAST_AGE) <= 0;
    }

    private static List<Announcement> candidates(List<DayPlan> days, EngineConfig config) {
        var found = new ArrayList<Announcement>();
        days.forEach(day -> day.windows().forEach(window ->
                found.add(new Announcement(window, config.system().timezone(), config.system().charger().phases()))));
        return found;
    }

    private boolean wasAnnounced(Window window) {
        return announced.stream().anyMatch(told -> told.start().isBefore(window.end()) && window.start().isBefore(told.end()));
    }

    private void rememberAndSave(Window window, Instant now) {
        var kept = new ArrayList<>(announced.stream()
                .filter(told -> told.end().isAfter(now.minus(KEEP_AFTER_END)))
                .toList());
        kept.add(window);
        announced = List.copyOf(kept);
        store.save(announced);
    }
}
