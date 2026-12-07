package nl.enadeag.carchargeplanner.desktop.text;

import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** The locale whose region decides whether the app writes its times on a 12- or a 24-hour clock. */
public final class TimeLocale {

    private TimeLocale() {
    }

    /**
     * The time locale the app was started with, read once: the first of {@code LC_ALL}, {@code LC_TIME} and
     * {@code LANG} that is set, as POSIX programs find it, such as {@code en_US.UTF-8}; KDE Plasma sets
     * {@code LC_TIME} from the region's time format. Without one, Java's format locale, which on Windows is the
     * region's format.
     *
     * @param environment the environment variables; each may be missing
     * @param formatLocale Java's format locale ({@code Locale.getDefault(Locale.Category.FORMAT)})
     * @return the locale of the first variable set, other than the plain C or POSIX locale; otherwise the format locale
     */
    public static Locale of(Map<String, String> environment, Locale formatLocale) {
        var value = Stream.of("LC_ALL", "LC_TIME", "LANG").map(environment::get)
                .filter(set -> set != null && !set.isEmpty()).findFirst().orElse("");
        var name = value.split("[.@]", -1)[0];
        if (name.isEmpty() || name.equals("C") || name.equals("POSIX")) {
            return formatLocale;
        }
        var parts = name.split("_", -1);
        return parts.length > 1 ? Locale.of(parts[0], parts[1]) : Locale.of(parts[0]);
    }
}
