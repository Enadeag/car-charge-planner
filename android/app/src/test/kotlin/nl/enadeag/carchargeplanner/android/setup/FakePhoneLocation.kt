package nl.enadeag.carchargeplanner.android.setup

import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import nl.enadeag.carchargeplanner.engine.config.Coordinates

/**
 * Where the phone is, as a test sets it: location on, nothing kept, and a new location that comes only when the test
 * completes [found].
 */
internal class FakePhoneLocation : PhoneLocation {

    /** Whether location is on in the phone's settings. */
    var on = true

    /** The location Android kept, with its age; null for none. */
    var kept: PhoneFix? = null

    /** True once the owner took the permission back, so every ask throws. */
    var refused = false

    /** The new location, once the test completes it; the wait for it ends when the finding stops. */
    var found = CompletableDeferred<PhoneFix?>()

    /** How many times a new location was asked for. */
    var asked = 0
        private set

    override fun isOn(): Boolean = on

    override fun lastKnown(): PhoneFix? {
        if (refused) {
            throw SecurityException("no permission")
        }
        return kept
    }

    override suspend fun current(): PhoneFix? {
        if (refused) {
            throw SecurityException("no permission")
        }
        asked++
        return found.await()
    }

    /** Lets a new location come at once. */
    fun finds(latitude: Double, longitude: Double) {
        found.complete(PhoneFix(Coordinates(latitude, longitude), Duration.ZERO))
    }
}
