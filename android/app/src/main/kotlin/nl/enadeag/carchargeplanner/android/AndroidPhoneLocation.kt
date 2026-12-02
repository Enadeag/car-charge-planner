package nl.enadeag.carchargeplanner.android

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.suspendCancellableCoroutine
import nl.enadeag.carchargeplanner.android.setup.PhoneFix
import nl.enadeag.carchargeplanner.android.setup.PhoneLocation
import nl.enadeag.carchargeplanner.engine.config.Coordinates

/**
 * The phone's location from Android's network provider, the one class of the app that uses `android.location`
 * (`AppArchitectureTest`): coarse, from the mobile and Wi-Fi networks around the phone, as the app asks only for
 * `ACCESS_COARSE_LOCATION`; never satellites, which need the fine location, and not Google's fused provider, as the
 * app needs no Play services (ADR 0010). It keeps and logs nothing of what it finds.
 *
 * The permission is the screen's to ask before; a [SecurityException] when the owner took it back meanwhile goes up,
 * where it counts as refused, which is why the lint check for the permission is suppressed here.
 *
 * @param context the application's context
 * @param elapsed the time since the phone started, in nanoseconds, the clock Android dates a location by; handed in by
 *     the root, which alone reads the clocks
 */
internal class AndroidPhoneLocation(context: Context, private val elapsed: () -> Long) : PhoneLocation {

    private val manager = context.getSystemService(LocationManager::class.java)
    private val main = ContextCompat.getMainExecutor(context)

    override fun isOn(): Boolean = LocationManagerCompat.isLocationEnabled(manager)

    @SuppressLint("MissingPermission")
    override fun lastKnown(): PhoneFix? =
        if (hasNetwork()) fixOf(manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)) else null

    @SuppressLint("MissingPermission")
    override suspend fun current(): PhoneFix? {
        if (!hasNetwork()) {
            return null
        }
        return suspendCancellableCoroutine { waiting ->
            val signal = CancellationSignal()
            waiting.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, LocationManager.NETWORK_PROVIDER, signal, main) {
                location -> waiting.resume(fixOf(location))
            }
        }
    }

    /** Whether the phone can find its location from the networks at all; a phone without Google's services may not. */
    private fun hasNetwork() = LocationManagerCompat.hasProvider(manager, LocationManager.NETWORK_PROVIDER)

    private fun fixOf(location: Location?): PhoneFix? {
        if (location == null || !Coordinates.areValid(location.latitude, location.longitude)) {
            return null
        }
        val age = (elapsed() - LocationCompat.getElapsedRealtimeNanos(location)).nanoseconds
        return PhoneFix(Coordinates(location.latitude, location.longitude), age)
    }
}
