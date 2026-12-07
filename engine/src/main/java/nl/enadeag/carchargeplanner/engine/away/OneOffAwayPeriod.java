package nl.enadeag.carchargeplanner.engine.away;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.OptionalInt;

/**
 * A span of time in which the car is not at home and cannot be charged, and how far it is driven in that time when the
 * owner said so (ADR 0012).
 *
 * @param start the first moment the car is away: with a distance, the departure
 * @param end the moment the car is back, after the start
 * @param distanceKm the distance there and back in whole km, more than 0 and at most {@link #MAX_DISTANCE_KM};
 *     empty for an away period of time only, such as one the car is not driven in or a drive in another car
 */
public record OneOffAwayPeriod(Instant start, Instant end, OptionalInt distanceKm) {

    /** The longest distance an away period can have, in km. */
    public static final int MAX_DISTANCE_KM = 20_000;

    /** The longest an away period with a distance can last: the daily distance is counted for each of its days. */
    public static final Duration MAX_LENGTH_WITH_DISTANCE = Duration.ofDays(366);

    /**
     * Checks that the period has some length and that a distance is more than 0 and within bounds.
     *
     * @throws IllegalArgumentException when the end is not after the start, the distance is 0 or less or more than
     *     {@link #MAX_DISTANCE_KM}, or a period with a distance lasts longer than {@link #MAX_LENGTH_WITH_DISTANCE}
     */
    public OneOffAwayPeriod {
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("an away period must end after it starts");
        }
        if (distanceKm.isPresent()) {
            int km = distanceKm.getAsInt();
            if (km <= 0 || km > MAX_DISTANCE_KM) {
                throw new IllegalArgumentException(
                        "a distance must be more than 0 and at most " + MAX_DISTANCE_KM + " km, not " + km);
            }
            if (Duration.between(start, end).compareTo(MAX_LENGTH_WITH_DISTANCE) > 0) {
                throw new IllegalArgumentException("an away period with a distance lasts at most 366 days");
            }
        }
    }

    /**
     * An away period of time only, without a distance.
     *
     * @param start the first moment the car is away
     * @param end the moment the car is back, after the start
     * @throws IllegalArgumentException when the end is not after the start
     */
    public OneOffAwayPeriod(Instant start, Instant end) {
        this(start, end, OptionalInt.empty());
    }

    /**
     * The same period with a distance there and back.
     *
     * @param km the distance in whole km, more than 0 and at most {@link #MAX_DISTANCE_KM}
     * @return the period with that distance
     * @throws IllegalArgumentException when the distance is out of bounds, or the period lasts longer than
     *     {@link #MAX_LENGTH_WITH_DISTANCE}
     */
    public OneOffAwayPeriod withDistance(int km) {
        return new OneOffAwayPeriod(start, end, OptionalInt.of(km));
    }

    /**
     * The whole of one local day, from midnight to midnight, so 23 or 25 hours on a daylight saving day.
     *
     * @param date the day the car is away
     * @param zone the home's time zone, which decides when the day starts and ends
     * @return the period of that day
     */
    public static OneOffAwayPeriod allDay(LocalDate date, ZoneId zone) {
        return new OneOffAwayPeriod(date.atStartOfDay(zone).toInstant(),
                date.plusDays(1).atStartOfDay(zone).toInstant());
    }

    /**
     * Part of one local day.
     *
     * @param date the day the car is away
     * @param start the local time the car leaves
     * @param end the local time the car is back, after the start on the same day
     * @param zone the home's time zone, in which the times are read
     * @return the period from the start to the end on that day
     * @throws IllegalArgumentException when the end is not after the start
     */
    public static OneOffAwayPeriod on(LocalDate date, LocalTime start, LocalTime end, ZoneId zone) {
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("the end time must be after the start time");
        }
        return new OneOffAwayPeriod(date.atTime(start).atZone(zone).toInstant(),
                date.atTime(end).atZone(zone).toInstant());
    }
}
