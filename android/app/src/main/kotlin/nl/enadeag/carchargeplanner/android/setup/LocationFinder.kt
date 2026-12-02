package nl.enadeag.carchargeplanner.android.setup

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.enadeag.carchargeplanner.android.form.LocationForm

/**
 * "Use the phone's location" on the Location step and page (#312): only when the owner presses it, it asks Android for
 * the coarse location, once, and fills the latitude and longitude with it as typing would, rounded to about a
 * kilometre ([LocationForm.fill]); nothing is saved, and the location is kept nowhere else. Android is asked for the
 * permission by the screen, which tells this what Android answered. What it found or why it found nothing lives here,
 * for as long as the step or page, not in the saved state. Called from the main thread.
 *
 * @param phone where the phone is, as Android tells it
 * @param scope where the asking runs, the screen's
 * @param form the location form the location goes into, as the step or page has it now
 */
class LocationFinder(private val phone: PhoneLocation, private val scope: CoroutineScope,
    private val form: () -> LocationForm) {

    companion object {

        /** The longest wait for a new location; a phone indoors may find none. */
        val LONGEST_WAIT: Duration = 30.seconds

        /** The oldest location Android kept that is taken instead of asking for a new one: the phone may have moved. */
        val OLDEST_KEPT: Duration = 2.minutes
    }

    /** Why no location was filled in. */
    enum class Cause {

        /** The owner refused the permission; Android asks again on the next press. */
        REFUSED,

        /** The owner refused the permission, and Android no longer asks: the app's settings in Android can allow it. */
        REFUSED_FOR_GOOD,

        /** Location is off in the phone's settings. */
        LOCATION_OFF,

        /**
         * Android found no location: none within [LONGEST_WAIT], or none at once, as the phone cannot find its
         * location from the networks at all.
         */
        NO_FIX,
    }

    /** What the press of the button leads to. */
    enum class Press {

        /** The app may use the location, and it is being found. */
        FINDING,

        /** Android asked before and was refused, so the app first says why it asks, then asks Android. */
        EXPLAIN,

        /** The screen asks Android for the permission. */
        ASK,
    }

    /** What the line under the button says. */
    sealed interface State {

        /** Nothing: not pressed, or the coordinates were changed since. */
        data object Idle : State

        /** The location is being found; the button waits. */
        data object Finding : State

        /**
         * No location was filled in; the fields stay as they were.
         *
         * @property cause why
         */
        data class Failed(val cause: Cause) : State

        /**
         * The location was filled in.
         *
         * @property latitude the latitude as the field shows it
         * @property longitude the longitude as the field shows it
         */
        data class Filled(val latitude: String, val longitude: String) : State
    }

    private val stateNow = MutableStateFlow<State>(State.Idle)
    private val filledCountNow = MutableStateFlow(0)
    private var finding: Job? = null

    /** What the line under the button says now. */
    val state: StateFlow<State> = stateNow.asStateFlow()

    /**
     * How many times a location was filled in since this was made, so the screen can tell a new one, which opens the
     * coordinates and takes the focus to the latitude, from one it showed before turning the phone.
     */
    val filledCount: StateFlow<Int> = filledCountNow.asStateFlow()

    /**
     * The owner pressed the button.
     *
     * @param permitted whether the app may use the coarse location now
     * @param rationaleWanted whether Android wants the app to say why it asks, as the owner refused it before
     * @return what the screen does next
     */
    fun pressed(permitted: Boolean, rationaleWanted: Boolean): Press = when {
        permitted -> {
            find()
            Press.FINDING
        }
        rationaleWanted -> Press.EXPLAIN
        else -> Press.ASK
    }

    /**
     * Takes Android's answer to the question for the permission. Only a refusal after which Android wants no
     * explanation means it will not ask again: before the first question it wants none either.
     *
     * @param granted whether the owner allowed it
     * @param rationaleWanted whether Android wants the app to say why it asks, read after the answer
     */
    fun answered(granted: Boolean, rationaleWanted: Boolean) {
        if (granted) {
            find()
        } else {
            stateNow.value = State.Failed(if (rationaleWanted) Cause.REFUSED else Cause.REFUSED_FOR_GOOD)
        }
    }

    /** The owner changed a coordinate or chose a place, so what the line said is no longer true. */
    fun cleared() {
        if (stateNow.value != State.Finding) {
            stateNow.value = State.Idle
        }
    }

    /** Stops the finding, as the owner leaves the step or page; a location found later is not filled in. */
    fun cancel() {
        finding?.cancel()
        finding = null
        stateNow.value = State.Idle
    }

    /**
     * The screen stopped, as the app went to the background: a search still running stops, and the line is as before
     * the press, so it says nothing untrue on return. A line that says what was filled in or why not stays.
     */
    fun stopped() {
        if (stateNow.value == State.Finding) {
            cancel()
        }
    }

    private fun find() {
        if (stateNow.value == State.Finding) {
            return
        }
        stateNow.value = State.Finding
        finding = scope.launch { stateNow.value = look() }
    }

    private suspend fun look(): State {
        val fix = try {
            if (!phone.isOn()) {
                return State.Failed(Cause.LOCATION_OFF)
            }
            phone.lastKnown()?.takeIf { it.age <= OLDEST_KEPT } ?: withTimeoutOrNull(LONGEST_WAIT) { phone.current() }
        } catch (refused: SecurityException) {
            return State.Failed(Cause.REFUSED)
        } ?: return State.Failed(Cause.NO_FIX)
        val location = form()
        location.fill(fix.location)
        filledCountNow.value++
        return State.Filled(location.text(LocationForm.Field.LATITUDE), location.text(LocationForm.Field.LONGITUDE))
    }
}
