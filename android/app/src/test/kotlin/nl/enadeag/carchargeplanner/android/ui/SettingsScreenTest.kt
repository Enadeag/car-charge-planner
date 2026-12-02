package nl.enadeag.carchargeplanner.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Duration
import java.time.LocalTime
import java.time.Year
import java.time.ZoneId
import java.util.Locale
import java.util.Optional
import java.util.OptionalInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.afterTheSystemEndedTheApp
import nl.enadeag.carchargeplanner.android.form.CarForm
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.form.PlanningForm
import nl.enadeag.carchargeplanner.android.form.WeeklyAwayForm
import nl.enadeag.carchargeplanner.android.prefs.WifiOnly
import nl.enadeag.carchargeplanner.android.settings.SettingsPage
import nl.enadeag.carchargeplanner.android.settings.SettingsSession
import nl.enadeag.carchargeplanner.android.setup.FakePhoneLocation
import nl.enadeag.carchargeplanner.android.store.FakeEngineAccess
import nl.enadeag.carchargeplanner.android.store.Saves
import nl.enadeag.carchargeplanner.android.store.StartState
import nl.enadeag.carchargeplanner.android.ui.components.DISTANCE_UNIT
import nl.enadeag.carchargeplanner.android.ui.components.clockOf
import nl.enadeag.carchargeplanner.android.ui.settings.SettingsIcons
import nl.enadeag.carchargeplanner.android.ui.settings.SettingsScreen
import nl.enadeag.carchargeplanner.android.ui.settings.icon
import nl.enadeag.carchargeplanner.android.ui.settings.title
import nl.enadeag.carchargeplanner.engine.config.Coordinates
import nl.enadeag.carchargeplanner.engine.config.EngineConfig
import nl.enadeag.carchargeplanner.engine.config.ForecastSelection
import nl.enadeag.carchargeplanner.engine.config.Charger
import nl.enadeag.carchargeplanner.engine.config.House
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.config.PanelArray
import nl.enadeag.carchargeplanner.engine.config.PanelSize
import nl.enadeag.carchargeplanner.engine.config.PlaceName
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences
import nl.enadeag.carchargeplanner.engine.config.ProviderId
import nl.enadeag.carchargeplanner.engine.config.TypicalValues
import nl.enadeag.carchargeplanner.engine.setting.ConfigSetting
import nl.enadeag.carchargeplanner.engine.forecast.ConnectionResult
import nl.enadeag.carchargeplanner.engine.forecast.Place
import nl.enadeag.carchargeplanner.engine.forecast.PlaceResults
import nl.enadeag.carchargeplanner.engine.forecast.ProviderInfo
import nl.enadeag.carchargeplanner.engine.forecast.SettingSpec
import nl.enadeag.carchargeplanner.engine.secrets.Secrets
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Settings' screen on Robolectric, on its logic with an engine in memory. */
@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val openMeteo = ProviderId("open-meteo")
    private val draft = EngineConfig.setUpDraft(amsterdam, openMeteo)
    private val stored = draft.withSystem(draft.system().withUnnamedLocation(Coordinates(52.0907, 5.1214), amsterdam),
        draft.typical())
    private val access = FakeEngineAccess(StartState.Ready(stored))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val saves = Saves(access, scope)
    private val handle = SavedStateHandle()
    private val phone = FakePhoneLocation()
    private var closed = 0

    @After
    fun stop() {
        scope.cancel()
    }

    private var errorColour = Color.Unspecified

    private var onSurfaceVariant = Color.Unspecified

    private fun session(on: SavedStateHandle = handle, config: EngineConfig = stored) = SettingsSession(on,
        NumberText(compose.activity.resources.configuration.locales[0]), { amsterdam }, { "en" }, access, saves,
        phone, scope, Dispatchers.Main.immediate, config, { closed++ }) { }

    /** The "Wi-Fi only" switch in memory, with every switch the screen asked for. */
    private class Switch : WifiOnly {
        val now = MutableStateFlow(false)
        val asked = mutableListOf<Boolean>()

        override val on: Flow<Boolean> = now

        override fun switch(on: Boolean) {
            asked += on
            now.value = on
        }
    }

    private val wifiOnly = Switch()

    private fun show(session: SettingsSession = session(), fontScaleTwo: Boolean = false): SettingsSession {
        compose.setContent {
            AppTheme {
                errorColour = MaterialTheme.colorScheme.error
                onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
                val page by session.page.collectAsState()
                if (fontScaleTwo) {
                    AtFontScaleTwo { SettingsScreen(session, page, wifiOnly) }
                } else {
                    SettingsScreen(session, page, wifiOnly)
                }
            }
        }
        compose.waitForIdle()
        return session
    }

    /** Clicks a control, scrolled to first when it is on the page, not in the top app bar or a dialog. */
    private fun click(id: Int, vararg args: Any) {
        val control = compose.onNodeWithText(text(id, *args))
        if (hasAnyAncestor(hasScrollAction()).matches(control.fetchSemanticsNode())) {
            control.performScrollTo()
        }
        control.performClick()
    }

    private fun open(page: SettingsPage) {
        click(page.title())
        compose.waitForIdle()
    }

    private fun pageScroll() = compose.onAllNodes(hasScrollAction()).onFirst()
        .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun up() = compose.onNodeWithContentDescription(text(R.string.action_up)).performClick()

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label, substring = true))

    private fun title(page: SettingsPage) = compose.onNode(hasText(text(page.title())) and !hasClickAction())

    private val apiKey get() = field(text(R.string.provider_setting_of, text(R.string.provider_api_key), "Open-Meteo"))

    private val baseUrl get() = field(text(R.string.provider_setting_of, text(R.string.provider_base_url), "Open-Meteo"))

    private val keyAndServer get() = text(R.string.provider_fold_key_and_server)

    /** A provider's fold on the Forecast page, by the name its row shows. */
    private fun providerFold(name: String) = compose.onNode(hasClickAction() and hasText(name))

    /**
     * Whether a provider's fold shows what it holds: the server address under "API key and server", the API key under
     * "API key".
     *
     * @param provider whose fold it is; Open-Meteo's for "API key and server", Forecast.Solar's for "API key"
     */
    private fun providerFoldIsOpen(name: String, open: Boolean, provider: String =
        if (name == keyAndServer) "Open-Meteo" else "Forecast.Solar") {
        providerFold(name).assertExists()
        val inside = if (name == keyAndServer) text(R.string.provider_base_url) else text(R.string.provider_api_key)
        val field = hasSetTextAction() and hasText(text(R.string.provider_setting_of, inside, provider))
        val shown = compose.onAllNodes(field).fetchSemanticsNodes().isNotEmpty()
        assertThat(shown).`as`("whether the fold %s is open", name).isEqualTo(open)
    }

    /** Presses a provider's fold row, by default Open-Meteo's, with its server address and API key. */
    private fun pressProviderFold(name: String = keyAndServer) {
        providerFold(name).performScrollTo().performClick()
        compose.waitForIdle()
    }

    /** Opens every page from the list and goes back, each checked as it comes in the language the test runs in. */
    private fun walkEveryPage() {
        val englishOnly = englishOnlyTexts()
        compose.onNode(hasText(text(R.string.settings_title))).assertExists()
        compose.assertShowsNoneOf(englishOnly)
        for (page in SettingsPage.entries) {
            open(page)
            title(page).assertExists()
            if (page == SettingsPage.AWAY) {
                click(R.string.away_add)
            }
            compose.assertShowsNoneOf(englishOnly)
            up()
            compose.waitForIdle()
            if (page == SettingsPage.AWAY) {
                compose.assertShowsNoneOf(englishOnly)
                click(R.string.discard)
                compose.waitForIdle()
            }
        }
    }

    @Test
    fun everyPageIsInEnglish() {
        show()
        walkEveryPage()
    }

    @Test
    @Config(qualifiers = "nl")
    fun everyPageIsInDutch() {
        show()
        walkEveryPage()
    }

    @Test
    fun theListAndEveryPageScrollAndTheirControlsAreNamedAndLargeEnoughAtTwiceTheFontSize() {
        val session = show(fontScaleTwo = true)
        compose.assertScrolls()
        compose.assertEveryControlIsNamedAndLargeEnough()
        for (page in SettingsPage.entries) {
            session.open(page)
            compose.waitForIdle()
            when (page) {
                SettingsPage.SOLAR -> click(R.string.panel_add)
                SettingsPage.CHARGER, SettingsPage.CAR_AND_HOUSE, SettingsPage.PLANNING -> click(R.string.more_settings)
                SettingsPage.FORECAST -> {
                    pressProviderFold()
                    pressProviderFold(text(R.string.provider_api_key))
                }
                SettingsPage.AWAY -> click(R.string.away_add)
                else -> Unit
            }
            compose.waitForIdle()
            compose.assertScrolls()
            compose.assertEveryControlIsNamedAndLargeEnough()
            session.back()
            session.discard()
            compose.waitForIdle()
        }
    }

    @Test
    fun eachRowSaysWhatThePageHoldsNow() {
        show()

        val kwp = NumberText(Locale.ENGLISH).write(stored.system().panels().single().kwp(), 1)
        compose.onNodeWithText(compose.activity.resources.getQuantityString(R.plurals.settings_solar_summary, 1, 1,
            kwp)).assertExists()
        compose.onNodeWithText(text(R.string.settings_location_summary, "52.0907", "5.1214")).assertExists()
        compose.onNodeWithText("Europe/Amsterdam", substring = true).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_forecast_summary_alone, "Open-Meteo")).assertExists()
        compose.onNodeWithText(text(R.string.settings_away_none)).assertExists()
    }

    @Test
    fun theCarAndHouseRowGivesTheBatteryOnly() {
        show()

        val battery = NumberText(Locale.ENGLISH).write(stored.system().car().usableBatteryKwh(), 1)
        compose.onNodeWithText("Battery $battery kWh").assertExists()
    }

    @Test
    @Config(qualifiers = "nl")
    fun inDutchTheCarAndHouseRowGivesTheBatteryOnly() {
        show()

        val battery = NumberText(Locale.forLanguageTag("nl")).write(stored.system().car().usableBatteryKwh(), 1)
        compose.onNodeWithText("Accu $battery kWh").assertExists()
    }

    private fun fold() = compose.onNodeWithText(text(R.string.more_settings))

    /** The fields a page folds away under More settings, one per page that has the fold. */
    private val foldedAway = listOf(R.string.household_use, R.string.planning_margin, R.string.charger_min_current)

    /** Whether the page's fold under More settings shows what it holds. */
    private fun foldIsOpen(open: Boolean) {
        fold().assertExists()
        val shown = foldedAway.any {
            compose.onAllNodes(hasSetTextAction() and hasText(text(it), substring = true)).fetchSemanticsNodes()
                .isNotEmpty()
        }
        assertThat(shown).`as`("whether the fold under More settings is open").isEqualTo(open)
    }

    @Test
    fun theHousesUseIsFoldedAwayAlsoWhenItIsNotTheTypicalOneAndAnUntouchedOneIsSavedExactly() {
        val own = stored.withSystem(stored.system().withHouseAndCar(House(0.123), stored.system().car()),
            TypicalValues.NONE)
        access.settings = StartState.Ready(own)
        show(session(config = own))
        open(SettingsPage.CAR_AND_HOUSE)

        foldIsOpen(false)
        compose.onNode(hasText("House")).assertDoesNotExist()
        field(text(R.string.household_use)).assertDoesNotExist()
        compose.onAllNodesWithText(text(R.string.use_typical)).assertCountEquals(1)
        click(R.string.more_settings)
        field(text(R.string.household_use)).assert(hasText("3.0"))
            .assert(hasText(text(R.string.household_use_hint), substring = true))
        compose.onAllNodesWithText(text(R.string.use_typical)).assertCountEquals(2)
        compose.assertOnlyTheLastFieldIsDone()

        field(text(R.string.car_battery)).performTextReplacement("75")
        click(R.string.action_save)
        compose.waitForIdle()

        val saved = (access.settings as StartState.Ready).config.system()
        assertThat(saved.car().usableBatteryKwh()).isEqualTo(75.0)
        assertThat(saved.house()).isEqualTo(House(0.123))
    }

    @Test
    fun aProblemInTheHousesUseOpensTheFoldWhichStaysOpenUntilItIsPutRight() {
        show()
        open(SettingsPage.CAR_AND_HOUSE)
        click(R.string.more_settings)
        field(text(R.string.household_use)).performTextReplacement("-1")
        click(R.string.more_settings)
        foldIsOpen(false)

        click(R.string.action_save)
        compose.waitForIdle()

        foldIsOpen(true)
        field(text(R.string.household_use)).assertIsFocused()
            .assert(hasText(text(R.string.problem_at_least, "0")))
        assertThat(access.written).isEmpty()
        click(R.string.more_settings)
        foldIsOpen(true)

        field(text(R.string.household_use)).performTextReplacement("480")
        compose.waitForIdle()
        foldIsOpen(true)
        click(R.string.more_settings)
        foldIsOpen(false)
        click(R.string.action_save)
        compose.waitForIdle()

        assertThat((access.settings as StartState.Ready).config.system().house()).isEqualTo(House(20.0))
    }

    private fun timeButton(name: String) = compose.onNode(hasText(name, substring = true) and hasClickAction()
        and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))

    private fun clock(hours: String) {
        Settings.System.putString(compose.activity.contentResolver, Settings.System.TIME_12_24, hours)
    }

    private fun savedPlanning() = (access.settings as StartState.Ready).config.planning()

    private fun withPlanning(planning: PlanningPreferences): EngineConfig {
        val own = stored.withPlanning(planning)
        access.settings = StartState.Ready(own)
        return own
    }

    private fun leadMenu() = compose.onNode(hasText(text(R.string.planning_lead), substring = true)
        and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))

    private fun ahead(minutes: Int) =
        compose.activity.resources.getQuantityString(R.plurals.planning_lead_ahead, minutes, minutes)

    @Test
    fun thePlanningPageShowsTheLevelsTheHoursAndTheLeadWithTheRestFoldedUnderMoreSettings() {
        show()
        open(SettingsPage.PLANNING)

        field(text(R.string.planning_target)).assertExists()
        timeButton(text(R.string.planning_hours_until)).assertExists()
        leadMenu().assert(hasText(ahead(15), substring = true))
            .assert(hasText(text(R.string.planning_lead_hint), substring = true))
        foldIsOpen(false)
        listOf(R.string.planning_margin, R.string.planning_tolerance, R.string.planning_min_window).forEach {
            field(text(it)).assertDoesNotExist()
        }

        click(R.string.more_settings)

        listOf(R.string.planning_margin, R.string.planning_tolerance, R.string.planning_min_window).forEach {
            field(text(it)).assertExists()
        }
    }

    @Test
    fun theLeadIsChosenFromTheStartToAnHourAhead() {
        show()
        open(SettingsPage.PLANNING)

        leadMenu().performScrollTo().performClick()
        compose.waitForIdle()
        listOf(text(R.string.planning_lead_at_start), ahead(5), ahead(10), ahead(30), ahead(60)).forEach {
            compose.onNodeWithText(it).assertExists()
        }
        compose.onNodeWithText(text(R.string.planning_lead_at_start)).performClick()
        compose.waitForIdle()
        leadMenu().assert(hasText(text(R.string.planning_lead_at_start), substring = true))
        click(R.string.action_save)
        compose.waitForIdle()

        assertThat(savedPlanning().notifyLead()).isZero()
    }

    @Test
    fun aStoredLeadThatIsNoneOfTheChoicesIsKeptExactlyWhenAnotherValueIsSaved() {
        show(session(config = withLeadOf20Minutes()))
        open(SettingsPage.PLANNING)
        field(text(R.string.planning_target)).performTextReplacement("90")

        click(R.string.action_save)
        compose.waitForIdle()

        assertThat(savedPlanning().notifyLead()).isEqualTo(Duration.ofMinutes(20))
        assertThat(savedPlanning().targetPct().value()).isEqualTo(90.0)
    }

    private fun withLeadOf20Minutes(): EngineConfig {
        val recommended = PlanningPreferences.RECOMMENDED
        return withPlanning(PlanningPreferences(recommended.minimumPct(), recommended.targetPct(), recommended.margin(),
            recommended.importToleranceKwh(), recommended.minWindow(), Duration.ofMinutes(20)))
    }

    @Test
    fun aStoredLeadThatIsNoneOfTheChoicesIsARowOfItsOwnUntilAnotherIsChosen() {
        show(session(config = withLeadOf20Minutes()))
        open(SettingsPage.PLANNING)
        leadMenu().assert(hasText(ahead(20), substring = true))

        leadMenu().performScrollTo().performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText(ahead(20)).assertCountEquals(2)
        compose.onNodeWithText(ahead(30)).performClick()
        compose.waitForIdle()
        leadMenu().performClick()
        compose.waitForIdle()

        compose.onNodeWithText(ahead(20)).assertDoesNotExist()
        compose.onAllNodesWithText(ahead(30)).assertCountEquals(2)
    }

    @Test
    fun theChargingHoursShowOnThePhonesTwelveOrTwentyFourHourClock() {
        clock("12")
        show()
        open(SettingsPage.PLANNING)

        timeButton(text(R.string.planning_hours_from))
            .assert(hasText(clockOf(false, Locale.ENGLISH).format(LocalTime.of(7, 0)), substring = true))
    }

    @Test
    fun aChargingHoursButtonOpensTheTimePickerWhoseOkPutsTheTimeAndTheFocusBackOnTheButton() {
        clock("24")
        val session = show()
        open(SettingsPage.PLANNING)

        timeButton(text(R.string.planning_hours_from)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.planning_hours_from)) and hasAnyAncestor(isDialog()))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.one_off_keyboard)).assertExists()
        compose.onNode(hasContentDescription("10 hours") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.action_ok)).performClick()
        compose.waitForIdle()

        assertThat(session.forms.planning.time(PlanningForm.Field.CHARGING_START)).isEqualTo(LocalTime.of(10, 0))
        timeButton(text(R.string.planning_hours_from)).assert(hasText("10:00", substring = true)).assertIsFocused()
        click(R.string.action_save)
        compose.waitForIdle()
        assertThat(savedPlanning().chargingHours().start()).isEqualTo(LocalTime.of(10, 0))
    }

    @Test
    fun chargingHoursThatEndWhenTheyStartShowTheProblemUnderTheUntilButtonWhichTakesTheFocus() {
        val session = show()
        open(SettingsPage.PLANNING)
        session.forms.planning.choose(PlanningForm.Field.CHARGING_END, LocalTime.of(7, 0))

        click(R.string.action_save)
        compose.waitForIdle()

        timeButton(text(R.string.planning_hours_until)).assertIsFocused()
        compose.onNodeWithText(text(R.string.problem_same_as_start)).assertExists()
        assertThat(access.written).isEmpty()
    }

    @Test
    fun aProblemInAFoldedPlanningFieldOpensTheFoldTakesTheFocusAndKeepsItOpenAfterItIsPutRight() {
        show()
        open(SettingsPage.PLANNING)
        click(R.string.more_settings)
        field(text(R.string.planning_min_window)).performTextReplacement("0")
        click(R.string.more_settings)
        foldIsOpen(false)

        click(R.string.action_save)
        compose.waitForIdle()

        foldIsOpen(true)
        field(text(R.string.planning_min_window)).assertIsFocused()
            .assert(hasText(text(R.string.problem_more_than, "0")))
        click(R.string.more_settings)
        foldIsOpen(true)

        field(text(R.string.planning_min_window)).performTextReplacement("30")
        compose.waitForIdle()
        foldIsOpen(true)
        click(R.string.more_settings)
        foldIsOpen(false)
    }

    @Test
    fun theTripSurchargeIsFoldedWithTheHouseholdUseAndAProblemInItOpensTheFoldAndTakesTheFocus() {
        show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_daily_distance)).assert(hasText(DISTANCE_UNIT, substring = true))
            .assert(hasText(text(R.string.car_daily_distance_hint), substring = true))
        field(text(R.string.car_trip_surcharge)).assertDoesNotExist()
        compose.onAllNodesWithText(text(R.string.more_settings)).assertCountEquals(1)
        click(R.string.more_settings)
        field(text(R.string.car_trip_surcharge)).performTextReplacement("101")
        click(R.string.more_settings)
        foldIsOpen(false)

        click(R.string.action_save)
        compose.waitForIdle()

        foldIsOpen(true)
        field(text(R.string.car_trip_surcharge)).assertIsFocused()
        field(text(R.string.household_use)).assertExists()
        assertThat(access.written).isEmpty()
    }

    private fun withCharger(charger: Charger): EngineConfig {
        val own = stored.withSystem(stored.system().withCharger(charger), TypicalValues.NONE)
        access.settings = StartState.Ready(own)
        return own
    }

    private fun savedCharger() = (access.settings as StartState.Ready).config.system().charger()

    private fun powerMenu() = compose.onNode(hasText(text(R.string.charge_power), substring = true)
        and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))

    /** Opens the charge power's drop-down and chooses an option in its menu, as the owner does. */
    private fun choosePower(option: Int) {
        powerMenu().performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(option)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theChargerRowGivesThePowerTheValuesStandFor() {
        show()

        compose.onNodeWithText("3.7 kW").assertExists()
    }

    @Test
    fun theChargerRowGivesThePhasesAndTheCurrentsForOther() {
        show(session(config = withCharger(Charger(Phases.ONE, 6, 16, 240.0, 0.9))))

        compose.onNodeWithText(text(R.string.settings_charger_summary, text(R.string.phases_one), 6, 16))
            .assertExists()
        compose.onNodeWithText("3.7 kW", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "nl")
    fun inDutchTheChargerRowWritesThePowerWithADecimalComma() {
        show(session(config = withCharger(Charger(Phases.ONE, 6, 32, 230.0, 0.9))))

        compose.onNodeWithText("7,4 kW").assertExists()
        open(SettingsPage.CHARGER)
        powerMenu().assert(hasText("7,4 kW", substring = true))
            .assert(hasText("Laadvermogen thuis", substring = true))
        choosePower(R.string.charge_power_other)
        powerMenu().assert(hasText("Anders", substring = true))
    }

    @Test
    @Config(qualifiers = "nl")
    fun inDutchTheChargerRowGivesThePhasesAndTheCurrentsForOther() {
        show(session(config = withCharger(Charger(Phases.ONE, 6, 16, 240.0, 0.9))))

        compose.onNodeWithText("Eén fase, 6 tot 16 A").assertExists()
    }

    @Test
    fun theChargerPageShowsThePowerWithTheRestFoldedAndOtherUnfoldsItChangingNoValue() {
        show()
        open(SettingsPage.CHARGER)
        powerMenu().assert(hasText("3.7 kW", substring = true))
            .assert(hasText(text(R.string.charge_power_hint), substring = true))
        foldIsOpen(false)
        field(text(R.string.charger_max_current)).assertDoesNotExist()

        choosePower(R.string.charge_power_other)

        foldIsOpen(true)
        powerMenu().assert(hasText(text(R.string.charge_power_other), substring = true))
        field(text(R.string.charger_max_current)).assert(hasText("16"))
        field(text(R.string.charger_max_current)).performTextReplacement("32")
        compose.waitForIdle()
        powerMenu().assert(hasText("7.4 kW", substring = true))
        click(R.string.action_save)
        compose.waitForIdle()
        assertThat(savedCharger()).isEqualTo(Charger(Phases.ONE, 6, 32, 230.0, 0.9))
    }

    @Test
    fun aStoredChargerOfNoneOfThePowersShowsOtherWithTheFoldOpen() {
        show(session(config = withCharger(Charger(Phases.THREE, 6, 25, 230.0, 0.9))))
        open(SettingsPage.CHARGER)

        powerMenu().assert(hasText(text(R.string.charge_power_other), substring = true))
        foldIsOpen(true)
    }

    @Test
    fun aPowerWhoseMaximumEndsBelowATypedMinimumOpensTheFoldWithTheProblemAtTheMaximum() {
        show(session(config = withCharger(Charger(Phases.ONE, 6, 32, 230.0, 0.9))))
        open(SettingsPage.CHARGER)
        click(R.string.more_settings)
        field(text(R.string.charger_min_current)).performTextReplacement("20")
        click(R.string.more_settings)
        choosePower(R.string.charge_power_11)
        foldIsOpen(false)

        click(R.string.action_save)
        compose.waitForIdle()

        foldIsOpen(true)
        field(text(R.string.charger_max_current)).assertIsFocused().assert(hasText("16"))
        field(text(R.string.charger_min_current)).assert(hasText("20"))
        assertThat(access.written).isEmpty()
        click(R.string.more_settings)
        foldIsOpen(true)
    }

    @Test
    fun iDontKnowInsideTheChargerFoldSetsTheMinimumTheVoltageAndTheEfficiencyOnly() {
        show(session(config = withCharger(Charger(Phases.THREE, 8, 32, 400.0, 0.95))))
        open(SettingsPage.CHARGER)

        click(R.string.use_typical)
        compose.waitForIdle()
        powerMenu().assert(hasText("22 kW", substring = true))
        click(R.string.action_save)
        compose.waitForIdle()

        assertThat(savedCharger()).isEqualTo(Charger(Phases.THREE, 6, 32, 230.0, 0.9))
        assertThat((access.settings as StartState.Ready).config.typical().system()).containsExactlyInAnyOrder(
            ConfigSetting.CHARGER_MIN_CURRENT, ConfigSetting.CHARGER_VOLTAGE, ConfigSetting.CHARGER_EFFICIENCY)
    }

    /** Dutch numbers have a decimal comma, so a semicolon keeps the latitude and the longitude apart. */
    @Test
    @Config(qualifiers = "nl")
    fun theLocationRowInDutchPutsASemicolonBetweenTheCoordinates() {
        show()

        compose.onNodeWithText("52,0907; 5,1214").assertExists()
    }

    @Test
    fun theLocationRowGivesThePlaceNameInPlaceOfTheCoordinates() {
        show(session(config = stored.withSystem(stored.system().withPlace(Coordinates(52.0907, 5.1214), amsterdam,
            PlaceName("Utrecht, Netherlands")), stored.typical())))

        compose.onNodeWithText("Utrecht, Netherlands").assertExists()
        compose.onNodeWithText(text(R.string.settings_location_summary, "52.0907", "5.1214")).assertDoesNotExist()
    }

    @Test
    fun theSolarRowGivesACountedArraysPeakPowerWithOneDecimal() {
        val counted = stored.withSystem(stored.system().withPanels(listOf(PanelArray("roof",
            PanelSize.Panels(10, OptionalInt.empty(), Optional.of(Year.of(2021))), 35.0, 0.0, 0.14))),
            TypicalValues.NONE)
        show(session(config = counted))

        compose.onNodeWithText("1 array, 3.6 kWp").assertExists()
    }

    @Test
    fun aRowOpensItsPage() {
        val session = show()

        open(SettingsPage.CHARGER)

        assertThat(session.page.value).isEqualTo(SettingsPage.CHARGER)
        title(SettingsPage.CHARGER).assertExists()
    }

    @Test
    fun saveInTheTopAppBarSavesThePageWhichStaysOpenAndSaysSoInASnackbar() {
        val session = show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")

        compose.onNodeWithText(text(R.string.action_save)).assert(!hasAnyAncestor(hasScrollAction())).performClick()
        compose.waitForIdle()

        assertThat((access.settings as StartState.Ready).config.system().car().usableBatteryKwh()).isEqualTo(75.0)
        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
        // Material's snackbar, outside the page that scrolls
        compose.onNodeWithText(text(R.string.settings_saved)).assert(!hasAnyAncestor(hasScrollAction()))
        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Idle)
        field(text(R.string.car_battery)).assert(hasText("75.0"))
        up()
        compose.waitForIdle()
        assertThat(session.page.value).isNull()
        // the snackbar stays while the list opens
        compose.onNodeWithText(text(R.string.settings_saved)).assertIsDisplayed()
    }

    @Test
    fun aSecondSavesSnackbarReplacesTheFirstInsteadOfWaitingBehindIt() {
        val session = show()
        open(SettingsPage.CAR_AND_HOUSE)
        compose.mainClock.autoAdvance = false

        repeat(2) { time ->
            session.forms.car.edit(CarForm.Field.BATTERY, "7$time")
            compose.runOnIdle { session.save() }
            compose.mainClock.advanceTimeBy(1_000)
        }
        compose.onNodeWithText(text(R.string.settings_saved)).assertExists()
        compose.mainClock.advanceTimeBy(5_500)

        compose.onNodeWithText(text(R.string.settings_saved)).assertDoesNotExist()
    }

    @Test
    fun aFailedSaveFromTheBottomOfThePageScrollsBackToItsReason() {
        val session = show(fontScaleTwo = true)
        open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")
        access.writeFails = true
        compose.onNodeWithText(text(R.string.more_settings)).performScrollTo()
        compose.onNodeWithText(text(R.string.settings_save_failed)).assertDoesNotExist()

        compose.onNodeWithText(text(R.string.action_save)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.settings_save_failed)).assertIsDisplayed()
    }

    @Test
    fun aSuccessfulSaveFromTheBottomOfThePageLeavesTheScrollWhereItWas() {
        val session = show(fontScaleTwo = true)
        open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")
        access.writeFails = true
        compose.onNodeWithText(text(R.string.action_save)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.settings_save_failed)).assertIsDisplayed()
        access.writeFails = false
        compose.onNodeWithText(text(R.string.more_settings)).performScrollTo()
        assertThat(pageScroll()).isGreaterThan(0f)

        val reading = CompletableDeferred<Unit>()
        access.readGate = reading
        compose.onNodeWithText(text(R.string.action_save)).performClick()
        compose.waitForIdle()
        assertThat(pageScroll()).`as`("while saving").isGreaterThan(0f)
        reading.complete(Unit)
        compose.waitForIdle()

        assertThat(access.written).isNotEmpty()
        assertThat(pageScroll()).`as`("once saved").isGreaterThan(0f)
    }

    @Test
    fun keysThatCouldNotBeStoredFromTheBottomOfThePageScrollBackToTheirReason() {
        show(fontScaleTwo = true)
        open(SettingsPage.FORECAST)
        pressProviderFold()
        apiKey.performTextInput("K1")
        access.keysFail = true
        baseUrl.performScrollTo()
        compose.onNodeWithText(text(R.string.settings_keys_not_saved)).assertDoesNotExist()

        compose.onNodeWithText(text(R.string.action_save)).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.settings_keys_not_saved)).assertIsDisplayed()
    }

    @Test
    fun aRefusedValueMovesTheFocusToItsField() {
        show()
        open(SettingsPage.PLANNING)
        field(text(R.string.planning_target)).performTextReplacement("10")

        click(R.string.action_save)
        compose.waitForIdle()

        field(text(R.string.planning_minimum)).assertIsFocused()
            .assert(hasText(text(R.string.problem_not_below_target)))
        assertThat(access.written).isEmpty()
    }

    @Test
    fun backWithEditsAsksAndKeepEditingKeepsThem() {
        val session = show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")

        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()

        compose.onNode(isDialog()).assertExists()
        compose.onNodeWithText(text(R.string.discard_question)).assertExists()
        compose.onNodeWithText(text(R.string.settings_discard_text)).assertExists()
        click(R.string.keep_editing)
        compose.waitForIdle()
        compose.onNode(isDialog()).assertDoesNotExist()
        field(text(R.string.car_battery)).assert(hasText("75"))
        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
    }

    @Test
    fun upWithEditsAsksAsBackDoesAndDiscardGoesToTheList() {
        val session = show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")

        up()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.settings_discard_text)).assertExists()
        click(R.string.discard)
        compose.waitForIdle()

        assertThat(session.page.value).isNull()
        compose.onNode(hasText(text(R.string.settings_title))).assertExists()
        assertThat(access.written).isEmpty()
    }

    @Test
    fun discardIsDrawnInTheErrorColourAndKeepEditingIsNot() {
        show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")
        up()
        compose.waitForIdle()

        fun colourOf(id: Int): Color {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text(id), useUnmergedTree = true).fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            return layouts.single().layoutInput.style.color
        }
        assertThat(errorColour).isNotEqualTo(Color.Unspecified)
        assertThat(colourOf(R.string.discard)).isEqualTo(errorColour)
        assertThat(colourOf(R.string.keep_editing)).isNotEqualTo(errorColour)
    }

    @Test
    fun backAndUpOnTheListLeaveSettings() {
        show()

        compose.activity.onBackPressedDispatcher.onBackPressed()
        up()

        assertThat(closed).isEqualTo(2)
        assertThat(compose.activity.isFinishing).isFalse()
    }

    @Test
    fun theForecastPageAllowsNoScreenshotAndNoAutofillOnlyWhileItShows() {
        show()
        assertThat(secure()).isFalse()

        open(SettingsPage.FORECAST)
        assertThat(secure()).isTrue()
        assertThat(autofillExcluded()).isTrue()
        up()
        compose.waitForIdle()

        assertThat(secure()).isFalse()
        assertThat(autofillExcluded()).isFalse()
    }

    @Test
    fun anApiKeyIsHiddenFilledWithTheStoredKeyAndShowShowsItAndHideHidesItAgain() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        show()
        open(SettingsPage.FORECAST)
        // a password field in both modes, so the keyboard neither suggests nor learns the key
        apiKey.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.IsPasswordObfuscated, true))
        assertThat(drawn(apiKey)).isEqualTo("•".repeat("STORED1".length))

        keyToggle(R.string.key_show_of).performClick()

        assertThat(drawn(apiKey)).isEqualTo("STORED1")
        apiKey.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.IsPasswordObfuscated, false))

        keyToggle(R.string.key_hide_of).performClick()

        assertThat(drawn(apiKey)).isEqualTo("•".repeat("STORED1".length))
        apiKey.assert(SemanticsMatcher.expectValue(SemanticsProperties.IsPasswordObfuscated, true))
        keyToggle(R.string.key_show_of).assertExists()
    }

    /**
     * The phone's "Show passwords", as Android 17 keeps it: one for typing on the screen, one for a keyboard of its
     * own. The names are Android's own, which it does not publish.
     */
    private fun showPasswords(touch: Boolean, physical: Boolean) {
        val resolver = compose.activity.contentResolver
        Settings.Secure.putInt(resolver, "show_password_touch", if (touch) 1 else 0)
        Settings.Secure.putInt(resolver, "show_password_physical", if (physical) 1 else 0)
    }

    @Test
    fun whileHiddenTheLastCharacterTypedShowsForAMomentWhenThePhoneShowsPasswordsAndWhileShownEveryCharacterDoes() {
        showPasswords(touch = true, physical = false)
        val session = show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        compose.mainClock.autoAdvance = false

        apiKey.performTextInput("K")
        apiKey.performTextInput("1")
        compose.mainClock.advanceTimeByFrame()
        assertThat(drawn(apiKey)).isEqualTo("•1")
        compose.mainClock.advanceTimeBy(2_000)
        assertThat(drawn(apiKey)).isEqualTo("••")

        compose.mainClock.autoAdvance = true
        keyToggle(R.string.key_show_of).performClick()
        apiKey.performTextInput("2")
        compose.waitForIdle()
        assertThat(drawn(apiKey)).isEqualTo("K12")
        assertThat(session.forms.forecast.text(openMeteo, "api_key")).isEqualTo("K12")
    }

    @Test
    fun whileHiddenNoCharacterTypedShowsWhenThePhoneShowsNoPasswords() {
        showPasswords(touch = false, physical = true)
        val session = show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        compose.mainClock.autoAdvance = false

        apiKey.performTextInput("K")
        apiKey.performTextInput("1")
        compose.mainClock.advanceTimeByFrame()

        assertThat(drawn(apiKey)).isEqualTo("••")
        assertThat(session.forms.forecast.text(openMeteo, "api_key")).isEqualTo("K1")
    }

    @Test
    fun theApiKeyIsMarkedAsSensitiveForAccessibilityServicesHiddenAndShown() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        show()
        open(SettingsPage.FORECAST)
        val sensitive = SemanticsMatcher.expectValue(SemanticsProperties.IsSensitiveData, true)

        apiKey.assert(sensitive)
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("STORED1")
        apiKey.assert(sensitive)
    }

    @Test
    fun aKeyCanNeverBeCopiedOrCutAlsoWhileShownButCanBePasted() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        show()
        open(SettingsPage.FORECAST)
        apiKey.performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        apiKey.performSemanticsAction(SemanticsActions.SetSelection) { it(0, "STORED1".length, false) }
        apiKey.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(0, 7)))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CopyText))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CutText))

        keyToggle(R.string.key_show_of).performClick()
        apiKey.performSemanticsAction(SemanticsActions.RequestFocus)
        apiKey.performSemanticsAction(SemanticsActions.SetSelection) { it(0, "STORED1".length, false) }
        apiKey.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(0, 7)))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CopyText))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CutText))

        compose.activity.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("key", "PASTED9"))
        apiKey.performSemanticsAction(SemanticsActions.PasteText)
        compose.waitForIdle()

        assertThat(drawn(apiKey)).isEqualTo("PASTED9")
        click(R.string.action_save)
        compose.waitForIdle()
        assertThat(access.keys.of(openMeteo)).containsEntry("api_key", "PASTED9")
    }

    @Test
    fun keysReadAfterTheFieldShowsFillItWithoutCountingAsAnEdit() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val keys = CompletableDeferred<Unit>()
        access.keysGate = keys
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        // a field that is off takes no text, so it is found by its label alone
        val off = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
            and hasText(text(R.string.provider_setting_of, text(R.string.provider_api_key), "Open-Meteo")))
        off.assertIsNotEnabled()
        assertThat(drawn(off)).isEmpty()
        click(R.string.forecast_check, "Open-Meteo")
        compose.waitForIdle()
        access.checks.single().complete(ConnectionResult(true, 7, "Received a forecast for 7 days."))
        compose.waitForIdle()
        val works = compose.activity.resources.getQuantityString(R.plurals.check_works, 7, "Open-Meteo", 7)
        compose.onNodeWithText(works).assertExists()

        keys.complete(Unit)
        compose.waitForIdle()

        apiKey.assertIsEnabled()
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("STORED1")
        // an edit would have dropped the result of the check, which was for the values before it
        compose.onNodeWithText(works).assertExists()
        baseUrl.performTextInput("https://example.org")
        click(R.string.action_save)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.settings_saved)).assertExists()
        assertThat(access.written).doesNotContain("keys")
    }

    @Test
    fun theApiKeyAndItsShowButtonFitWholeAtTwiceTheFontSize() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        show(fontScaleTwo = true)
        open(SettingsPage.FORECAST)

        val toggle = keyToggle(R.string.key_show_of).fetchSemanticsNode()
        val field = apiKey.fetchSemanticsNode()

        val fieldBounds = Rect(field.positionInRoot, field.size.toSize())
        val toggleBounds = Rect(toggle.positionInRoot, toggle.size.toSize())
        assertThat(fieldBounds.left).isGreaterThanOrEqualTo(0f)
        assertThat(fieldBounds.right).isLessThanOrEqualTo(compose.onRoot().fetchSemanticsNode().size.width.toFloat())
        assertThat(fieldBounds.intersect(toggleBounds)).isEqualTo(toggleBounds)
        val layouts = mutableListOf<TextLayoutResult>()
        toggle.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        // what the text needs against what it got, as the action lays it out anew on the widest constraints
        val shown = layouts.single()
        assertThat(shown.multiParagraph.maxIntrinsicWidth).`as`("the width of Show")
            .isLessThanOrEqualTo(shown.size.width.toFloat())
        assertThat(shown.didOverflowHeight).`as`("whether Show is cut at the bottom").isFalse()
        // the key keeps room of its own beside the button
        val key = mutableListOf<TextLayoutResult>()
        field.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(key)
        assertThat(toggleBounds.left - fieldBounds.left).isGreaterThan(key.single().size.height.toFloat())
    }

    /** Chooses Forecast.Solar as the fallback and opens its fold with its API key. */
    private fun forecastSolarAsFallback() {
        compose.onNode(hasText("Forecast.Solar") and hasAnyAncestor(fallbackGroup())).performScrollTo().performClick()
        pressProviderFold(text(R.string.provider_api_key))
    }

    @Test
    fun aRefusedKeyShowsItsProblemAtItsFieldUntilItIsTypedOver() {
        show()
        open(SettingsPage.FORECAST)
        forecastSolarAsFallback()
        forecastSolarKey.performTextInput("not-a-key")

        click(R.string.action_save)
        compose.waitForIdle()

        val problem = text(R.string.problem_letters_and_digits)
        forecastSolarKey.assert(hasText(problem)).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        assertThat(access.written).isEmpty()

        forecastSolarKey.performTextInput("1")
        compose.waitForIdle()

        forecastSolarKey.assert(!hasText(problem)).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
    }

    @Test
    fun aRefusedKeyInAClosedFoldOpensItOnSaveAndTakesTheFocus() {
        show()
        open(SettingsPage.FORECAST)
        forecastSolarAsFallback()
        forecastSolarKey.performTextInput("not-a-key")
        pressProviderFold(text(R.string.provider_api_key))
        forecastSolarKey.assertDoesNotExist()

        click(R.string.action_save)
        compose.waitForIdle()

        providerFoldIsOpen(text(R.string.provider_api_key), true)
        forecastSolarKey.assertIsFocused().assert(hasText(text(R.string.problem_letters_and_digits)))
        assertThat(access.written).isEmpty()
    }

    @Test
    fun nextOnAnApiKeyMovesTheFocusToTheNextFieldAndDoneOnTheLastClosesTheKeyboard() {
        access.keys = Secrets(mapOf(forecastSolar to mapOf("api_key" to "FS1")))
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        apiKey.performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        apiKey.assertIsFocused()

        apiKey.performImeAction()
        compose.waitForIdle()

        forecastSolarKey.assertIsFocused()
        apiKey.assertIsNotFocused()
        val keyboard = shadowOf(compose.activity.getSystemService(InputMethodManager::class.java))
        assertThat(keyboard.isSoftInputVisible).isTrue()

        forecastSolarKey.performImeAction()
        compose.waitForIdle()

        assertThat(keyboard.isSoftInputVisible).`as`("whether the keyboard shows").isFalse()
    }

    @Test
    fun theFieldShowsTheSavedKeyAfterSaveWithoutCountingAsAnEdit() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val session = show()
        open(SettingsPage.FORECAST)
        apiKey.performScrollTo().performTextReplacement("TYPED9")
        compose.waitForIdle()
        click(R.string.forecast_check, "Open-Meteo")
        compose.waitForIdle()
        access.checks.single().complete(ConnectionResult(true, 7, "Received a forecast for 7 days."))
        compose.waitForIdle()
        val works = compose.activity.resources.getQuantityString(R.plurals.check_works, 7, "Open-Meteo", 7)
        compose.onNodeWithText(works).assertExists()
        // the keys are read again after the save; until then the field takes the form's text as it is meanwhile
        val reread = CompletableDeferred<Unit>()
        access.keysGate = reread

        click(R.string.action_save)
        compose.waitForIdle()
        reread.complete(Unit)
        compose.waitForIdle()

        assertThat(access.keys.of(openMeteo)).containsEntry("api_key", "TYPED9")
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("TYPED9")
        // an edit would have dropped the result of the check and left the page with something to save or discard
        compose.onNodeWithText(works).assertExists()
        assertThat(session.forms.forecast.isEdited()).isFalse()
    }

    @Test
    fun afterDiscardTheFieldShowsTheStoredKeyAgain() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        show()
        open(SettingsPage.FORECAST)
        apiKey.performScrollTo().performTextReplacement("TYPED9")
        compose.waitForIdle()

        up()
        compose.waitForIdle()
        click(R.string.discard)
        compose.waitForIdle()
        open(SettingsPage.FORECAST)

        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("STORED1")
        assertThat(access.written).isEmpty()
    }

    @Test
    fun eachProvidersKeyFieldKeepsItsOwnKeyWhenAnotherProviderIsChosen() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1"),
            forecastSolar to mapOf("api_key" to "FS1")))
        val session = show()
        open(SettingsPage.FORECAST)
        apiKey.performScrollTo().performTextReplacement("TYPED9")
        compose.waitForIdle()
        val primary = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .fetchSemanticsNodes().minBy { it.boundsInRoot.top }

        compose.onNode(hasText("Forecast.Solar") and hasAnyAncestor(SemanticsMatcher("the primary's group") {
            it.id == primary.id
        })).performScrollTo().performClick()
        compose.waitForIdle()

        assertThat(session.forms.forecast.primary()).isEqualTo(forecastSolar)
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("TYPED9")
        forecastSolarKey.performScrollTo()
        compose.onNodeWithContentDescription(text(R.string.key_show_of, "Forecast.Solar")).performClick()
        assertThat(drawn(forecastSolarKey)).isEqualTo("FS1")
        assertThat(session.forms.forecast.text(forecastSolar, "api_key")).isEqualTo("FS1")
        assertThat(session.forms.forecast.text(openMeteo, "api_key")).isEqualTo("TYPED9")
    }

    @Test
    fun keysThatCouldNotBeReadSaySoAndMayBeEnteredAgain() {
        access.keysUnreadable = true
        show()

        open(SettingsPage.FORECAST)

        compose.onNodeWithText(text(R.string.keys_unreadable)).assertExists()
        providerFoldIsOpen(keyAndServer, false)
        pressProviderFold()
        field(text(R.string.provider_setting_of, text(R.string.provider_api_key), "Open-Meteo")).assertIsEnabled()
    }

    @Test
    fun keysThatCouldNotBeStoredSaySo() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        field(text(R.string.provider_setting_of, text(R.string.provider_api_key), "Open-Meteo"))
            .performTextInput("K1")
        access.keysFail = true

        click(R.string.action_save)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.settings_not_saved)).assertExists()
        compose.onNodeWithText(text(R.string.settings_keys_not_saved)).assertExists()
    }

    @Test
    fun checkConnectionShowsTheEnginesEnglishDetailsWhenItFails() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        field(text(R.string.provider_setting_of, text(R.string.provider_base_url), "Open-Meteo"))
            .performTextInput("https://localhost:8443")

        click(R.string.forecast_check, "Open-Meteo")
        compose.waitForIdle()
        access.checks.single().complete(ConnectionResult(false, 0, "Open-Meteo did not answer."))
        compose.waitForIdle()

        assertThat(access.checked.single().second).containsEntry("base_url", "https://localhost:8443")
        compose.onNodeWithText(text(R.string.forecast_check_failed)).assertExists()
        compose.onNodeWithText(text(R.string.details_in_english, "Open-Meteo did not answer.")).assertExists()
    }

    /** The fallback's radio buttons: the first group of choices under its label. */
    private fun fallbackGroup(): SemanticsMatcher {
        val label = compose.onNodeWithText(text(R.string.forecast_fallback)).fetchSemanticsNode().boundsInRoot.bottom
        val group = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .fetchSemanticsNodes().filter { it.boundsInRoot.top >= label }.minBy { it.boundsInRoot.top }
        return SemanticsMatcher("the fallback's group") { it.id == group.id }
    }

    @Test
    fun aFallbackThatIsThePrimaryShowsItsProblemAtTheChoiceAndTakesTheFocus() {
        show()
        open(SettingsPage.FORECAST)
        val group = fallbackGroup()
        compose.onNode(hasText("Open-Meteo") and hasAnyAncestor(group)).performScrollTo().performClick()

        click(R.string.action_save)
        compose.waitForIdle()

        compose.onNode(group).assertIsFocused()
        compose.onNodeWithText(text(R.string.problem_same_as_primary)).assertExists()
    }

    @Test
    fun anArrayStoredByItsPeakPowerSaysSoAndShowsTheNearestChoices() {
        show()
        open(SettingsPage.SOLAR)

        compose.onNodeWithText(text(R.string.panel_now_set, "5.0")).performScrollTo().assertIsDisplayed()
        field(text(R.string.panel_in_array, text(R.string.panel_count), 1)).assert(hasText("", substring = true))
        compose.onNode(hasText(text(R.string.panel_in_array, text(R.string.panel_direction), 1), substring = true)
            and hasText(text(R.string.direction_south), substring = true)).assertExists()
        compose.onNodeWithText(text(R.string.use_typical), substring = true).assertDoesNotExist()

        field(text(R.string.panel_in_array, text(R.string.panel_count), 1)).performTextInput("10")
        field(text(R.string.panel_in_array, text(R.string.panel_year), 1)).performTextInput("2021")
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.panel_now_set, "5.0")).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.panel_together, "3.6")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theLastArraysRemoveIsOffWithItsReasonAndArraysAreNamedByPlaceAndName() {
        show()
        open(SettingsPage.SOLAR)
        compose.onNodeWithText(text(R.string.panel_remove, 1)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.panel_keep_one)).assertExists()
        compose.onNodeWithText(text(R.string.panel_in_array, text(R.string.more_settings), 1)).performScrollTo()
            .performClick()
        field(text(R.string.panel_in_array, text(R.string.panel_name), 1)).performTextInput("east roof")
        compose.onNode(hasText(text(R.string.panel_array_named, 1, "east roof"))).assertExists()

        click(R.string.panel_add)
        compose.onNode(hasText(text(R.string.panel_array, 2))).assertExists()
        field(text(R.string.panel_in_array, text(R.string.panel_count), 2)).assertExists()
        listOf(R.string.panel_direction, R.string.panel_tilt).forEach { label ->
            compose.onNode(hasText(text(R.string.panel_in_array, text(label), 2), substring = true)
                and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
                .assert(hasText(text(R.string.choose), substring = true))
        }
        click(R.string.panel_remove, 1)
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.panel_array, 1))).assertExists()
        compose.onNodeWithText(text(R.string.panel_remove, 1)).assertIsNotEnabled()
    }

    @Test
    fun aProviderWithoutAPlaceSearchHasTheLocationPageSaySo() {
        val forecastSolar = ProviderId("forecast-solar")
        val config = stored.withForecast(ForecastSelection(forecastSolar, Optional.empty(), mapOf()))
        show(session(config = config))

        open(SettingsPage.LOCATION)

        compose.onNodeWithText(text(R.string.settings_no_place_search, "Forecast.Solar")).assertExists()
        field(text(R.string.place_field)).assertDoesNotExist()
        field(text(R.string.latitude)).assertExists()
        compose.onNodeWithText(text(R.string.time_zone_now, amsterdam.id)).assertExists()
        compose.onNodeWithText(text(R.string.coordinates_fold)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertDoesNotExist()
    }

    @Test
    fun aStoredPlaceShowsAtTheTopWithTheCoordinatesFolded() {
        show(session(config = stored.withSystem(stored.system().withPlace(Coordinates(52.0907, 5.1214), amsterdam,
            PlaceName("Utrecht, Netherlands")), stored.typical())))

        open(SettingsPage.LOCATION)

        compose.onNodeWithText(text(R.string.place_chosen, "Utrecht, Netherlands")).assertExists()
        compose.onNodeWithText(text(R.string.coordinates_fold)).assertExists()
        field(text(R.string.latitude)).assertDoesNotExist()
        field(text(R.string.place_field)).assert(hasText(text(R.string.place_another), substring = true))
    }

    @Test
    fun aChosenPlaceShowsAtTheTopTakesTheFocusAndFoldsTheCoordinatesAway() {
        show()
        open(SettingsPage.LOCATION)
        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        field(text(R.string.latitude)).assertExists()
        field(text(R.string.place_field)).performTextInput("Amersfoort")
        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Found(listOf(Place("Amersfoort", Coordinates(52.1561, 5.3878),
            amsterdam, "Utrecht", "Netherlands", ""))))
        compose.waitForIdle()

        compose.onNodeWithText("Amersfoort, Utrecht, Netherlands").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.place_chosen, "Amersfoort, Utrecht, Netherlands"))).assertIsDisplayed()
            .assertIsFocused()
        field(text(R.string.latitude)).assertDoesNotExist()
        click(R.string.coordinates_fold)
        field(text(R.string.latitude)).assert(hasText("52.1561"))
    }

    @Test
    fun openingTheLocationPageAgainAfterAChoiceThatWasNotSavedShowsNoPlaceAndAnEmptyPlaceField() {
        val session = show()
        open(SettingsPage.LOCATION)
        field(text(R.string.place_field)).performTextInput("Amersfoort")
        click(R.string.place_search)
        compose.waitForIdle()
        access.searches.last().complete(PlaceResults.Found(listOf(Place("Amersfoort", Coordinates(52.1561, 5.3878),
            amsterdam, "Utrecht", "Netherlands", ""))))
        compose.waitForIdle()
        compose.onNodeWithText("Amersfoort, Utrecht, Netherlands").performScrollTo().performClick()
        compose.waitForIdle()

        session.back()
        session.discard()
        compose.waitForIdle()
        open(SettingsPage.LOCATION)

        compose.onNodeWithText(text(R.string.place_not_chosen)).assertExists()
        compose.onNode(hasText(text(R.string.place_chosen, "Amersfoort, Utrecht, Netherlands"))).assertDoesNotExist()
        field(text(R.string.place_field)).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,
            AnnotatedString("")))
    }

    @Test
    fun thePageAndItsTextsSurviveTurningThePhone() {
        val restoration = StateRestorationTester(compose)
        val session = session()
        restoration.setContent {
            AppTheme {
                val page by session.page.collectAsState()
                SettingsScreen(session, page, OffWifiOnly)
            }
        }
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")

        restoration.emulateSavedInstanceStateRestore()

        title(SettingsPage.CAR_AND_HOUSE).assertExists()
        field(text(R.string.car_battery)).assert(hasText("75"))
    }

    @Test
    fun thePageAndItsTextsSurviveTheSystemEndingTheAppButATypedKeyDoesNot() {
        val restoration = StateRestorationTester(compose)
        var session by mutableStateOf(session())
        restoration.setContent {
            AppTheme {
                val page by session.page.collectAsState()
                SettingsScreen(session, page, OffWifiOnly)
            }
        }
        open(SettingsPage.FORECAST)
        pressProviderFold()
        val key = field(text(R.string.provider_setting_of, text(R.string.provider_api_key), "Open-Meteo"))
        key.performTextInput("TYPED2")
        field(text(R.string.provider_setting_of, text(R.string.provider_base_url), "Open-Meteo"))
            .performTextInput("https://example.org")

        session = session(handle.afterTheSystemEndedTheApp())
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        title(SettingsPage.FORECAST).assertExists()
        field(text(R.string.provider_setting_of, text(R.string.provider_base_url), "Open-Meteo"))
            .assert(hasText("https://example.org"))
        assertThat(session.forms.forecast.text(openMeteo, "api_key")).isEmpty()
    }

    @Test
    fun aKeyReadAfterThePageShowedOpensItsFoldAndFillsItsMaskedField() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val keys = CompletableDeferred<Unit>()
        access.keysGate = keys
        show()
        open(SettingsPage.FORECAST)
        compose.onNodeWithText(text(R.string.keys_reading)).assertExists()
        providerFoldIsOpen(keyAndServer, false)

        keys.complete(Unit)
        compose.waitForIdle()

        providerFoldIsOpen(keyAndServer, true)
        assertThat(drawn(apiKey)).isNotEqualTo("STORED1").hasSize("STORED1".length)
    }

    private val forecastSolar = ProviderId("forecast-solar")

    private val forecastSolarKey
        get() = field(text(R.string.provider_setting_of, text(R.string.provider_api_key), "Forecast.Solar"))

    /** The stored settings with a server address of the owner's own for Open-Meteo, also in the fake's file. */
    private fun withOwnServer(): EngineConfig {
        val own = stored.withForecast(ForecastSelection(openMeteo, Optional.empty(),
            mapOf(openMeteo to mapOf("base_url" to "https://forecast.example.org"))))
        access.settings = StartState.Ready(own)
        return own
    }

    @Test
    fun theServerAddressAndTheApiKeysFoldAwayClosedWhileNothingIsStoredAndAFailedCheckLeavesThemSo() {
        show()
        open(SettingsPage.FORECAST)

        providerFoldIsOpen(keyAndServer, false)
        providerFoldIsOpen(text(R.string.provider_api_key), false)
        apiKey.assertDoesNotExist()
        baseUrl.assertDoesNotExist()
        forecastSolarKey.assertDoesNotExist()
        click(R.string.forecast_check, "Open-Meteo")
        compose.waitForIdle()
        access.checks.single().complete(ConnectionResult(false, 0,
            "Open-Meteo refused the request (status 401): check the API key"))
        compose.waitForIdle()
        providerFoldIsOpen(keyAndServer, false)

        pressProviderFold()

        providerFoldIsOpen(keyAndServer, true)
        baseUrl.assertExists()
        apiKey.assertExists()
        forecastSolarKey.assertDoesNotExist()
    }

    @Test
    fun aStoredKeyOrAServerAddressOfTheOwnersOwnOpensItsProvidersFold() {
        access.keys = Secrets(mapOf(forecastSolar to mapOf("api_key" to "FS1")))
        show(session(config = withOwnServer()))

        open(SettingsPage.FORECAST)

        providerFoldIsOpen(keyAndServer, true)
        providerFoldIsOpen(text(R.string.provider_api_key), true)
        baseUrl.assert(hasText("https://forecast.example.org"))
        assertThat(drawn(forecastSolarKey)).hasSize("FS1".length)
    }

    @Test
    fun aFoldTheOwnerClosedKeepsItsStoredKeyAndAddressOnSaveAndStaysClosed() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        show(session(config = withOwnServer()))
        open(SettingsPage.FORECAST)
        pressProviderFold()
        providerFoldIsOpen(keyAndServer, false)
        val fallback = fallbackGroup()
        compose.onNode(hasText("Forecast.Solar") and hasAnyAncestor(fallback)).performScrollTo().performClick()
        pressProviderFold(text(R.string.provider_api_key))
        forecastSolarKey.performTextInput("FS1")

        click(R.string.action_save)
        compose.waitForIdle()

        assertThat(access.written).contains("keys", "settings")
        val saved = (access.settings as StartState.Ready).config.forecast()
        assertThat(saved.fallback()).contains(forecastSolar)
        assertThat(saved.settingsOf(openMeteo)).containsEntry("base_url", "https://forecast.example.org")
        assertThat(access.keys.of(openMeteo)).containsEntry("api_key", "STORED1")
        assertThat(access.keys.of(forecastSolar)).containsEntry("api_key", "FS1")
        providerFoldIsOpen(keyAndServer, false)
    }

    @Test
    fun aServerAddressInTheWrongFormOpensItsFoldHoldsItOpenAndTakesTheFocus() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        baseUrl.performTextInput("http://localhost@evil.example")
        pressProviderFold()
        baseUrl.assertDoesNotExist()

        click(R.string.action_save)
        compose.waitForIdle()

        providerFoldIsOpen(keyAndServer, true)
        baseUrl.assertIsFocused()
            .assert(hasText(text(R.string.problem_server_address)))
        pressProviderFold()
        providerFoldIsOpen(keyAndServer, true)
        assertThat(access.written).isEmpty()
    }

    /** Types a plain http address for a server on this phone and saves: refused, with a text that offers https only. */
    private fun plainHttpIsRefusedAtTheField() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        baseUrl.performTextInput("http://127.0.0.1:8080/om")

        click(R.string.action_save)
        compose.waitForIdle()

        val problem = text(R.string.problem_server_address)
        baseUrl.assert(hasText(problem))
        assertThat(problem).contains("https://").doesNotContain("http://")
        assertThat(access.written).isEmpty()
    }

    @Test
    fun plainHttpIsRefusedAlsoForAServerOnThisPhone() = plainHttpIsRefusedAtTheField()

    @Test
    fun anAddressTypedForAProviderNotChosenOpensItsFoldAndTakesTheFocusOnSave() {
        val other = stored.withForecast(ForecastSelection(forecastSolar, Optional.empty(), mapOf()))
        access.settings = StartState.Ready(other)
        show(session(config = other))
        open(SettingsPage.FORECAST)
        pressProviderFold()
        baseUrl.performTextInput("http://localhost:8080")
        pressProviderFold()

        click(R.string.action_save)
        compose.waitForIdle()

        providerFoldIsOpen(keyAndServer, true)
        baseUrl.assertIsFocused()
            .assert(hasText(text(R.string.problem_server_address)))
        assertThat(access.written).isEmpty()
    }

    @Test
    fun checkConnectionShowsTheServerAddressProblemAtTheFieldAndAsksNothing() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        baseUrl.performTextInput("http://localhost:8080")
        pressProviderFold()
        baseUrl.assertDoesNotExist()

        click(R.string.forecast_check, "Open-Meteo")
        compose.waitForIdle()

        providerFoldIsOpen(keyAndServer, true)
        baseUrl.assertIsFocused()
            .assert(hasText(text(R.string.problem_server_address)))
        assertThat(access.checked).isEmpty()
        assertThat(access.written).isEmpty()
    }

    @Test
    @Config(qualifiers = "nl")
    fun inDutchPlainHttpIsRefusedWithATextThatOffersOnlyHttps() = plainHttpIsRefusedAtTheField()

    @Test
    fun aStoredPlainHttpAddressIsShownUnchangedAndSaveRefusesItAtItsField() {
        val withHttp = stored.withForecast(ForecastSelection(openMeteo, Optional.empty(),
            mapOf(openMeteo to mapOf("base_url" to "http://localhost:8080"))))
        access.settings = StartState.Ready(withHttp)
        show(session(config = withHttp))
        open(SettingsPage.FORECAST)

        providerFoldIsOpen(keyAndServer, true)
        baseUrl.assert(hasText("http://localhost:8080"))
        click(R.string.action_save)
        compose.waitForIdle()

        baseUrl.assertIsFocused().assert(hasText("http://localhost:8080"))
            .assert(hasText(text(R.string.problem_server_address)))
        assertThat(access.written).isEmpty()
        assertThat((access.settings as StartState.Ready).config).isEqualTo(withHttp)
    }

    private fun provider(id: String, name: String, settings: List<SettingSpec>) = ProviderInfo(ProviderId(id), name,
        "A test provider.", "", "", "nothing", Duration.ofHours(1), Duration.ofDays(2), Duration.ofHours(6), settings)

    @Test
    fun foldsOfTheSameNameStayClosedUnderTheirProviderAndARequiredSettingStaysAboveItsFold() {
        val key = SettingSpec("api_key", "API key", "", true, true)
        val region = SettingSpec("region", "Region", "Where the panels are.", false, false)
        val station = SettingSpec("station", "Station", "The nearest station.", true, false)
        access.offered = listOf(provider("open-meteo", "Open-Meteo", listOf(region, key)),
            provider("forecast-solar", "Forecast.Solar", listOf(key)),
            provider("elsewhere", "Elsewhere", listOf(station, key)))
        show()

        open(SettingsPage.FORECAST)

        val apiKeyName = text(R.string.provider_api_key)
        compose.onAllNodes(hasClickAction() and hasText(apiKeyName)).assertCountEquals(2)
        providerFold(text(R.string.more_settings)).assertExists()
        forecastSolarKey.assertDoesNotExist()
        field(text(R.string.provider_setting_of, "Region", "Open-Meteo")).assertExists()
        field(text(R.string.provider_setting_of, "Station", "Elsewhere")).assertDoesNotExist()
        apiKey.assertDoesNotExist()
    }

    @Test
    fun anOpenFoldsLastFieldGetsTheKeyboardsDoneAndTheRequiredOneAboveItDoesNot() {
        val key = SettingSpec("api_key", "API key", "", true, true)
        val region = SettingSpec("region", "Region", "Where the panels are.", false, false)
        access.offered = listOf(provider("open-meteo", "Open-Meteo", listOf(key, region)))
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "OM1")))
        show()

        open(SettingsPage.FORECAST)

        providerFoldIsOpen(text(R.string.provider_api_key), true, "Open-Meteo")
        compose.assertOnlyTheLastFieldIsDone()
    }

    @Test
    fun aKeyShownComesBackMaskedAfterTurningThePhoneAndAfterTheSystemEndedTheApp() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val restoration = StateRestorationTester(compose)
        var session by mutableStateOf(session())
        restoration.setContent {
            AppTheme {
                val page by session.page.collectAsState()
                SettingsScreen(session, page, OffWifiOnly)
            }
        }
        open(SettingsPage.FORECAST)
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("STORED1")

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertThat(drawn(apiKey)).isNotEqualTo("STORED1").hasSize("STORED1".length)
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("STORED1")

        session = session(handle.afterTheSystemEndedTheApp())
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertThat(drawn(apiKey)).isNotEqualTo("STORED1").hasSize("STORED1".length)
    }

    @Test
    fun aKeyTypedOverTheStoredOneStaysAfterTurningThePhoneButNotAfterTheSystemEndedTheApp() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val restoration = StateRestorationTester(compose)
        var session by mutableStateOf(session())
        restoration.setContent {
            AppTheme {
                val page by session.page.collectAsState()
                SettingsScreen(session, page, OffWifiOnly)
            }
        }
        open(SettingsPage.FORECAST)
        apiKey.performScrollTo().performTextReplacement("TYPED9")
        compose.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("TYPED9")

        session = session(handle.afterTheSystemEndedTheApp())
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        keyToggle(R.string.key_show_of).performClick()
        assertThat(drawn(apiKey)).isEqualTo("STORED1")
        click(R.string.action_save)
        compose.waitForIdle()
        assertThat(access.written).doesNotContain("keys")
    }

    @Test
    fun neitherAStoredNorATypedKeyReachesTheScreensSavedState() {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val session = session()
        val saved = SaveableStateRegistry(null) { true }
        compose.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides saved) {
                AppTheme {
                    val page by session.page.collectAsState()
                    SettingsScreen(session, page, OffWifiOnly)
                }
            }
        }
        open(SettingsPage.FORECAST)
        keyToggle(R.string.key_show_of).performClick()
        assertThat(everything(saved.performSave())).doesNotContain("STORED1")

        apiKey.performTextReplacement("TYPED9")
        compose.waitForIdle()

        assertThat(drawn(apiKey)).isEqualTo("TYPED9")
        assertThat(everything(saved.performSave())).doesNotContain("TYPED9")
    }

    /** Saved state written out whole, into the maps, lists and bundles it holds. */
    @Suppress("DEPRECATION")
    private fun everything(value: Any?): String = when (value) {
        is Map<*, *> -> value.entries.joinToString(prefix = "{", postfix = "}") {
            everything(it.key) + "=" + everything(it.value)
        }
        is Iterable<*> -> value.joinToString(prefix = "[", postfix = "]") { everything(it) }
        is Array<*> -> value.joinToString(prefix = "[", postfix = "]") { everything(it) }
        is Bundle -> value.keySet().joinToString(prefix = "{", postfix = "}") { it + "=" + everything(value.get(it)) }
        else -> value.toString()
    }

    /**
     * Takes the focus off the headings, so what moves it back is what is under test.
     *
     * @param to what takes it, the first of them: a field, or on a page without one, such as Away, a button
     */
    private fun focusAwayFromTheHeadings(to: SemanticsMatcher = hasSetTextAction()) {
        compose.onAllNodes(to).onFirst().performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()
    }

    private val awayTime = hasText(text(R.string.away_from, 1), substring = true) and hasClickAction()

    private fun array(number: Int) = compose.onNode(hasText(text(R.string.panel_array, number)))

    private fun removeArray(number: Int) {
        focusAwayFromTheHeadings()
        click(R.string.panel_remove, number)
        compose.waitForIdle()
    }

    @Test
    fun addAndRemoveOfAnArrayMoveTheFocusToTheNewArrayAndToTheOneBefore() {
        show()
        open(SettingsPage.SOLAR)

        click(R.string.panel_add)
        compose.waitForIdle()
        array(2).assertIsFocused()
        click(R.string.panel_add)
        compose.waitForIdle()
        removeArray(3)

        array(2).assertIsFocused()
        removeArray(1)
        array(1).assertIsFocused()
    }

    @Test
    fun removingTheFirstOfSeveralArraysMovesTheFocusToTheNewFirst() {
        show()
        open(SettingsPage.SOLAR)
        repeat(2) { click(R.string.panel_add) }
        compose.waitForIdle()

        removeArray(1)

        array(1).assertIsFocused()
    }

    @Test
    fun removingAMiddleArrayMovesTheFocusToTheOneBefore() {
        show()
        open(SettingsPage.SOLAR)
        repeat(2) { click(R.string.panel_add) }
        compose.waitForIdle()

        removeArray(2)

        array(1).assertIsFocused()
    }

    @Test
    fun theFocusMovesAgainToAHeadingItAlreadyWentToOnceTheFocusLeftIt() {
        show()
        open(SettingsPage.SOLAR)
        repeat(2) { click(R.string.panel_add) }
        compose.waitForIdle()
        removeArray(1)
        array(1).assertIsFocused()

        removeArray(2)

        array(1).assertIsFocused()
    }

    @Test
    fun addAndRemoveOfAnAwayPeriodMoveTheFocusToTheNewPeriodAndToTheOneBefore() {
        show()
        open(SettingsPage.AWAY)

        repeat(2) {
            click(R.string.away_add)
            compose.waitForIdle()
        }
        compose.onNode(hasText(text(R.string.away_period, 2))).assertIsFocused()
        focusAwayFromTheHeadings(awayTime)
        click(R.string.away_remove, 2)
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.away_period, 1))).assertIsFocused()
    }

    @Test
    fun removingTheOnlyAwayPeriodMovesTheFocusToTheLineThatSaysThereIsNone() {
        show()
        open(SettingsPage.AWAY)
        click(R.string.away_add)
        compose.waitForIdle()
        focusAwayFromTheHeadings(awayTime)

        click(R.string.away_remove, 1)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.away_none)).assertIsFocused()
        compose.onAllNodesWithText(text(R.string.away_add)).assertCountEquals(1)
    }

    @Test
    fun aRefusedValueFarDownThePageIsNotScrolledAwayFromItsField() {
        val session = show(fontScaleTwo = true)
        open(SettingsPage.AWAY)
        repeat(4) {
            click(R.string.away_add)
            compose.waitForIdle()
        }
        session.forms.away.choose(session.forms.away.rowIds.value.last(), WeeklyAwayForm.Field.END, LocalTime.of(7, 0))
        timeButton(text(R.string.away_until, 4)).performScrollTo().assertIsDisplayed()

        compose.onNodeWithText(text(R.string.action_save)).performClick()
        compose.waitForIdle()

        timeButton(text(R.string.away_until, 4)).assertIsFocused().assertIsDisplayed()
    }

    /**
     * Open-Meteo's Show or Hide, its field scrolled into view first: the button is inside the field, whose text
     * scrolls sideways, and a scroll to the button would move only that text.
     */
    private fun keyToggle(id: Int): SemanticsNodeInteraction {
        apiKey.performScrollTo()
        return compose.onNodeWithContentDescription(text(id, "Open-Meteo"))
    }

    /** The text a field draws, after its mask. */
    private fun drawn(field: SemanticsNodeInteraction): String {
        val layouts = mutableListOf<TextLayoutResult>()
        field.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        return layouts.first().layoutInput.text.text
    }

    private fun secure() = (compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    private fun autofillExcluded(): Boolean = views(compose.activity.window.decorView)
        .any { it.importantForAutofill == View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS }

    private fun views(view: View): List<View> = listOf(view) +
        ((view as? ViewGroup)?.let { group -> (0 until group.childCount).flatMap { views(group.getChildAt(it)) } })
            .orEmpty()

    @Test
    fun theListAPageAndADialogHaveTheirControlsNamedAndLargeEnoughAtTheNormalFontSize() {
        val session = show()
        compose.assertEveryControlIsNamedAndLargeEnough()
        session.open(SettingsPage.FORECAST)
        compose.waitForIdle()
        compose.assertEveryControlIsNamedAndLargeEnough()

        session.forms.forecast.chooseFallback(ProviderId("forecast-solar"))
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()

        compose.onNode(isDialog()).assertExists()
        compose.assertEveryControlIsNamedAndLargeEnough()
    }

    @Test
    fun eachRowIsOneButtonThatReadsThePagesNameAndItsValues() {
        show()

        compose.onNode(hasClickAction() and hasText(text(R.string.settings_away))
            and hasText(text(R.string.settings_away_none))).assertExists()
    }

    @Test
    fun everyPageHasMaterialsFilledIconForWhatItHolds() {
        val names = SettingsPage.entries.associateWith { it.icon().name }

        assertThat(names).isEqualTo(mapOf(
            SettingsPage.SOLAR to "Filled.SolarPower",
            SettingsPage.LOCATION to "Filled.LocationOn",
            SettingsPage.CAR_AND_HOUSE to "Filled.ElectricCar",
            SettingsPage.CHARGER to "Filled.EvStation",
            SettingsPage.FORECAST to "Filled.WbCloudy",
            SettingsPage.AWAY to "Filled.EventBusy",
            SettingsPage.PLANNING to "Filled.Schedule",
        ))
        assertThat(SettingsPage.entries.map { it.icon() }.toSet()).hasSize(SettingsPage.entries.size)
    }

    @Test
    fun theCopiedIconsDrawMaterialsShapesUnchanged() {
        val copied = listOf(SettingsIcons.SolarPower, SettingsIcons.ElectricCar, SettingsIcons.EvStation,
            SettingsIcons.WbCloudy, SettingsIcons.EventBusy, SettingsIcons.Schedule, SettingsIcons.MyLocation)

        // measured on Icons.Filled's own icons of material-icons-extended-android 1.7.8 with shape(): the number of
        // paths, of their nodes, and the hash of the nodes' text, and how each path is filled, which is materialPath's
        // default there: black, fully opaque, not stroked, non-zero
        assertThat(copied.associate { it.name to shape(it) }).isEqualTo(mapOf(
            "Filled.SolarPower" to expected(10, 50, -877365170),
            "Filled.ElectricCar" to expected(2, 43, 995439527),
            "Filled.EvStation" to expected(1, 42, -585541679),
            "Filled.WbCloudy" to expected(1, 9, 1954581329),
            "Filled.EventBusy" to expected(1, 38, -955125091),
            "Filled.Schedule" to expected(2, 19, -750104808),
            "Filled.MyLocation" to expected(1, 30, -484363244),
        ))
        assertThat(copied).allSatisfy {
            assertThat(listOf(it.viewportWidth, it.viewportHeight)).containsExactly(24f, 24f)
            assertThat(listOf(it.defaultWidth, it.defaultHeight)).containsExactly(24.dp, 24.dp)
            assertThat(it.autoMirror).`as`("%s mirrored right to left", it.name).isFalse()
        }
    }

    /** What an icon draws: its paths' count, their nodes' count and the hash of the nodes' text, and their fills. */
    private data class Shape(val paths: Int, val nodes: Int, val hash: Int, val fills: List<Fill>)

    /** How one path is filled and stroked. */
    private data class Fill(
        val fill: Brush?,
        val fillAlpha: Float,
        val stroke: Brush?,
        val strokeAlpha: Float,
        val type: PathFillType,
    )

    /** The [Shape] of an icon whose paths all are filled as materialPath does by default. */
    private fun expected(paths: Int, nodes: Int, hash: Int) = Shape(paths, nodes, hash,
        List(paths) { Fill(SolidColor(Color.Black), 1f, null, 1f, PathFillType.NonZero) })

    /** An icon's [Shape]; `Close` is an object, whose own text differs per run. */
    private fun shape(icon: ImageVector): Shape {
        val paths = (0 until icon.root.size).map { icon.root[it] as VectorPath }
        val nodes = paths.joinToString(";") { path ->
            path.pathData.joinToString(" ") { if (it == PathNode.Close) "Close" else it.toString() }
        }
        return Shape(paths.size, paths.sumOf { it.pathData.size }, nodes.hashCode(),
            paths.map { Fill(it.fill, it.fillAlpha, it.stroke, it.strokeAlpha, it.pathFillType) })
    }

    @Test
    fun eachRowIsOneButtonThatReadsItsNameAndValuesButNothingOfItsIcon() {
        show()

        SettingsPage.entries.forEach { page ->
            val row = row(page)
            assertThat(row.config.getOrNull(SemanticsProperties.Role)).isEqualTo(Role.Button)
            assertThat(row.config.getOrNull(SemanticsProperties.ContentDescription))
                .`as`("what %s's icon reads", page).isNull()
            assertThat(row.config[SemanticsProperties.Text].map { it.text }).hasSize(2).first()
                .isEqualTo(text(page.title()))
        }
    }

    @Test
    fun eachRowIsAtLeast56DpHigh() {
        show()

        (SettingsPage.entries.map { it to row(it) } + ("notifications" to notificationsRow()) +
            ("battery" to batteryRow()) + ("licences" to licencesRow())).forEach { (page, row) ->
            assertThat(row.size.height / row.layoutInfo.density.density).`as`("the height of %s's row", page)
                .isGreaterThanOrEqualTo(56f)
        }
    }

    /** The notifications' row, after the pages', scrolled to. */
    private fun notificationsRow() = compose.onNode(hasClickAction() and hasText(text(R.string.settings_notifications)))
        .performScrollTo().fetchSemanticsNode()

    @Test
    fun theNotificationsRowIsOneButtonBetweenThePagesAndTheLicences() {
        show()

        val row = notificationsRow()
        assertThat(row.config.getOrNull(SemanticsProperties.Role)).isEqualTo(Role.Button)
        assertThat(row.config.getOrNull(SemanticsProperties.ContentDescription)).`as`("what its icon reads").isNull()
        assertThat(row.config[SemanticsProperties.Text].map { it.text })
            .containsExactly(text(R.string.settings_notifications), text(R.string.settings_notifications_summary))
        assertThat(row.size.height / row.layoutInfo.density.density).isGreaterThanOrEqualTo(56f)
        val last = row(SettingsPage.entries.last()).positionInRoot.y
        assertThat(notificationsRow().positionInRoot.y).isGreaterThan(last)
            .isLessThan(licencesRow().positionInRoot.y)
    }

    /** The battery optimisation's row, after the notifications', scrolled to. */
    private fun batteryRow() = compose.onNode(hasClickAction() and hasText(text(R.string.settings_battery)))
        .performScrollTo().fetchSemanticsNode()

    private fun batteryLine() = batteryRow().config[SemanticsProperties.Text].map { it.text }

    private fun exempt(now: Boolean) = shadowOf(compose.activity.getSystemService(PowerManager::class.java))
        .setIgnoringBatteryOptimizations(compose.activity.packageName, now)

    @Test
    fun theBatteryRowSitsBetweenTheNotificationsAndTheLicencesAndAlwaysShows() {
        exempt(true)
        show()

        val row = batteryRow()
        assertThat(row.config.getOrNull(SemanticsProperties.Role)).isEqualTo(Role.Button)
        assertThat(row.size.height / row.layoutInfo.density.density).isGreaterThanOrEqualTo(56f)
        assertThat(batteryRow().positionInRoot.y).isGreaterThan(notificationsRow().positionInRoot.y)
            .isLessThan(licencesRow().positionInRoot.y)
    }

    @Test
    fun theBatteryRowSaysWhetherTheAppIsExemptAndReadsItAgainOnResume() {
        exempt(false)
        show()
        assertThat(batteryLine()).containsExactly("Battery optimisation",
            "Android may stop the app's notices. Tap to exempt the app.")

        exempt(true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        assertThat(batteryLine()).containsExactly("Battery optimisation",
            "The app is exempt: Android does not stop its notices.")
    }

    @Test
    @Config(qualifiers = "nl")
    fun theBatteryRowIsInDutch() {
        exempt(false)
        show()

        assertThat(batteryLine()).containsExactly("Batterijoptimalisatie",
            "Android kan de meldingen van de app stoppen. Tik om de app uit te zonderen.")
        exempt(true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertThat(batteryLine()).last().isEqualTo("De app is uitgezonderd: Android stopt de meldingen niet.")
    }

    @Test
    fun theBatteryRowOpensAndroidsListOfTheAppsBatteryOptimisation() {
        show()

        click(R.string.settings_battery)

        assertThat(shadowOf(compose.activity).nextStartedActivity.action)
            .isEqualTo(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    @Test
    fun theNotificationsRowOpensAndroidsSettingsOfTheAppsNotifications() {
        show()

        click(R.string.settings_notifications)

        val started = shadowOf(compose.activity).nextStartedActivity
        assertThat(started.action).isEqualTo(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        assertThat(started.getStringExtra(Settings.EXTRA_APP_PACKAGE)).isEqualTo(compose.activity.packageName)
    }

    /** The "Wi-Fi only" switch's row, scrolled to. */
    private fun wifiRow() = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        .performScrollTo()

    @Test
    fun theForecastPageEndsWithTheWifiOnlySwitchAsOneRowReadWithItsLabelAndHint() {
        show()
        open(SettingsPage.FORECAST)

        val row = wifiRow().fetchSemanticsNode()
        assertThat(row.config[SemanticsProperties.Text].map { it.text })
            .containsExactly(text(R.string.forecast_wifi_only), text(R.string.forecast_wifi_only_hint))
        assertThat(row.config[SemanticsProperties.ToggleableState]).isEqualTo(ToggleableState.Off)
        assertThat(row.size.height / row.layoutInfo.density.density).isGreaterThanOrEqualTo(48f)
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).assertCountEquals(1)
    }

    @Test
    fun theWifiOnlySwitchAppliesAtOnceAndLeavesNothingToSaveOrDiscard() {
        show()
        open(SettingsPage.FORECAST)

        wifiRow().performClick()
        compose.waitForIdle()

        assertThat(wifiOnly.asked).containsExactly(true)
        assertThat(wifiRow().fetchSemanticsNode().config[SemanticsProperties.ToggleableState])
            .isEqualTo(ToggleableState.On)
        up()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.settings_discard_text)).assertDoesNotExist()
        compose.onNode(hasText(text(R.string.settings_title))).assertExists()
        assertThat(access.written).isEmpty()
    }

    @Test
    @Config(qualifiers = "nl")
    fun theNotificationsRowAndTheWifiOnlySwitchAreInDutch() {
        show()

        assertThat(notificationsRow().config[SemanticsProperties.Text].map { it.text })
            .containsExactly("Meldingen", "Opent de instellingen van Android voor deze app")
        open(SettingsPage.FORECAST)
        assertThat(wifiRow().fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text })
            .containsExactly("Alleen wifi", "De update elk uur terwijl de app dicht is wacht op wifi, of een ander " +
                "netwerk zonder datalimiet. Uit: elk netwerk.")
    }

    @Test
    fun theWifiOnlySwitchShowsWhatIsStoredAndSwitchesItOff() {
        wifiOnly.now.value = true
        show()
        open(SettingsPage.FORECAST)

        wifiRow().performClick()
        compose.waitForIdle()

        assertThat(wifiOnly.asked).containsExactly(false)
    }

    /** The open source licences' row, after the pages', scrolled to. */
    private fun licencesRow() = compose.onNode(hasClickAction() and hasText(text(R.string.settings_licences)))
        .performScrollTo().fetchSemanticsNode()

    @Test
    fun theLastRowIsOneButtonThatOpensTheLicencesWhoseBackAndUpReturnToTheList() {
        val session = show()
        val row = licencesRow()
        assertThat(row.config.getOrNull(SemanticsProperties.Role)).isEqualTo(Role.Button)
        assertThat(row.config.getOrNull(SemanticsProperties.ContentDescription)).`as`("what its icon reads").isNull()
        assertThat(row.positionInRoot.y).isGreaterThan(row(SettingsPage.entries.last()).positionInRoot.y)

        click(R.string.settings_licences)
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.settings_licences)) and !hasClickAction()).assertExists()
        assertThat(session.page.value).isNull()
        // the app's own assets, as the build made them: the app's licence comes first
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasClickAction() and hasText("Car charge planner (GPL-3.0-or-later)"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.settings_title))).assertExists()
        assertThat(closed).isZero()

        click(R.string.settings_licences)
        compose.waitForIdle()
        up()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.settings_title))).assertExists()
        assertThat(closed).isZero()
    }

    @Test
    fun theLicencesStayOpenAfterTheSystemEndedTheApp() {
        val restoration = StateRestorationTester(compose)
        val session = session()
        restoration.setContent {
            AppTheme {
                val page by session.page.collectAsState()
                SettingsScreen(session, page, OffWifiOnly)
            }
        }
        compose.waitForIdle()
        click(R.string.settings_licences)
        compose.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.settings_licences)) and !hasClickAction()).assertExists()
        compose.onNode(hasText(text(R.string.settings_title))).assertDoesNotExist()
    }

    @Test
    fun eachRowDrawsAnIconInTheThemesColourBeforeItsName() {
        show()

        SettingsPage.entries.forEach { page ->
            // exact colour: a filled shape has opaque pixels inside, only its edges are blended with the ground
            assertThat(drawnBefore(page).count { Color(it) == onSurfaceVariant })
                .`as`("%s's icon in onSurfaceVariant", page).isPositive()
        }
    }

    /** The row of [page] in the list, scrolled to. */
    private fun row(page: SettingsPage) =
        compose.onNode(hasClickAction() and hasText(text(page.title()))).performScrollTo().fetchSemanticsNode()

    /** The pixels at the start of [page]'s row, up to its name. */
    private fun drawnBefore(page: SettingsPage): IntArray {
        val row = row(page)
        val name = compose.onNode(hasText(text(page.title())), useUnmergedTree = true).fetchSemanticsNode()
        val start = compose.picture(Rect(row.boundsInRoot.left, row.boundsInRoot.top, name.boundsInRoot.left,
            row.boundsInRoot.bottom))
        val pixels = IntArray(start.width * start.height)
        start.getPixels(pixels, 0, start.width, 0, 0, start.width, start.height)
        return pixels
    }

    @Test
    fun theGapBetweenTwoRowsIsOneDividerThick() {
        show()

        val rows = SettingsPage.entries.map { row(it) } + notificationsRow() + batteryRow() + licencesRow()
        val divider = DividerDefaults.Thickness.value * rows.first().layoutInfo.density.density
        val gaps = rows.zipWithNext { above, below ->
            below.positionInRoot.y - (above.positionInRoot.y + above.size.height)
        }
        assertThat(gaps).allSatisfy { assertThat(it).isCloseTo(divider, within(0.5f)) }
    }

    @Test
    fun noDividerAboveTheFirstRowOrUnderTheLast() {
        // at twice the font size the list is longer than the screen, so where it ends shows in its scroll range
        show(fontScaleTwo = true)

        val list = compose.onNode(hasScrollAction()).fetchSemanticsNode()
        val first = compose.onNode(hasClickAction() and hasText(text(SettingsPage.entries.first().title())))
            .fetchSemanticsNode()
        val last = compose.onNode(hasClickAction() and hasText(text(R.string.settings_licences))).fetchSemanticsNode()
        // only the list's own padding, 8 dp, lies between a row and the list's edge
        val padding = 8f * list.layoutInfo.density.density
        assertThat(first.positionInRoot.y - list.positionInRoot.y).isCloseTo(padding, within(0.5f))
        val range = list.config[SemanticsProperties.VerticalScrollAxisRange]
        assertThat(range.maxValue()).isPositive()
        // the list's content, from its top: what it shows plus how far it scrolls
        val listEnd = list.size.height + range.maxValue()
        assertThat(last.positionInRoot.y + last.size.height + padding - list.positionInRoot.y)
            .isCloseTo(listEnd, within(0.5f))
    }

    /**
     * Checks that every row's values, with Location's at their longest (a long place name), show whole at twice the
     * font size: on every line they need, none cut short, within their row.
     *
     * @return the number of lines Location's values take
     */
    private fun assertEveryRowsValuesShowWhole(): Int {
        val name = PlaceName("Zonnedorpenzonneveldenzonnebergenzonnewoudenzonnemeerzonnehoeve, Zonnegouw, Zonneland")
        show(session(config = stored.withSystem(stored.system().withPlace(Coordinates(52.0907, 5.1214), amsterdam,
            name), stored.typical())), fontScaleTwo = true)
        return SettingsPage.entries.map { page ->
            val row = row(page)
            val summary = row.config[SemanticsProperties.Text].last().text
            val words = compose.onNode(hasText(summary), useUnmergedTree = true).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            words.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
            val layout = layouts.single()
            assertThat(layout.multiParagraph.didExceedMaxLines).`as`("%s's values need more lines", page).isFalse()
            assertThat((0 until layout.lineCount).filter { layout.isLineEllipsized(it) }).`as`("%s's cut lines", page)
                .isEmpty()
            assertThat(row.boundsInRoot.bottom).`as`("the bottom of %s's row", page)
                .isGreaterThanOrEqualTo(words.boundsInRoot.bottom)
            layout.lineCount
        }[SettingsPage.LOCATION.ordinal]
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun aRowsValuesWrapWithoutBeingCutAtTwiceTheFontSizeOnANarrowPhone() {
        assertThat(assertEveryRowsValuesShowWhole()).isGreaterThan(2)
    }

    @Test
    @Config(qualifiers = "nl-w320dp-h640dp")
    fun aRowsValuesWrapWithoutBeingCutAtTwiceTheFontSizeOnANarrowPhoneInDutch() {
        assertThat(assertEveryRowsValuesShowWhole()).isGreaterThan(2)
    }

    @Test
    @Config(qualifiers = "w640dp-h320dp-land")
    fun aRowsValuesWrapWithoutBeingCutAtTwiceTheFontSizeOnAPhoneOnItsSide() {
        assertThat(assertEveryRowsValuesShowWhole()).isGreaterThan(1)
    }

    @Test
    fun dismissingTheDiscardQuestionWithBackKeepsEditing() {
        val session = askToDiscard()

        compose.runOnIdle { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        assertStillEditing(session)
    }

    @Test
    fun dismissingTheDiscardQuestionWithATapOutsideKeepsEditing() {
        val session = askToDiscard()

        compose.runOnIdle {
            val window = ShadowDialog.getLatestDialog().window!!.decorView
            val now = SystemClock.uptimeMillis()
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
                // well away from the dialog, above and to the left of its window
                val touch = MotionEvent.obtain(now, now, action, -100f, -100f, 0)
                window.dispatchTouchEvent(touch)
                touch.recycle()
            }
        }
        compose.waitForIdle()

        assertStillEditing(session)
    }

    /** The Car and house page with an edit, and Back's question. */
    private fun askToDiscard(): SettingsSession {
        val session = show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
        compose.onNode(isDialog()).assertExists()
        return session
    }

    private fun assertStillEditing(session: SettingsSession) {
        compose.onNode(isDialog()).assertDoesNotExist()
        assertThat(session.discardAsked.value).isFalse()
        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).assert(hasText("75"))
    }

    @Test
    fun aFailedSaveIsReadAtOnceUnderTheTopAppBarAndItsEnglishDetailsOpenThePage() {
        show()
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")
        access.writeFails = true

        click(R.string.action_save)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.settings_not_saved)).assert(!hasAnyAncestor(hasScrollAction()))
        val details = text(R.string.details_in_english, "No space left on device")
        compose.onNodeWithText(details, useUnmergedTree = true).assert(hasAnyAncestor(hasScrollAction()))
        compose.onNodeWithText(text(R.string.settings_save_failed)).assert(hasAnyAncestor(hasScrollAction()))
    }

    @Test
    @Config(qualifiers = "w480dp-h320dp-land")
    fun aFailedSaveWithALongDetailLeavesThePageItsRoomOnASmallScreenAtTwiceTheFontSize() {
        val detail = "Could not write /data/user/0/nl.enadeag.carchargeplanner/files/engine.json.tmp-1730637045123 " +
            "because the file system reported that no space is left on the device and the write stopped."
        assertThat(detail.length).isGreaterThan(180)
        show(fontScaleTwo = true)
        open(SettingsPage.CAR_AND_HOUSE)
        field(text(R.string.car_battery)).performTextReplacement("75")
        access.writeFails = true
        access.writeProblem = detail

        click(R.string.action_save)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.settings_not_saved)).assertIsDisplayed()
        compose.assertScrolls()
        compose.onNodeWithText(text(R.string.details_in_english, detail), useUnmergedTree = true).performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun withTwoProblemsTheFocusGoesToTheUpperOne() {
        show()
        open(SettingsPage.PLANNING)
        click(R.string.more_settings)
        field(text(R.string.planning_margin)).performTextReplacement("lots")
        field(text(R.string.planning_minimum)).performTextReplacement("lots")

        click(R.string.action_save)
        compose.waitForIdle()

        field(text(R.string.planning_minimum)).assertIsFocused()
    }

    @Test
    fun onEveryPageOnlyTheLastFieldHasTheKeyboardsDone() {
        val session = show()
        for (page in SettingsPage.entries) {
            session.open(page)
            compose.waitForIdle()
            when (page) {
                SettingsPage.SOLAR -> click(R.string.panel_add)
                SettingsPage.CHARGER -> click(R.string.more_settings)
                SettingsPage.FORECAST -> {
                    pressProviderFold()
                    compose.assertOnlyTheLastFieldIsDone()
                    pressProviderFold(text(R.string.provider_api_key))
                }
                SettingsPage.CAR_AND_HOUSE, SettingsPage.PLANNING -> {
                    compose.assertOnlyTheLastFieldIsDone()
                    click(R.string.more_settings)
                }
                SettingsPage.AWAY -> repeat(2) { click(R.string.away_add) }
                else -> Unit
            }
            compose.waitForIdle()
            if (page == SettingsPage.AWAY) {
                // its times are chosen on the picker, not typed
                compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
            } else {
                compose.assertOnlyTheLastFieldIsDone()
            }
            session.back()
            session.discard()
            compose.waitForIdle()
        }
    }

    @Test
    fun theApiKeysKeyboardIsForAPasswordWithoutCorrections() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()

        apiKey.performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()

        val editor = EditorInfo()
        compose.runOnIdle { textEditor(compose.activity.window.decorView)!!.onCreateInputConnection(editor) }
        assertThat(editor.inputType and InputType.TYPE_MASK_VARIATION)
            .isEqualTo(InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertThat(editor.inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT).isZero()
    }

    @Test
    fun saveOnTheForecastPageWaitsForTheKeysAndWhileItSaves() {
        val keys = CompletableDeferred<Unit>()
        access.keysGate = keys
        show()
        open(SettingsPage.FORECAST)
        compose.onNodeWithText(text(R.string.action_save)).assertIsNotEnabled()

        keys.complete(Unit)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.action_save)).assertIsEnabled()
        pressProviderFold()
        baseUrl.performTextInput("https://example.org")
        access.readGate = CompletableDeferred()
        click(R.string.action_save)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.saving)).assertIsNotEnabled()
    }

    @Test
    fun anotherPageAllowsScreenshotsAndAutofill() {
        show()

        open(SettingsPage.CAR_AND_HOUSE)

        assertThat(secure()).isFalse()
        assertThat(autofillExcluded()).isFalse()
    }

    @Test
    fun systemBackFromTheForecastPageEndsItsProtection() {
        show()
        open(SettingsPage.FORECAST)
        assertThat(secure()).isTrue()

        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()

        assertThat(secure()).isFalse()
        assertThat(autofillExcluded()).isFalse()
    }

    @Test
    fun backAndDiscardFromTheForecastPageEndItsProtection() {
        show()
        open(SettingsPage.FORECAST)
        pressProviderFold()
        baseUrl.performTextInput("https://example.org")
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()
        assertThat(secure()).isTrue()

        click(R.string.discard)
        compose.waitForIdle()

        assertThat(secure()).isFalse()
        assertThat(autofillExcluded()).isFalse()
    }

    @Test
    fun theForecastPageIsProtectedAgainAfterTurningThePhoneAndAfterTheSystemEndedTheApp() {
        val restoration = StateRestorationTester(compose)
        var session by mutableStateOf(session())
        restoration.setContent {
            AppTheme {
                val page by session.page.collectAsState()
                SettingsScreen(session, page, OffWifiOnly)
            }
        }
        open(SettingsPage.FORECAST)

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertThat(secure()).isTrue()
        assertThat(autofillExcluded()).isTrue()

        session = session(handle.afterTheSystemEndedTheApp())
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertThat(secure()).isTrue()
        assertThat(autofillExcluded()).isTrue()
    }

    @Test
    fun theOpenMeteoAddressHintIsTheAppsOwnAndSaysHttps() {
        show()

        open(SettingsPage.FORECAST)
        pressProviderFold()

        val hint = text(R.string.provider_open_meteo_base_url_hint)
        assertThat(hint).contains("https://")
        compose.onNodeWithText(hint, useUnmergedTree = true).assertExists()
    }

    /** The view that takes the keyboard's input, Compose's own. */
    private fun textEditor(view: View): View? = views(view).firstOrNull { it.onCheckIsTextEditor() }
}
