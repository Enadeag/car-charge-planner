package nl.enadeag.carchargeplanner.engine.config;

/**
 * A percentage from {@link #MIN} to {@link #MAX}, such as the solar share of a charge window.
 *
 * @param value the percentage, from 0 to 100
 */
public record Percent(double value) {

    /** The lowest percentage. */
    public static final int MIN = 0;

    /** The highest percentage. */
    public static final int MAX = 100;

    /**
     * Checks the range.
     *
     * @throws IllegalArgumentException when the value is below 0, above 100 or not a number
     */
    public Percent {
        if (!(value >= MIN && value <= MAX)) {
            throw new IllegalArgumentException("a percentage must be from " + MIN + " to " + MAX + ", not " + value);
        }
    }
}
