package nl.enadeag.carchargeplanner.android.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.afterTheSystemEndedTheApp
import nl.enadeag.carchargeplanner.android.form.CarForm
import nl.enadeag.carchargeplanner.android.form.LocationForm
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.form.WeeklyAwayForm
import nl.enadeag.carchargeplanner.android.form.fillIn
import nl.enadeag.carchargeplanner.android.setup.FakePhoneLocation
import nl.enadeag.carchargeplanner.android.setup.PlaceSearch
import nl.enadeag.carchargeplanner.android.setup.SetUpSession
import nl.enadeag.carchargeplanner.android.setup.SetUpStep
import nl.enadeag.carchargeplanner.android.store.FakeEngineAccess
import nl.enadeag.carchargeplanner.android.store.SaveOutcome
import nl.enadeag.carchargeplanner.android.store.Saves
import nl.enadeag.carchargeplanner.android.store.StartState
import nl.enadeag.carchargeplanner.android.ui.components.clockOf
import nl.enadeag.carchargeplanner.android.ui.setup.SetUpScreen
import nl.enadeag.carchargeplanner.engine.config.Charger
import nl.enadeag.carchargeplanner.engine.config.Coordinates
import nl.enadeag.carchargeplanner.engine.config.ChargePowerChoice
import nl.enadeag.carchargeplanner.engine.config.HomeChargePower
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.config.PlaceName
import nl.enadeag.carchargeplanner.engine.forecast.ConnectionResult
import nl.enadeag.carchargeplanner.engine.forecast.Place
import nl.enadeag.carchargeplanner.engine.forecast.PlaceResults
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Set-up's screen on Robolectric, on its logic with an engine in memory. */
@RunWith(AndroidJUnit4::class)
class SetUpScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val access = FakeEngineAccess(StartState.NotSetUp)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saves = Saves(access, scope)
    private val ended = mutableListOf<SaveOutcome>()
    private val handle = SavedStateHandle()
    private val phone = FakePhoneLocation()
    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val utrecht = Place("Utrecht", Coordinates(52.0907, 5.1214), amsterdam, "Utrecht", "Netherlands", "")
    private val amersfoort = Place("Amersfoort", Coordinates(52.1561, 5.3878), amsterdam, "Utrecht", "Netherlands", "")
    private val longName = Place("Sint-Michielsgestel", Coordinates(51.6417, 5.3528), amsterdam, "North Brabant",
        "Netherlands", "")
    private var colours = lightColorScheme()

    private fun session(on: SavedStateHandle = handle) =
        SetUpSession(on, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access, saves, phone, scope) {
            ended += it
        }

    @After
    fun stop() {
        scope.cancel()
    }

    private fun show(session: SetUpSession = session(), fontScaleTwo: Boolean = false): SetUpSession {
        compose.setContent {
            AppTheme {
                colours = MaterialTheme.colorScheme
                if (fontScaleTwo) AtFontScaleTwo { SetUpScreen(session) } else SetUpScreen(session)
            }
        }
        return session
    }

    /** The step's title, once its place among the steps shows above it. */
    private fun heading(step: Int, title: Int): SemanticsNodeInteraction {
        compose.onNodeWithText(text(R.string.setup_step_of, step, 7)).assertExists()
        return compose.onNodeWithText(text(title))
    }

    private fun click(id: Int) = compose.onNodeWithText(text(id)).performScrollTo().performClick()

    private fun field(label: Int) = compose.onNode(hasSetTextAction() and hasText(text(label), substring = true))

    private fun placeLine(place: String = "Utrecht, Netherlands") =
        compose.onNode(hasText(text(R.string.place_chosen, place)))

    private fun foldRow() = compose.onNodeWithText(text(R.string.coordinates_fold))

    /** Whether the fold of the coordinates and the time zone shows them. */
    private fun foldIsOpen(open: Boolean) {
        foldRow().assertExists()
        val shown = compose.onAllNodes(hasSetTextAction() and hasText(text(R.string.latitude), substring = true))
            .fetchSemanticsNodes().isNotEmpty()
        assertThat(shown).`as`("whether the coordinates show").isEqualTo(open)
    }

    /** Opens a drop-down by its label and chooses an option in its menu, as the owner does. */
    private fun choose(label: Int, option: Int) {
        compose.onNode(hasText(text(label), substring = true)
            and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList)).performScrollTo()
            .performClick()
        compose.waitForIdle()
        // the menu is as tall as the room beside its field, so the option may have to be scrolled to in it
        compose.onNodeWithText(text(option)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** Fills the panels step as the owner does: 20 panels facing south, pitched, placed in 2021. */
    private fun fillPanels() {
        field(R.string.panel_count).performScrollTo().performTextInput("20")
        choose(R.string.panel_direction, R.string.direction_south)
        choose(R.string.panel_tilt, R.string.tilt_pitched)
        field(R.string.panel_year).performScrollTo().performTextInput("2021")
        compose.waitForIdle()
    }

    /** Searches for Utrecht and chooses it, on the location step. */
    private fun chooseUtrecht() {
        field(R.string.place_field).performTextInput("Utrecht")
        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Found(listOf(utrecht)))
        compose.onNodeWithText("Utrecht, Netherlands").performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun theWelcomeSaysThatTheAppAlsoAsksTheProviderAboutOnceAnHourWhileItIsClosed() {
        show()

        compose.onNodeWithText(text(R.string.setup_welcome_background, "Open-Meteo")).performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "nl")
    fun theWelcomeSaysInDutchThatTheAppAlsoAsksTheProviderAboutOnceAnHourWhileItIsClosed() {
        show()

        compose.onNodeWithText("Ook als de app dicht is, vraagt de app ongeveer elk uur aan Open-Meteo om een " +
            "voorspelling, zodat je een melding krijgt voordat een laadvenster begint.").performScrollTo()
            .assertIsDisplayed()
    }

    /** Goes through every step to the check, each one checked as it comes in the language the test runs in. */
    private fun walkEveryStep() {
        val englishOnly = englishOnlyTexts()
        val titles = listOf(R.string.setup_welcome_title, R.string.setup_location_title, R.string.setup_panels_title,
            R.string.setup_car_title, R.string.setup_charger_title, R.string.setup_away_title,
            R.string.setup_check_title)
        titles.forEachIndexed { index, title ->
            heading(index + 1, title).assertExists()
            if (index == 5) {
                click(R.string.away_add)
            }
            compose.assertShowsNoneOf(englishOnly)
            if (index == 1) {
                chooseUtrecht()
            }
            if (index == 2) {
                fillPanels()
                compose.assertShowsNoneOf(englishOnly)
            }
            if (index == 4) {
                choose(R.string.charge_power, R.string.charge_power_other)
                compose.assertShowsNoneOf(englishOnly)
            }
            if (index < titles.size - 1) {
                click(R.string.action_next)
                compose.waitForIdle()
            }
        }
    }

    @Test
    fun everyStepIsInEnglish() {
        show()
        walkEveryStep()
    }

    @Test
    @Config(qualifiers = "nl")
    fun everyStepIsInDutch() {
        show()
        walkEveryStep()
    }

    @Test
    fun everyStepScrollsAndItsControlsAreNamedAndLargeEnoughAtTwiceTheFontSize() {
        val session = show(fontScaleTwo = true)
        for (step in SetUpStep.entries) {
            if (step == SetUpStep.AWAY) {
                click(R.string.away_add)
            }
            compose.waitForIdle()
            compose.assertScrolls()
            compose.assertEveryControlIsNamedAndLargeEnough()
            if (step == SetUpStep.LOCATION) {
                chooseUtrecht()
            }
            if (step == SetUpStep.PANELS) {
                fillPanels()
            }
            if (step == SetUpStep.CAR) {
                click(R.string.more_settings)
                compose.waitForIdle()
                compose.assertScrolls()
                compose.assertEveryControlIsNamedAndLargeEnough()
            }
            if (step == SetUpStep.CHARGER) {
                click(R.string.more_settings)
                compose.waitForIdle()
                compose.assertScrolls()
                compose.assertEveryControlIsNamedAndLargeEnough()
                choose(R.string.charge_power, R.string.charge_power_11)
            }
            if (step != SetUpStep.CHECK) {
                click(R.string.action_next)
            }
        }
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CHECK)
    }

    @Test
    fun thePanelsStepStartsEmptyAndShowsWhatTheEnteredPanelsGiveTogether() {
        val session = show()
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.next()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.use_typical)).assertDoesNotExist()

        click(R.string.action_next)
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.PANELS)
        field(R.string.panel_count).assertIsFocused()
            .assert(hasText(text(R.string.problem_panel_count)))
        listOf(R.string.panel_direction, R.string.panel_tilt).forEach { label ->
            compose.onNode(hasText(text(label), substring = true)
                and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
                .assert(hasText(text(R.string.choose), substring = true))
        }

        fillPanels()

        compose.onNodeWithText(text(R.string.panel_together, "7.2")).performScrollTo().assertIsDisplayed()
        field(R.string.panel_power).assert(hasText(text(R.string.panel_power_hint_typical, 360, "2021"),
            substring = true))
        compose.onNodeWithText(text(R.string.panel_losses), substring = true).assertDoesNotExist()
        click(R.string.more_settings)
        compose.waitForIdle()
        field(R.string.panel_losses).performScrollTo().assertIsDisplayed()
        click(R.string.action_next)
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CAR)
    }

    @Test
    fun nextWithoutAPlaceShowsTheProblemAtTheSearchAndMovesTheFocusThere() {
        show()
        click(R.string.action_next)

        click(R.string.action_next)
        compose.waitForIdle()

        val problem = text(R.string.problem_no_place)
        field(R.string.place_field).assertIsFocused()
            .assert(hasText(problem))
        heading(2, R.string.setup_location_title).assertExists()
    }

    @Test
    fun aProblemGoesWhenTheFieldIsEdited() {
        val session = show()
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        session.flow.charger.choose(HomeChargePower.KW_11)
        repeat(2) { session.next() }
        compose.waitForIdle()
        field(R.string.car_battery).performTextReplacement("sixty")
        click(R.string.action_next)
        compose.waitForIdle()
        field(R.string.car_battery).assertIsFocused()
            .assert(hasText(text(R.string.problem_not_a_number)))

        field(R.string.car_battery).performTextReplacement("60")

    }

    @Test
    fun theKeyboardsSearchKeySearchesInTheAppsLanguageAndEachProblemHasItsText() {
        val session = show()
        session.next()
        compose.waitForIdle()

        field(R.string.place_field).performTextInput("U")
        field(R.string.place_field).performImeAction()
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Failed(PlaceResults.Problem.TOO_SHORT))
        compose.onNodeWithText(text(R.string.place_too_short)).assertExists()

        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Failed(PlaceResults.Problem.UNAVAILABLE))
        compose.onNodeWithText(text(R.string.place_unavailable)).assertExists()
        assertThat(access.searched).containsExactly("U" to "en", "U" to "en")
    }

    @Test
    fun typingOnTheCarStepTakesTheTypicalMarkOfThatFieldOnlyAndChangesNothingElseShown() {
        val session = show()
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        session.flow.charger.choose(HomeChargePower.KW_11)
        repeat(2) { session.next() }
        compose.waitForIdle()
        val before = shownWords()

        field(R.string.car_battery).performTextReplacement("75")
        compose.waitForIdle()

        assertThat(session.flow.config().typical().system()).contains(ConfigSetting.CAR_CONSUMPTION,
            ConfigSetting.CAR_DAILY_DISTANCE).doesNotContain(ConfigSetting.CAR_BATTERY)
        assertThat(shownWords()).isEqualTo(before)
    }

    /** Every text and description on the screen, without what the fields hold. */
    private fun shownWords(): List<String> = compose.onAllNodes(SemanticsMatcher("any node") { true },
        useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
        node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text } +
            node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
    }

    private fun powerMenu() = compose.onNode(hasText(text(R.string.charge_power), substring = true)
        and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))

    /** Goes from the welcome to the charger step, Utrecht chosen and the panels filled in. */
    private fun toTheChargerStep(session: SetUpSession) {
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        repeat(3) { session.next() }
        compose.waitForIdle()
    }

    @Test
    fun theChargerStepStartsWithChooseWithTheRestFoldedAndGoesOnOnlyOnceAPowerIsChosen() {
        val session = show()
        toTheChargerStep(session)
        heading(5, R.string.setup_charger_title).assertExists()
        powerMenu().assert(hasText(text(R.string.choose), substring = true))
            .assert(hasText(text(R.string.charge_power_hint), substring = true))
        field(R.string.charger_min_current).assertDoesNotExist()

        click(R.string.action_next)
        compose.waitForIdle()

        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CHARGER)
        powerMenu().assertIsFocused()
            .assert(hasText(text(R.string.problem_not_chosen)))
        field(R.string.charger_min_current).assertDoesNotExist()
        choose(R.string.charge_power, R.string.charge_power_11)
        powerMenu().assert(hasText(text(R.string.charge_power_11), substring = true))
        click(R.string.action_next)
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.AWAY)
        assertThat(session.flow.config().system().charger()).isEqualTo(Charger(Phases.THREE, 6, 16, 230.0, 0.9))
    }

    @Test
    fun otherOnTheChargerStepAfterARefusedNextUnfoldsTheTypicalValuesMarkedAsTypical() {
        val session = show()
        toTheChargerStep(session)
        click(R.string.action_next)
        compose.waitForIdle()

        powerMenu().performScrollTo().performClick()
        compose.waitForIdle()
        // the problem under the field leaves the menu less room, so "Other" is scrolled to first
        compose.onNodeWithText(text(R.string.charge_power_other)).performScrollTo().performClick()
        compose.waitForIdle()


        field(R.string.charger_min_current).assert(hasText("6"))
        field(R.string.charger_voltage).assert(hasText("230"))
        field(R.string.charger_efficiency).assert(hasText("90"))
        powerMenu().assert(hasText(text(R.string.charge_power_other), substring = true))
        click(R.string.action_next)
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.AWAY)
        assertThat(session.flow.config().typical().system()).containsAll(listOf(ConfigSetting.CHARGER_PHASES,
            ConfigSetting.CHARGER_MIN_CURRENT, ConfigSetting.CHARGER_MAX_CURRENT, ConfigSetting.CHARGER_VOLTAGE,
            ConfigSetting.CHARGER_EFFICIENCY))
    }

    @Test
    fun aChosenPowerIsKeptWhenSetUpComesBackAfterTheSystemEndedTheApp() {
        val session = show()
        toTheChargerStep(session)
        choose(R.string.charge_power, R.string.charge_power_22)

        val again = session(handle.afterTheSystemEndedTheApp()).flow

        assertThat(again.step.value).isEqualTo(SetUpStep.CHARGER)
        assertThat(again.charger.power()).isEqualTo(ChargePowerChoice.KW_22)
        assertThat(again.next()).isTrue()
    }

    @Test
    fun theCheckSaysHowManyDaysCameAlsoForOneAndNone() {
        val session = show()
        toTheCheck(session)
        access.checks.last().complete(ConnectionResult(true, 1, "Received a forecast for 1 day."))
        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.check_works, 1, "Open-Meteo", 1))
            .assertIsDisplayed()

        click(R.string.action_back)
        click(R.string.action_next)
        compose.waitForIdle()
        access.checks.last().complete(ConnectionResult(true, 0, "Received a forecast for 0 days."))

        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.check_works, 0, "Open-Meteo", 0))
            .assertIsDisplayed()
    }

    @Test
    fun aFailedCheckShowsItsEnglishDetailsAndDoesNotBlockFinish() {
        val session = show()
        toTheCheck(session)

        access.checks.last().complete(ConnectionResult(false, 0, "Open-Meteo did not answer."))
        compose.waitForIdle()

        assertEnglish("Open-Meteo did not answer.")
        compose.onNodeWithText(text(R.string.check_again)).assertIsDisplayed()
        click(R.string.action_finish)
        compose.waitForIdle()
        assertThat(ended).containsExactly(SaveOutcome.Saved)
    }

    @Test
    fun aFailedFinishShowsItsEnglishDetailsAndMayBeTriedAgain() {
        val session = show()
        toTheCheck(session)
        access.writeFails = true

        click(R.string.action_finish)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.finish_failed)).assertExists()
        assertEnglish("No space left on device")
        access.writeFails = false
        click(R.string.action_try_again)
        compose.waitForIdle()
        assertThat(ended).containsExactly(SaveOutcome.Saved)
    }

    @Test
    fun finishWaitsWhileItSaves() {
        val session = show()
        toTheCheck(session)
        val gate = CompletableDeferred<Unit>()
        access.readGate = gate

        click(R.string.action_finish)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.finish_saving), substring = true).assertIsNotEnabled()
        compose.activity.onBackPressedDispatcher.onBackPressed()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CHECK)
        gate.complete(Unit)
        compose.waitForIdle()
        assertThat(ended).containsExactly(SaveOutcome.Saved)
    }

    @Test
    fun backOnALaterStepGoesOneStepBackAndOnTheWelcomeLeaves() {
        val session = show()
        click(R.string.action_next)
        compose.waitForIdle()

        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.WELCOME)
        assertThat(compose.activity.isFinishing).isFalse()

        compose.activity.onBackPressedDispatcher.onBackPressed()
        assertThat(compose.activity.isFinishing).isTrue()
    }

    @Test
    fun theTimeZoneIsChosenFromTheListOfZoneIds() {
        val session = show()
        session.next()
        compose.waitForIdle()
        click(R.string.time_zone_change)

        compose.onNode(hasSetTextAction() and hasText(text(R.string.time_zone_filter))).performTextInput("tokyo")
        compose.onNodeWithText("Asia/Tokyo").performClick()
        compose.waitForIdle()

        assertThat(session.flow.location.timeZone()).isEqualTo(ZoneId.of("Asia/Tokyo"))
        compose.onNodeWithText(text(R.string.time_zone_now, "Asia/Tokyo")).assertIsDisplayed()
    }

    @Test
    fun theStepTheTextsAndWhatIsOpenSurviveTurningThePhone() {
        val restoration = StateRestorationTester(compose)
        val session = session()
        restoration.setContent { AppTheme { SetUpScreen(session) } }
        session.next()
        compose.waitForIdle()
        chooseUtrecht()
        foldRow().performScrollTo().performClick()
        field(R.string.place_field).performTextInput("Amersfoort")

        restoration.emulateSavedInstanceStateRestore()

        heading(2, R.string.setup_location_title).assertExists()
        placeLine().assertExists()
        foldIsOpen(true)
        field(R.string.place_field).assert(hasText("Amersfoort"))
    }

    @Test
    fun theCoordinatesFoldedAwayAfterAChoiceStayFoldedAfterTurningThePhone() {
        val restoration = StateRestorationTester(compose)
        val session = session()
        restoration.setContent { AppTheme { SetUpScreen(session) } }
        session.next()
        compose.waitForIdle()
        foldIsOpen(true)
        chooseUtrecht()
        foldIsOpen(false)

        restoration.emulateSavedInstanceStateRestore()

        placeLine().assertExists()
        foldIsOpen(false)
        field(R.string.latitude).assertDoesNotExist()
    }

    @Test
    fun theStepAndTheTextsSurviveTheSystemEndingTheAppAndTypedCoordinatesOpenByThemselves() {
        val restoration = StateRestorationTester(compose)
        var session by mutableStateOf(session())
        restoration.setContent { AppTheme { SetUpScreen(session) } }
        session.next()
        compose.waitForIdle()
        field(R.string.latitude).performTextReplacement("52.1")
        field(R.string.longitude).performTextReplacement("5.1")

        session = session(handle.afterTheSystemEndedTheApp())
        restoration.emulateSavedInstanceStateRestore()

        heading(2, R.string.setup_location_title).assertExists()
        foldIsOpen(true)
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        field(R.string.latitude).assert(hasText("52.1"))
        compose.onNodeWithText(text(R.string.action_next)).assertIsEnabled()
    }

    @Test
    fun aDraftWithTypedCoordinatesShowsThemUnfolded() {
        val first = session()
        first.next()
        first.typeCoordinate(LocationForm.Field.LATITUDE, "52.1")

        show(session(handle.afterTheSystemEndedTheApp()))

        foldIsOpen(true)
        field(R.string.latitude).assertExists()
    }

    @Test
    fun aDraftWithAChosenPlaceShowsItWithTheCoordinatesFolded() {
        val first = session()
        first.next()
        first.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))

        show(session(handle.afterTheSystemEndedTheApp()))

        placeLine().assertExists()
        foldIsOpen(false)
    }

    @Test
    fun eachAwayPeriodNamesItsControlsAndAProblemOfTheSecondTakesTheFocusByItsName() {
        val session = show()
        toTheAwayStep(session)
        click(R.string.away_add)
        click(R.string.away_add)

        val away = session.flow.away
        away.choose(away.rowIds.value[1], WeeklyAwayForm.Field.END, LocalTime.of(7, 0))
        click(R.string.action_next)
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.away_period, 2))).assertExists()
        compose.onNodeWithText(text(R.string.away_weekday, 2)).assertExists()
        awayField(R.string.away_until, 2).assertIsFocused()
        compose.onNodeWithText(text(R.string.problem_not_after_start)).assertExists()
    }

    @Test
    fun withTwoProblemsTheFocusGoesToTheUpperOne() {
        val session = show()
        toTheAwayStep(session)
        click(R.string.away_add)
        click(R.string.away_add)
        val away = session.flow.away
        away.choose(away.rowIds.value[1], WeeklyAwayForm.Field.END, LocalTime.of(7, 0))
        away.choose(away.rowIds.value[0], WeeklyAwayForm.Field.START, LocalTime.of(18, 0))

        click(R.string.action_next)
        compose.waitForIdle()

        awayField(R.string.away_until, 1).assertIsFocused()
        awayField(R.string.away_until, 2).assertIsNotFocused()
    }

    @Test
    fun aValueRefusedAtFinishShowsWhyAndMovesTheFocusToItsField() {
        val session = show()
        toTheCheck(session)
        session.flow.car.edit(CarForm.Field.CONSUMPTION, "0")

        click(R.string.action_finish)
        compose.waitForIdle()

        heading(4, R.string.setup_car_title).assertExists()
        compose.onNodeWithText(text(R.string.setup_refused)).assertExists()
        field(R.string.car_consumption).assertIsFocused()
    }

    @Test
    fun eachPlaceSearchProblemShowsItsText() {
        val session = show()
        session.next()
        compose.waitForIdle()
        field(R.string.place_field).performTextInput("Atlantis")
        val answers = listOf(
            PlaceResults.Failed(PlaceResults.Problem.RATE_LIMITED) to text(R.string.place_busy),
            PlaceResults.Failed(PlaceResults.Problem.BAD_RESPONSE) to text(R.string.place_bad_response),
            null to text(R.string.place_no_search),
            PlaceResults.Found(listOf()) to text(R.string.place_none, "Atlantis"),
        )

        for ((answer, shown) in answers) {
            click(R.string.place_search)
            compose.waitForIdle()
            access.searches.last().complete(answer)
            compose.waitForIdle()
            compose.onNodeWithText(shown).assertExists()
        }
    }

    @Test
    fun thePlacesFoundShowUnderAWordToChooseOne() {
        val session = show()
        session.next()
        compose.waitForIdle()
        field(R.string.place_field).performTextInput("Utrecht")
        click(R.string.place_search)
        compose.waitForIdle()

        access.searches.last().complete(PlaceResults.Found(listOf(utrecht)))
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.place_choose)).assertExists()
        compose.onNodeWithText("Utrecht, Netherlands").assertExists()
    }

    @Test
    fun withoutAPlaceTheTopSaysSoAndTheCoordinatesAreOpen() {
        show()
        click(R.string.action_next)
        click(R.string.action_next)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        foldIsOpen(true)
        compose.onNode(hasText(text(R.string.place_another), substring = true)).assertDoesNotExist()
    }

    @Test
    fun aChosenPlaceShowsAtTheTopFoldsTheCoordinatesAwayAndEmptiesTheField() {
        show()
        click(R.string.action_next)
        click(R.string.action_next)
        compose.waitForIdle()

        chooseUtrecht()

        placeLine().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertDoesNotExist()
        field(R.string.place_field).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,
            AnnotatedString("")))
            .assert(hasText(text(R.string.place_another), substring = true))
        foldIsOpen(false)
        field(R.string.latitude).assertDoesNotExist()
        foldRow().performScrollTo().performClick()
        field(R.string.latitude).assert(hasText("52.0907"))
        compose.onNodeWithText(text(R.string.time_zone_now, amsterdam.id)).assertExists()
    }

    @Test
    fun searchingAgainKeepsThePlaceAtTheTopUntilAnotherIsChosen() {
        val session = show()
        session.next()
        compose.waitForIdle()
        chooseUtrecht()

        field(R.string.place_field).performTextReplacement("Amersfoort")
        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Found(listOf(amersfoort)))
        compose.waitForIdle()

        val line = placeLine().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val search = compose.onNodeWithText(text(R.string.place_search)).fetchSemanticsNode().boundsInRoot
        assertThat(line.bottom).`as`("the line's bottom").isLessThanOrEqualTo(search.top)
        compose.onNodeWithText("Amersfoort, Utrecht, Netherlands").performScrollTo().performClick()
        compose.waitForIdle()
        placeLine().assertDoesNotExist()
        placeLine("Amersfoort, Utrecht, Netherlands").assertIsDisplayed()
        assertThat(session.flow.config().system().place()).contains(PlaceName("Amersfoort, Utrecht, Netherlands"))
    }

    @Test
    fun aFailedSearchLeavesThePlaceAndTheFoldAlone() {
        val session = show()
        session.next()
        compose.waitForIdle()
        chooseUtrecht()
        foldRow().performScrollTo().performClick()

        field(R.string.place_field).performTextInput("Amersfoort")
        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Failed(PlaceResults.Problem.UNAVAILABLE))
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.place_unavailable)).assertExists()
        placeLine().assertExists()
        foldIsOpen(true)
        assertThat(session.flow.config().system().place()).contains(PlaceName("Utrecht, Netherlands"))
    }

    @Test
    fun typingADigitAndPuttingItBackKeepsThePlaceAndARealDifferenceDropsItAtOnce() {
        val session = show()
        session.next()
        compose.waitForIdle()
        chooseUtrecht()
        foldRow().performScrollTo().performClick()

        field(R.string.latitude).performTextReplacement("52.1")
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        placeLine().assertDoesNotExist()
        field(R.string.latitude).performTextReplacement("52.0907")
        placeLine().assertExists()

        field(R.string.longitude).performTextReplacement("5.12")
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        assertThat(session.flow.config().system().place()).isEmpty()
    }

    @Test
    fun aProblemInACoordinateOpensTheFoldAndKeepsItOpenUntilItIsPutRight() {
        val session = show()
        session.next()
        compose.waitForIdle()
        chooseUtrecht()
        foldRow().performScrollTo().performClick()
        field(R.string.latitude).performTextReplacement("91")
        foldRow().performScrollTo().performClick()
        foldIsOpen(false)

        click(R.string.action_next)
        compose.waitForIdle()

        foldIsOpen(true)
        foldRow().performScrollTo().performClick()
        foldIsOpen(true)
        field(R.string.latitude).performTextReplacement("52.0907")
        compose.waitForIdle()
        foldIsOpen(true)
    }

    @Test
    fun aChoiceMovesTheFocusToThePlaceButNotAgainAfterTurningThePhone() {
        val restoration = StateRestorationTester(compose)
        val session = session()
        restoration.setContent { AppTheme { SetUpScreen(session) } }
        session.next()
        compose.waitForIdle()

        chooseUtrecht()

        placeLine().assertIsFocused()
        field(R.string.place_field).performClick()
        restoration.emulateSavedInstanceStateRestore()
        placeLine().assertIsDisplayed().assertIsNotFocused()
    }

    @Test
    fun comingBackToTheStepDoesNotMoveTheFocusToThePlace() {
        val session = show()
        session.next()
        compose.waitForIdle()
        chooseUtrecht()

        click(R.string.action_next)
        compose.waitForIdle()
        click(R.string.action_back)
        compose.waitForIdle()

        heading(2, R.string.setup_location_title).assertExists()
        placeLine().assertIsNotFocused()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun thePlacesFoundAreRowsThatReadAsChoicesAndWrapAtTwiceTheFontSizeOnANarrowPhone() {
        val session = show(fontScaleTwo = true)
        session.next()
        compose.waitForIdle()
        field(R.string.place_field).performTextInput("Sint")
        click(R.string.place_search)
        compose.waitForIdle()

        access.searches.last().complete(PlaceResults.Found(listOf(longName, utrecht)))
        compose.waitForIdle()

        val label = "Sint-Michielsgestel, North Brabant, Netherlands"
        val row = compose.onNode(hasClickAction() and hasText(label)).performScrollTo().assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).fetchSemanticsNode()
        val words = compose.onNode(hasText(label), useUnmergedTree = true).fetchSemanticsNode()
        val layout = mutableListOf<TextLayoutResult>()
        words.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layout)
        assertThat(layout.single().lineCount).isGreaterThan(1)
        assertThat(layout.single().hasVisualOverflow).isFalse()
        assertThat(layout.single().layoutInput.style.color).isEqualTo(colours.onSurface)
        assertThat(row.size.height / row.layoutInfo.density.density).isGreaterThanOrEqualTo(48f)
        assertThat(row.boundsInRoot.bottom).isGreaterThanOrEqualTo(words.boundsInRoot.bottom)
        compose.assertEveryControlIsNamedAndLargeEnough()
    }

    @Test
    fun aDividerSetsThePlacesFoundApartButNotTheFirstFromItsHeading() {
        val session = show()
        session.next()
        compose.waitForIdle()
        field(R.string.place_field).performTextInput("Utrecht")
        click(R.string.place_search)
        compose.waitForIdle()

        access.searches.last().complete(PlaceResults.Found(listOf(utrecht, amersfoort, longName)))
        compose.waitForIdle()

        val heading = compose.onNodeWithText(text(R.string.place_choose), useUnmergedTree = true).fetchSemanticsNode()
            .boundsInRoot
        val rows = listOf("Utrecht, Netherlands", "Amersfoort, Utrecht, Netherlands",
            "Sint-Michielsgestel, North Brabant, Netherlands")
            .map { compose.onNode(hasClickAction() and hasText(it)).fetchSemanticsNode() }
        val density = rows.first().layoutInfo.density.density
        val gaps = rows.zipWithNext { above, below -> below.boundsInRoot.top - above.boundsInRoot.bottom }
        assertThat(gaps).`as`("the gaps between the rows").allSatisfy { assertThat(it).isGreaterThan(0f) }
        // the column's own spacing of 4 dp, with no divider in it
        assertThat(rows.first().boundsInRoot.top - heading.bottom).`as`("the gap under the heading")
            .isLessThan(4 * density + gaps.first())
    }

    @Test
    fun choosingTheSamePlaceAgainMovesTheFocusToItsLineAgain() {
        val session = show()
        session.next()
        compose.waitForIdle()
        chooseUtrecht()
        field(R.string.place_field).performClick()
        placeLine().assertIsNotFocused()

        chooseUtrecht()

        placeLine().assertIsFocused()
    }

    /** Searches for Sint-Michielsgestel, whose name wraps at twice the font size, and chooses it. */
    private fun chooseALongName(): String {
        field(R.string.place_field).performTextInput("Sint")
        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Found(listOf(longName)))
        val label = "Sint-Michielsgestel, North Brabant, Netherlands"
        compose.onNodeWithText(label).performScrollTo().performClick()
        compose.waitForIdle()
        return label
    }

    /** Checks that the line of the place chosen wraps in full and can be scrolled into view. */
    private fun assertTheLineWrapsAndIsInView(label: String) {
        placeLine(label).performScrollTo().assertIsDisplayed()
        val words = compose.onNode(hasText(text(R.string.place_chosen, label)), useUnmergedTree = true)
            .fetchSemanticsNode()
        val layout = mutableListOf<TextLayoutResult>()
        words.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layout)
        assertThat(layout.single().lineCount).isGreaterThan(1)
        assertThat(layout.single().hasVisualOverflow).isFalse()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun theLineOfALongPlaceWrapsAtTwiceTheFontSizeOnANarrowPhone() {
        val session = show(fontScaleTwo = true)
        session.next()
        compose.waitForIdle()

        val label = chooseALongName()

        assertTheLineWrapsAndIsInView(label)
    }

    @Test
    @Config(qualifiers = "w640dp-h320dp")
    fun theLineOfALongPlaceWrapsAtTwiceTheFontSizeOnAPhoneOnItsSide() {
        val session = show(fontScaleTwo = true)
        session.next()
        compose.waitForIdle()

        val label = chooseALongName()

        assertTheLineWrapsAndIsInView(label)
    }

    @Test
    fun theCheckSaysWhatCame() {
        val session = show()
        toTheCheck(session)

        access.checks.last().complete(ConnectionResult(true, 7, "Received a forecast for 7 days."))
        compose.waitForIdle()

        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.check_works, 7, "Open-Meteo", 7))
            .assertExists()
    }

    @Test
    fun theSignKeyPutsAMinusBeforeTheNumberAndTakesItAway() {
        val session = show()
        session.next()
        compose.waitForIdle()
        field(R.string.latitude).performTextReplacement("52.1")
        val sign = compose.onAllNodesWithContentDescription(text(R.string.sign_toggle))[0]

        sign.performScrollTo().performClick()
        field(R.string.latitude).assert(hasText("-52.1"))
        assertThat(session.flow.location.text(LocationForm.Field.LATITUDE)).isEqualTo("-52.1")

        sign.performClick()
        field(R.string.latitude).assert(hasText("52.1"))
    }

    @Test
    fun aChoiceIsAGroupOfRadioButtonsThatShowWhichIsChosen() {
        val session = show()
        toTheAwayStep(session)
        click(R.string.away_add)
        val monday = compose.onNodeWithText(DayOfWeek.MONDAY.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
        val friday = compose.onNodeWithText(DayOfWeek.FRIDAY.getDisplayName(TextStyle.FULL, Locale.ENGLISH))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        monday.assert(radio).assertIsSelected()
        friday.assert(radio).assertIsNotSelected()

        friday.performScrollTo().performClick()

        friday.assertIsSelected()
        monday.assertIsNotSelected()
        val row = session.flow.away.rowIds.value.single()
        assertThat(session.flow.away.text(row, WeeklyAwayForm.Field.WEEKDAY)).isEqualTo("FRIDAY")
    }

    @Test
    fun theTimeZoneDialogsControlsAreNamedAndLargeEnoughAtTwiceTheFontSize() {
        val session = show(fontScaleTwo = true)
        session.next()
        compose.waitForIdle()
        click(R.string.time_zone_change)
        compose.waitForIdle()

        compose.onNode(isDialog()).assertExists()
        compose.assertEveryControlIsNamedAndLargeEnough()
        compose.onNodeWithText(text(R.string.action_cancel)).assertIsDisplayed()
    }

    @Test
    fun theAwayStepAsksOnlyForTheAwayPeriodsAndNoStepAsksForTheHousesUse() {
        val session = show()
        for (step in SetUpStep.entries) {
            compose.onNodeWithText(text(R.string.household_use)).assertDoesNotExist()
            if (step == SetUpStep.LOCATION) {
                session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
            }
            if (step == SetUpStep.PANELS) {
                session.flow.panels.fillIn()
                session.flow.charger.choose(HomeChargePower.KW_11)
            }
            if (step == SetUpStep.AWAY) {
                heading(step.number(), R.string.setup_away_title).assertExists()
                compose.onNodeWithText(text(R.string.setup_away_intro)).assertExists()
            }
            if (step != SetUpStep.CHECK) {
                session.next()
                compose.waitForIdle()
            }
        }
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CHECK)
    }

    @Test
    fun aStepsControlsAreNamedAndLargeEnoughAtTheNormalFontSize() {
        val session = show()
        toTheAwayStep(session)
        click(R.string.away_add)
        compose.waitForIdle()

        compose.assertEveryControlIsNamedAndLargeEnough()
    }

    @Test
    fun onEveryStepOnlyTheLastFieldHasTheKeyboardsDone() {
        val session = show()
        session.next()
        compose.waitForIdle()
        compose.assertOnlyTheLastFieldIsDone()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        session.flow.charger.choose(HomeChargePower.KW_11)
        repeat(3) {
            session.next()
            compose.waitForIdle()
            if (session.flow.step.value == SetUpStep.CAR) {
                compose.assertOnlyTheLastFieldIsDone()
                click(R.string.more_settings)
                compose.waitForIdle()
            }
            if (session.flow.step.value == SetUpStep.CHARGER) {
                click(R.string.more_settings)
                compose.waitForIdle()
            }
            compose.assertOnlyTheLastFieldIsDone()
        }
        session.next()
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.AWAY)

        repeat(2) { click(R.string.away_add) }
        compose.waitForIdle()

        // the away periods' times are chosen on the picker, not typed
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    /** Goes from the welcome to the step with the away periods, Utrecht chosen. */
    private fun toTheAwayStep(session: SetUpSession) {
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        session.flow.charger.choose(HomeChargePower.KW_11)
        repeat(4) { session.next() }
        compose.waitForIdle()
    }

    private fun awayField(label: Int, period: Int) =
        compose.onNode(hasText(text(label, period), substring = true) and hasClickAction()
            and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))

    @Test
    fun anAwayPeriodsTimeIsAButtonThatOpensTheTimePickerAndKeepsTheChosenTime() {
        android.provider.Settings.System.putString(compose.activity.contentResolver,
            android.provider.Settings.System.TIME_12_24, "24")
        val session = show()
        toTheAwayStep(session)
        click(R.string.away_add)
        awayField(R.string.away_from, 1).assert(hasText(clockOf(true, Locale.ENGLISH).format(LocalTime.of(8, 0)),
            substring = true))

        awayField(R.string.away_from, 1).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasContentDescription("10 hours") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.action_ok)).performClick()
        compose.waitForIdle()

        val away = session.flow.away
        assertThat(away.time(away.rowIds.value.single(), WeeklyAwayForm.Field.START)).isEqualTo(LocalTime.of(10, 0))
        awayField(R.string.away_from, 1).assertIsFocused()
    }

    @Test
    fun theTripSurchargeIsFoldedOnTheCarStepAndAProblemInItOpensTheFoldAndTakesTheFocus() {
        val session = show()
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        repeat(2) { session.next() }
        compose.waitForIdle()
        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CAR)
        field(R.string.car_daily_distance).assertExists()
        field(R.string.car_trip_surcharge).assertDoesNotExist()
        session.flow.car.edit(CarForm.Field.TRIP_SURCHARGE, "-1")

        click(R.string.action_next)
        compose.waitForIdle()

        assertThat(session.flow.step.value).isEqualTo(SetUpStep.CAR)
        field(R.string.car_trip_surcharge).assertIsFocused()
            .assert(hasText(text(R.string.problem_from_to, "0", "100")))
    }

    private fun toTheCheck(session: SetUpSession) {
        session.next()
        session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        session.flow.panels.fillIn()
        session.flow.charger.choose(HomeChargePower.KW_11)
        repeat(5) { session.next() }
        compose.waitForIdle()
    }

    /** The details are on screen in the sentence that says they are English. */
    private fun assertEnglish(details: String) {
        compose.onNodeWithText(text(R.string.details_in_english, details), useUnmergedTree = true).performScrollTo()
            .assertIsDisplayed()
    }

    /** Android's answer to the question the activity asked last, as the activity hands it to the Activity Result API. */
    private fun androidAnswers(granted: Boolean): Array<String> {
        val asked = shadowOf(compose.activity).lastRequestedPermission
        compose.runOnUiThread {
            compose.activity.activityResultRegistry.dispatchResult(asked.requestCode, Activity.RESULT_OK, Intent()
                .putExtra(RequestMultiplePermissions.EXTRA_PERMISSIONS, asked.requestedPermissions)
                .putExtra(RequestMultiplePermissions.EXTRA_PERMISSION_GRANT_RESULTS,
                    intArrayOf(if (granted) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED)))
        }
        compose.waitForIdle()
        return asked.requestedPermissions
    }

    @Test
    fun aRefusalAndroidNoLongerAsksAboutLeadsToTheAppsOwnPageOfAndroidsSettings() {
        val session = show()
        compose.runOnIdle { session.next() }

        click(R.string.phone_location_use)
        compose.waitForIdle()
        assertThat(androidAnswers(granted = false)).containsExactly(Manifest.permission.ACCESS_COARSE_LOCATION)

        compose.onNodeWithText(text(R.string.phone_location_refused_for_good)).assertExists()
        click(R.string.phone_location_open_settings)
        val started = shadowOf(compose.activity).nextStartedActivity
        assertThat(started.action).isEqualTo(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        assertThat(started.data).isEqualTo(Uri.fromParts("package", compose.activity.packageName, null))
    }

    @Test
    fun afterAnEarlierRefusalADialogSaysWhyBeforeAndroidAsksAgain() {
        shadowOf(compose.activity.packageManager)
            .setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION, true)
        val session = show()
        compose.runOnIdle { session.next() }

        click(R.string.phone_location_use)
        compose.onNode(isDialog()).assertExists()
        compose.onNodeWithText(text(R.string.phone_location_why)).assertIsDisplayed()
        assertThat(shadowOf(compose.activity).lastRequestedPermission).`as`("asked before the dialog").isNull()
        compose.onNodeWithText(text(R.string.phone_location_why_continue)).performClick()
        compose.waitForIdle()

        androidAnswers(granted = false)
        compose.onNodeWithText(text(R.string.phone_location_refused)).assertExists()
        compose.onNodeWithText(text(R.string.phone_location_open_settings)).assertDoesNotExist()
    }

    @Test
    fun thePhonesLocationFilledInSaysSoOpensTheCoordinatesAndTakesTheFocusToTheLatitude() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val session = show()
        compose.runOnIdle {
            session.next()
            session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        }
        foldIsOpen(false)
        phone.finds(50.845, 4.355)

        click(R.string.phone_location_use)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.phone_location_filled, "50.85", "4.36")).assertExists()
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        foldIsOpen(true)
        field(R.string.latitude).assert(hasText("50.85", substring = true)).assertIsFocused()
    }

    @Test
    fun theAppGoingToTheBackgroundStopsFindingThePhonesLocation() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val session = show()
        compose.runOnIdle {
            session.next()
            session.choose(PlaceSearch.Result(utrecht, "Utrecht, Netherlands"))
        }
        click(R.string.phone_location_use)
        compose.onNodeWithText(text(R.string.phone_location_finding)).assertExists()

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        phone.finds(50.845, 4.355)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.phone_location_use)).assertExists()
        compose.onNodeWithText(text(R.string.phone_location_filled, "50.85", "4.36")).assertDoesNotExist()
        assertThat(session.flow.location.text(LocationForm.Field.LATITUDE)).isEqualTo("52.0907")
    }
}
