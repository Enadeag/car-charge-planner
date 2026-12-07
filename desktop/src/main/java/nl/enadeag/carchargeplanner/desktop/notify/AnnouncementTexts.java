package nl.enadeag.carchargeplanner.desktop.notify;

import nl.enadeag.carchargeplanner.desktop.system.NotificationTarget;
import nl.enadeag.carchargeplanner.desktop.system.NotificationText;
import nl.enadeag.carchargeplanner.desktop.text.LanguageChoice;
import nl.enadeag.carchargeplanner.desktop.text.Messages;
import nl.enadeag.carchargeplanner.desktop.text.TextKey;
import nl.enadeag.carchargeplanner.engine.config.Phases;
import nl.enadeag.carchargeplanner.engine.notify.Announcement;
import nl.enadeag.carchargeplanner.engine.notify.BatteryCheck;
import nl.enadeag.carchargeplanner.engine.notify.Notice;
import nl.enadeag.carchargeplanner.engine.plan.Window;

/**
 * What the engine tells the owner, in words: which window, and what to set in the charger's app; and the battery check
 * before a departure, named by the weekday and time of the departure, as a notification may be read later than it
 * came. Also the test notification, which shows the owner what an announcement looks like.
 */
public final class AnnouncementTexts {

    private final LanguageChoice language;

    /**
     * Makes the mapper; it keeps nothing between notices.
     *
     * @param language the language the texts are in, read anew for each notice; never null
     */
    public AnnouncementTexts(LanguageChoice language) {
        this.language = language;
    }

    /**
     * The notification for a notice of the engine.
     *
     * @param notice the window the engine announces, or the battery check before a departure
     * @return in the language spoken now: for a window, a title with its times and a body with the current, the power
     *     and the energy, and for a grid charge the charge limit; for the battery check, the departure and the level
     *     the plan assumes, opening the battery level's entry when clicked
     */
    public NotificationText notification(Notice notice) {
        var messages = language.messages();
        return switch (notice) {
            case Announcement announcement -> announcement(announcement, messages);
            case BatteryCheck check -> new NotificationText(messages.text(TextKey.NOTIFY_LEVEL_TITLE),
                    messages.text(TextKey.NOTIFY_LEVEL_BODY,
                            messages.weekday(check.departure().start().atZone(check.zone()).toLocalDate()),
                            messages.time(check.departure().start(), check.zone()),
                            messages.whole(check.levelPct().value())),
                    NotificationTarget.BATTERY_LEVEL);
        };
    }

    private static NotificationText announcement(Announcement announcement, Messages messages) {
        var window = announcement.window();
        var span = messages.span(window.start(), window.end(), announcement.zone());
        var setting = setting(window, announcement.phases(), messages);
        var energy = messages.decimal(window.energyKwh());
        return switch (announcement.kind()) {
            case SOLAR_WINDOW -> new NotificationText(messages.text(TextKey.NOTIFY_WINDOW_TITLE, span), setting + " "
                    + messages.text(TextKey.NOTIFY_WINDOW_BODY, energy,
                            messages.whole(window.solarSharePct().value())));
            case GRID_CHARGE -> new NotificationText(messages.text(TextKey.NOTIFY_GRID_TITLE, span), setting + " "
                    + gridBody(announcement, energy, messages));
        };
    }

    /** How much, why, and the charge limit; a charge that fills the battery says so instead of the minimum. */
    private static String gridBody(Announcement announcement, String energy, Messages messages) {
        var limit = messages.whole(announcement.chargeLimitPct().orElseThrow().value());
        if (announcement.fillsBattery()) {
            return messages.text(TextKey.NOTIFY_GRID_FULL_BODY, energy, limit);
        }
        return messages.text(TextKey.NOTIFY_GRID_BODY, energy, messages.whole(announcement.minimumPct().value()), limit);
    }

    /** What to set in the charger's app: the current, per phase on three phases, and the power. */
    private static String setting(Window window, Phases phases, Messages messages) {
        return messages.text(phases == Phases.THREE ? TextKey.NOTIFY_SET_THREE_PHASES : TextKey.NOTIFY_SET_ONE_PHASE,
                window.amps(), messages.decimal(window.powerKw()));
    }

    /**
     * The test notification, which the command line asks for: it names no window, so nothing in it can be taken for
     * a charge window to set the charger for.
     *
     * @param appName the app's name, which the body names
     * @return a title that says it is a test, and a body that says what an announcement is for and what a click does,
     *     in the language spoken now
     */
    public NotificationText testNotification(String appName) {
        var messages = language.messages();
        return new NotificationText(messages.text(TextKey.NOTIFY_TEST_TITLE),
                messages.text(TextKey.NOTIFY_TEST_BODY, appName));
    }
}
