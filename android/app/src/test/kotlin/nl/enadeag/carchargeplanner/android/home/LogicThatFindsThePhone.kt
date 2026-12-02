package nl.enadeag.carchargeplanner.android.home

import android.annotation.SuppressLint
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat

/** Logic that breaks `AppArchitectureTest`'s rule on the phone's location on purpose. */
internal class LogicThatFindsThePhone {

    /** Asks Android where the phone is itself, beside the one class that may. */
    @SuppressLint("MissingPermission")
    fun find(manager: LocationManager): Boolean =
        LocationManagerCompat.isLocationEnabled(manager) && manager.getLastKnownLocation("gps") != null
}
