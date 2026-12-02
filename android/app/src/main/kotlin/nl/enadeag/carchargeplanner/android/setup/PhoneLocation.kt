package nl.enadeag.carchargeplanner.android.setup

import kotlin.time.Duration
import nl.enadeag.carchargeplanner.engine.config.Coordinates

/**
 * Where the phone is, as Android's location service tells it from the networks around the phone: coarse, never from
 * satellites, and only while the owner allowed the app the coarse location. The screens' logic asks it through this
 * interface, so the rules of [LocationFinder] are tested without Android; one class of the app answers, the only one
 * that uses `android.location` (#312).
 */
interface PhoneLocation {

    /**
     * Whether location is on in the phone's settings.
     *
     * @return false while the owner turned it off, for every app
     */
    fun isOn(): Boolean

    /**
     * The last location Android found for any app, without asking for a new one.
     *
     * @return that location with its age; null when Android has none
     * @throws SecurityException when the app may not use the location, as the owner took the permission back
     */
    fun lastKnown(): PhoneFix?

    /**
     * Asks Android for the phone's location now, and waits for it; cancelling the wait stops the asking.
     *
     * @return the location found; null when Android found none or the phone has no way to find it from the networks
     * @throws SecurityException when the app may not use the location, as the owner took the permission back
     */
    suspend fun current(): PhoneFix?
}

/**
 * A location the phone found.
 *
 * @property location where the phone was, as precise as Android gave it
 * @property age how long ago Android found it
 */
data class PhoneFix(val location: Coordinates, val age: Duration)
