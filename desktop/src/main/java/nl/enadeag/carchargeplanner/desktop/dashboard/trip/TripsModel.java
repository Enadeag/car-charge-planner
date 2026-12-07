package nl.enadeag.carchargeplanner.desktop.dashboard.trip;

import nl.enadeag.carchargeplanner.engine.trip.Trip;
import java.time.ZoneId;

/**
 * What the trips the owner entered are told and entered in: the time zone. Each day carries its own trips, as
 * {@link Listed}.
 *
 * @param zone the time zone of the owner's home
 */
public record TripsModel(ZoneId zone) {

    /**
     * One trip in words.
     *
     * @param trip the trip as the engine stores it
     * @param origin where the trip comes from
     * @param text the trip's times and distance, such as "Away 07:30 – 18:00 · 300 km there and back"
     * @param originText where the trip comes from, such as "Entered by hand"
     */
    public record Listed(Trip trip, TripOrigin origin, String text, String originText) {
    }
}
