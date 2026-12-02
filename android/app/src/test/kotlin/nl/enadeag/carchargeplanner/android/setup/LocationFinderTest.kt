package nl.enadeag.carchargeplanner.android.setup

import androidx.lifecycle.SavedStateHandle
import java.time.ZoneId
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nl.enadeag.carchargeplanner.android.form.DRAFT
import nl.enadeag.carchargeplanner.android.form.LocationForm
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.engine.config.Coordinates
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocationFinderTest {

    private val phone = FakePhoneLocation()
    private val form = LocationForm(SavedStateHandle(), NumberText(Locale.ENGLISH), placeRequired = true,
        phoneZone = { ZoneId.of("Europe/Amsterdam") }).also { it.load(DRAFT) }

    private fun TestScope.finder() = LocationFinder(phone, backgroundScope) { form }

    private fun fieldsAsDrafted() {
        assertThat(form.text(LocationForm.Field.LATITUDE)).isEqualTo("0.0000")
        assertThat(form.text(LocationForm.Field.LONGITUDE)).isEqualTo("0.0000")
    }

    @Test
    fun aPressBeforeAndroidAskedAsksItAndAPressAfterARefusalExplainsFirst() = runTest {
        val finder = finder()

        // before the first question Android wants no explanation either, which is no refusal for good
        assertThat(finder.pressed(permitted = false, rationaleWanted = false)).isEqualTo(LocationFinder.Press.ASK)
        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Idle)
        assertThat(finder.pressed(permitted = false, rationaleWanted = true)).isEqualTo(LocationFinder.Press.EXPLAIN)
        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Idle)
    }

    @Test
    fun aRefusalAndroidStillAsksAboutIsRefusedAndOneItNoLongerAsksAboutIsRefusedForGood() = runTest {
        val finder = finder()

        finder.answered(granted = false, rationaleWanted = true)
        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Failed(LocationFinder.Cause.REFUSED))
        finder.answered(granted = false, rationaleWanted = false)

        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Failed(LocationFinder.Cause.REFUSED_FOR_GOOD))
        fieldsAsDrafted()
    }

    @Test
    fun withLocationOffNothingIsAskedOrFilledIn() = runTest {
        phone.on = false
        val finder = finder()

        finder.answered(granted = true, rationaleWanted = false)
        runCurrent()

        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Failed(LocationFinder.Cause.LOCATION_OFF))
        assertThat(phone.asked).isZero()
        fieldsAsDrafted()
    }

    @Test
    fun noLocationWithinHalfAMinuteStopsTheAskingAndFillsNothingIn() = runTest {
        val finder = finder()

        finder.pressed(permitted = true, rationaleWanted = false)
        advanceTimeBy(LocationFinder.LONGEST_WAIT - 1.milliseconds)
        runCurrent()
        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Finding)
        advanceTimeBy(2.milliseconds)
        runCurrent()

        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Failed(LocationFinder.Cause.NO_FIX))
        phone.finds(52.0907, 5.1214)
        runCurrent()
        fieldsAsDrafted()
    }

    @Test
    fun aKeptLocationAtMostTwoMinutesOldIsTakenAndAnOlderOneIsNot() = runTest {
        val finder = finder()
        phone.kept = PhoneFix(Coordinates(52.0907, 5.1214), 2.minutes + 1.seconds)

        finder.pressed(permitted = true, rationaleWanted = false)
        runCurrent()
        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Finding)
        assertThat(phone.asked).isEqualTo(1)
        finder.cancel()
        phone.kept = PhoneFix(Coordinates(52.0907, 5.1214), 2.minutes)
        finder.pressed(permitted = true, rationaleWanted = false)
        runCurrent()

        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Filled("52.09", "5.12"))
        assertThat(phone.asked).`as`("asked anew").isEqualTo(1)
    }

    @Test
    fun aPermissionTakenBackMeanwhileIsARefusal() = runTest {
        phone.refused = true
        val finder = finder()

        finder.pressed(permitted = true, rationaleWanted = false)
        runCurrent()

        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Failed(LocationFinder.Cause.REFUSED))
        fieldsAsDrafted()
    }

    @Test
    fun aLocationFoundAfterTheOwnerLeftIsNotFilledIn() = runTest {
        val finder = finder()
        finder.pressed(permitted = true, rationaleWanted = false)
        runCurrent()

        finder.cancel()
        phone.finds(52.0907, 5.1214)
        runCurrent()

        assertThat(finder.state.value).isEqualTo(LocationFinder.State.Idle)
        assertThat(finder.filledCount.value).isZero()
        fieldsAsDrafted()
    }
}
