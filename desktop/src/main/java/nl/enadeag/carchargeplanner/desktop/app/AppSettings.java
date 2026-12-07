package nl.enadeag.carchargeplanner.desktop.app;

import nl.enadeag.carchargeplanner.desktop.text.Language;
import java.util.Optional;

/**
 * The desktop app's own settings, kept on this computer and not by the engine (see "App settings" in CONTEXT.md).
 *
 * @param language the language the owner chose for the app's texts; empty to follow the system's language
 * @param mode how the app shows itself
 * @param appearance whether the app's windows are light, dark or as the system is
 */
public record AppSettings(Optional<Language> language, DisplayMode mode, Appearance appearance) {

    /**
     * The settings of an app that was never set otherwise: the system's language and appearance, and the automatic
     * mode.
     *
     * @return the settings that follow the system
     */
    public static AppSettings following() {
        return new AppSettings(Optional.empty(), DisplayMode.AUTOMATIC, Appearance.SYSTEM);
    }
}
