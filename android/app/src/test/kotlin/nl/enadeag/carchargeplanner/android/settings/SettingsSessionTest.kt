package nl.enadeag.carchargeplanner.android.settings

import androidx.lifecycle.SavedStateHandle
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.Optional
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nl.enadeag.carchargeplanner.android.afterTheSystemEndedTheApp
import nl.enadeag.carchargeplanner.android.form.CarForm
import nl.enadeag.carchargeplanner.android.form.ChargerForm
import nl.enadeag.carchargeplanner.android.form.FieldProblem
import nl.enadeag.carchargeplanner.android.form.ForecastForm
import nl.enadeag.carchargeplanner.android.form.HouseForm
import nl.enadeag.carchargeplanner.android.form.LocationForm
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.form.PanelsForm
import nl.enadeag.carchargeplanner.android.form.PlanningForm
import nl.enadeag.carchargeplanner.android.form.WeeklyAwayForm
import nl.enadeag.carchargeplanner.android.setup.FakePhoneLocation
import nl.enadeag.carchargeplanner.android.setup.LocationFinder
import nl.enadeag.carchargeplanner.android.setup.PlaceSearch
import nl.enadeag.carchargeplanner.android.setup.SetUpCheck
import nl.enadeag.carchargeplanner.android.store.FakeEngineAccess
import nl.enadeag.carchargeplanner.android.store.Saves
import nl.enadeag.carchargeplanner.android.store.StartState
import nl.enadeag.carchargeplanner.android.store.StoredKeys
import nl.enadeag.carchargeplanner.engine.config.Coordinates
import nl.enadeag.carchargeplanner.engine.config.EngineConfig
import nl.enadeag.carchargeplanner.engine.config.ForecastSelection
import nl.enadeag.carchargeplanner.engine.config.PlaceName
import nl.enadeag.carchargeplanner.engine.config.ProviderId
import nl.enadeag.carchargeplanner.engine.forecast.ConnectionResult
import nl.enadeag.carchargeplanner.engine.forecast.Place
import nl.enadeag.carchargeplanner.engine.forecast.PlaceResults
import nl.enadeag.carchargeplanner.engine.secrets.KeyChanges
import nl.enadeag.carchargeplanner.engine.secrets.Secrets
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSessionTest {

    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val openMeteo = ProviderId("open-meteo")
    private val forecastSolar = ProviderId("forecast-solar")
    private val draft = EngineConfig.setUpDraft(amsterdam, openMeteo)
    private val stored = draft.withSystem(draft.system().withUnnamedLocation(Coordinates(52.0907, 5.1214), amsterdam),
        draft.typical())
    private val access = FakeEngineAccess(StartState.Ready(stored))
    private val handle = SavedStateHandle()
    private val phone = FakePhoneLocation()
    private var closed = 0
    private val unusable = mutableListOf<StartState.WithoutSettings>()

    private fun TestScope.session(on: SavedStateHandle = handle, saves: Saves = Saves(access, backgroundScope)) =
        SettingsSession(on, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access, saves, phone,
            backgroundScope, StandardTestDispatcher(testScheduler), stored, { closed++ }) { unusable += it }
            .also { runCurrent() }

    private fun storedNow() = (access.settings as StartState.Ready).config

    @Test
    fun backFromAPageWithoutEditsGoesToTheListAndFromTheListLeavesSettings() = runTest {
        val session = session()
        session.open(SettingsPage.CHARGER)
        assertThat(session.page.value).isEqualTo(SettingsPage.CHARGER)

        session.back()
        assertThat(session.page.value).isNull()
        assertThat(closed).isZero()
        session.back()

        assertThat(closed).isEqualTo(1)
    }

    @Test
    fun backWithEditsAsksAndKeepEditingStaysWithTheEdits() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")

        session.back()
        assertThat(session.discardAsked.value).isTrue()
        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
        session.keepEditing()

        assertThat(session.discardAsked.value).isFalse()
        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
        assertThat(session.forms.car.text(CarForm.Field.BATTERY)).isEqualTo("75")
        assertThat(access.written).isEmpty()
    }

    @Test
    fun discardGoesToTheListAndThePageOpensAgainWithTheStoredValuesAndNoProblems() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "lots")
        session.save()
        assertThat(session.forms.car.problems.value).isNotEmpty()
        session.back()

        session.discard()
        assertThat(session.page.value).isNull()
        session.open(SettingsPage.CAR_AND_HOUSE)

        assertThat(session.forms.car.text(CarForm.Field.BATTERY)).isEqualTo("60.0")
        assertThat(session.forms.car.problems.value).isEmpty()
        assertThat(session.refused.value).isFalse()
        assertThat(access.written).isEmpty()
    }

    @Test
    fun saveStoresOnlyThePageAndKeepsItOpenWithoutEdits() = runTest {
        val saves = Saves(access, backgroundScope)
        val session = session(saves = saves)
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")

        session.save()
        runCurrent()

        assertThat(storedNow().system().car().usableBatteryKwh()).isEqualTo(75.0)
        assertThat(storedNow().planning()).isEqualTo(stored.planning())
        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Saved)
        assertThat(session.forms.car.isEdited()).isFalse()
        assertThat(session.config.value).isEqualTo(storedNow())
        assertThat(saves.lastOutcome.value).isNull()
        assertThat(saves.changes.value).isEqualTo(1)
        session.back()
        assertThat(session.page.value).isNull()
    }

    @Test
    fun aRefusedValueShowsItsProblemSavesNothingAndCountsAsShown() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "lots")

        session.save()
        runCurrent()

        assertThat(access.written).isEmpty()
        assertThat(session.refused.value).isTrue()
        assertThat(session.problemsShown.value).isEqualTo(1)
        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Idle)
        assertThat(session.forms.car.problems.value).containsEntry(CarForm.Field.BATTERY, FieldProblem.NotANumber)
    }

    @Test
    fun backWaitsWhileThePageSaves() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")
        val gate = CompletableDeferred<Unit>()
        access.readGate = gate

        session.save()
        runCurrent()
        session.back()

        assertThat(session.page.value).isEqualTo(SettingsPage.CAR_AND_HOUSE)
        assertThat(session.discardAsked.value).isFalse()
        gate.complete(Unit)
        runCurrent()
        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Saved)
    }

    @Test
    fun aFailedWriteSaysWhyAndKeepsTheEdits() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")
        access.writeFails = true

        session.save()
        runCurrent()

        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Failed("No space left on device"))
        assertThat(session.forms.car.text(CarForm.Field.BATTERY)).isEqualTo("75")
        assertThat(session.forms.car.isEdited()).isTrue()
    }

    @Test
    fun sayingASavedMessageWasShownLeavesAFailureStanding() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")
        access.writeFails = true
        session.save()
        runCurrent()

        session.savedShown()

        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Failed("No space left on device"))
    }

    @Test
    fun keysThatCouldNotBeStoredSaySoAndTheTypedKeyStays() = runTest {
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(openMeteo, "api_key", "K1")
        access.keysFail = true

        session.save()
        runCurrent()

        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.KeysNotSaved)
        assertThat(session.forms.forecast.text(openMeteo, "api_key")).isEqualTo("K1")
        assertThat(access.written).isEmpty()
    }

    @Test
    fun theForecastPageWaitsForTheKeysBeforeItSaves() = runTest {
        val session = session()
        session.open(SettingsPage.FORECAST)
        assertThat(session.keys.value).isNull()

        session.save()
        runCurrent()

        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Idle)
        assertThat(session.keys.value).isEqualTo(StoredKeys.Read(Secrets.NONE))
    }

    @Test
    fun aStoredKeyFillsItsFieldAndAKeyTypedIsNeverInTheSavedState() = runTest {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        assertThat(session.forms.forecast.text(openMeteo, "api_key")).isEqualTo("STORED1")

        session.forms.forecast.edit(openMeteo, "api_key", "TYPED2")

        val kept = handle.keys().map { handle.get<Any>(it).toString() }
        assertThat(kept).noneMatch { it.contains("TYPED2") || it.contains("STORED1") }
        val again = session(handle.afterTheSystemEndedTheApp())
        assertThat(again.page.value).isEqualTo(SettingsPage.FORECAST)
        assertThat(again.forms.forecast.text(openMeteo, "api_key")).isEqualTo("STORED1")
    }

    @Test
    fun keysThatCouldNotBeReadAreNotAskedForAndOneLeftEmptyStays() = runTest {
        access.keysUnreadable = true
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        assertThat(session.keys.value).isEqualTo(StoredKeys.Unreadable)
        assertThat(session.forms.forecast.keysReadable()).isFalse()
        session.forms.forecast.chooseFallback(forecastSolar)

        session.save()
        runCurrent()

        assertThat(access.written).containsExactly("settings")
        assertThat(storedNow().forecast().fallback()).contains(forecastSolar)
    }

    @Test
    fun theOpenPageAndTheTypedTextsSurviveTheSystemEndingTheAppButNotTheProblems() = runTest {
        val session = session()
        session.open(SettingsPage.SOLAR)
        val row = session.forms.panels.rowIds.value.single()
        session.forms.panels.edit(row, PanelsForm.Field.COUNT, "many")
        session.save()
        assertThat(session.forms.panels.problems(row).value).isNotEmpty()

        val again = session(handle.afterTheSystemEndedTheApp())

        assertThat(again.page.value).isEqualTo(SettingsPage.SOLAR)
        val kept = again.forms.panels.rowIds.value.single()
        assertThat(again.forms.panels.text(kept, PanelsForm.Field.COUNT)).isEqualTo("many")
        assertThat(again.forms.panels.problems(kept).value).isEmpty()
        assertThat(again.forms.panels.isEdited()).isTrue()
    }

    @Test
    fun theDiscardQuestionSurvivesTheSystemEndingTheApp() = runTest {
        val session = session()
        session.open(SettingsPage.PLANNING)
        session.forms.planning.edit(PlanningForm.Field.MARGIN, "50")
        session.back()

        val again = session(handle.afterTheSystemEndedTheApp())

        assertThat(again.discardAsked.value).isTrue()
    }

    @Test
    fun theLastArrayStaysAndRemovingAnotherActsAtOnce() = runTest {
        val session = session()
        session.open(SettingsPage.SOLAR)
        val panels = session.forms.panels
        val first = panels.rowIds.value.single()
        assertThat(panels.remove(first)).isFalse()

        val second = panels.add()
        assertThat(panels.remove(first)).isTrue()

        assertThat(panels.rowIds.value).containsExactly(second)
    }

    @Test
    fun savingAnotherPageOrTheLocationPageUntouchedKeepsThePlaceName() = runTest {
        val named = stored.withSystem(stored.system().withPlace(Coordinates(52.0907, 5.1214), amsterdam,
            PlaceName("Utrecht, Netherlands")), stored.typical())
        access.settings = StartState.Ready(named)
        val session = SettingsSession(handle, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access,
            Saves(access, backgroundScope), phone, backgroundScope,
            StandardTestDispatcher(testScheduler), named, { }) { }
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")

        session.save()
        runCurrent()
        session.back()
        session.open(SettingsPage.LOCATION)
        session.forms.location.choose(ZoneId.of("Asia/Tokyo"))
        session.save()
        runCurrent()

        assertThat(storedNow().system().car().usableBatteryKwh()).isEqualTo(75.0)
        assertThat(storedNow().system().place()).contains(PlaceName("Utrecht, Netherlands"))
        assertThat(storedNow().system().timezone()).isEqualTo(ZoneId.of("Asia/Tokyo"))
        assertThat(session.forms.location.placeName()).isEqualTo(PlaceName("Utrecht, Netherlands"))
    }

    private fun TestScope.sessionOverAStoredPlainHttpAddress(): SettingsSession =
        sessionOver(ForecastSelection(openMeteo, Optional.empty(),
            mapOf(openMeteo to mapOf("base_url" to "http://localhost:8080"))))

    private fun TestScope.sessionOver(forecast: ForecastSelection): SettingsSession {
        val config = stored.withForecast(forecast)
        access.settings = StartState.Ready(config)
        return SettingsSession(handle, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access,
            Saves(access, backgroundScope), phone, backgroundScope,
            StandardTestDispatcher(testScheduler), config, { }) { }
            .also { runCurrent() }
    }

    @Test
    fun anAddressTypedForAProviderNotChosenIsRefusedAtItsFieldAndNothingIsWritten() = runTest {
        val session = sessionOver(ForecastSelection(forecastSolar, Optional.empty(), mapOf()))
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(openMeteo, "base_url", "http://localhost:8080")

        session.save()
        runCurrent()

        assertThat(access.written).isEmpty()
        assertThat(session.refused.value).isTrue()
        assertThat(session.forms.forecast.problems.value).containsExactlyEntriesOf(mapOf(
            ForecastForm.Target.Setting(openMeteo, "base_url") to FieldProblem.ServerAddress))
    }

    /** Check until it works, then an address Check refuses: the field shows why, and the earlier result is gone. */
    private fun TestScope.aRefusedCheckDropsTheEarlierResult(role: SettingsSession.Role, forecast: ForecastSelection) {
        val session = sessionOver(forecast)
        session.open(SettingsPage.FORECAST)
        runCurrent()
        val check = if (role == SettingsSession.Role.PRIMARY) session.primaryCheck else session.fallbackCheck
        session.forms.forecast.edit(openMeteo, "base_url", "https://localhost:8443")
        session.checkConnection(role)
        runCurrent()
        access.checks.single().complete(ConnectionResult(true, 2, "Works"))
        runCurrent()
        assertThat(check.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)

        session.forms.forecast.edit(openMeteo, "base_url", "http://localhost:8080")
        session.checkConnection(role)
        runCurrent()

        assertThat(check.state.value).isEqualTo(SetUpCheck.State.NotAsked)
        assertThat(access.checked).hasSize(1)
        assertThat(session.forms.forecast.problems.value).containsExactlyEntriesOf(mapOf(
            ForecastForm.Target.Setting(openMeteo, "base_url") to FieldProblem.ServerAddress))
    }

    @Test
    fun aRefusedCheckOfThePrimaryDropsItsEarlierResult() = runTest {
        aRefusedCheckDropsTheEarlierResult(SettingsSession.Role.PRIMARY,
            ForecastSelection(openMeteo, Optional.empty(), mapOf()))
    }

    @Test
    fun aRefusedCheckOfTheFallbackDropsItsEarlierResult() = runTest {
        aRefusedCheckDropsTheEarlierResult(SettingsSession.Role.FALLBACK,
            ForecastSelection(forecastSolar, Optional.of(openMeteo), mapOf()))
    }

    /** A check that worked for a primary of Open-Meteo and a fallback of Forecast.Solar, both shown. */
    private fun TestScope.bothChecksWorked(): SettingsSession {
        val session = sessionOver(ForecastSelection(openMeteo, Optional.of(forecastSolar), mapOf()))
        session.open(SettingsPage.FORECAST)
        runCurrent()
        for (role in SettingsSession.Role.entries) {
            session.checkConnection(role)
            runCurrent()
        }
        access.checks.forEach { it.complete(ConnectionResult(true, 2, "Works")) }
        runCurrent()
        assertThat(session.primaryCheck.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)
        assertThat(session.fallbackCheck.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)
        return session
    }

    @Test
    fun editingAProvidersValueDropsTheResultOfTheCheckOfThatProviderOnly() = runTest {
        val session = bothChecksWorked()

        session.edit(openMeteo, "base_url", "https://localhost:8443")

        assertThat(session.primaryCheck.state.value).isEqualTo(SetUpCheck.State.NotAsked)
        assertThat(session.fallbackCheck.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)
    }

    @Test
    fun choosingAnotherProviderForARoleDropsThatRolesResultAndChoosingTheSameOneKeepsIt() = runTest {
        val session = bothChecksWorked()

        session.choose(SettingsSession.Role.PRIMARY, openMeteo)
        session.choose(SettingsSession.Role.FALLBACK, forecastSolar)
        assertThat(session.primaryCheck.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)
        assertThat(session.fallbackCheck.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)

        session.choose(SettingsSession.Role.FALLBACK, null)

        assertThat(session.fallbackCheck.state.value).isEqualTo(SetUpCheck.State.NotAsked)
        assertThat(session.primaryCheck.state.value).isInstanceOf(SetUpCheck.State.Works::class.java)

        session.choose(SettingsSession.Role.PRIMARY, forecastSolar)

        assertThat(session.primaryCheck.state.value).isEqualTo(SetUpCheck.State.NotAsked)
    }

    @Test
    fun anEditWhileTheCheckIsAskingDropsItAndItsLateAnswerIsNotShown() = runTest {
        val session = sessionOver(ForecastSelection(openMeteo, Optional.empty(), mapOf()))
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.checkConnection(SettingsSession.Role.PRIMARY)
        runCurrent()
        assertThat(session.primaryCheck.state.value).isEqualTo(SetUpCheck.State.Asking)

        session.edit(openMeteo, "base_url", "https://localhost:8443")
        access.checks.single().complete(ConnectionResult(true, 2, "Works"))
        runCurrent()

        assertThat(session.primaryCheck.state.value).isEqualTo(SetUpCheck.State.NotAsked)
    }

    @Test
    fun checkingTheFallbackWithAKeyInTheWrongFormShowsItAtTheKeyAndAsksNothing() = runTest {
        val session = sessionOver(ForecastSelection(openMeteo, Optional.of(forecastSolar), mapOf()))
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(forecastSolar, "api_key", "not a key!")

        session.checkConnection(SettingsSession.Role.FALLBACK)
        runCurrent()

        assertThat(access.checked).isEmpty()
        assertThat(access.written).isEmpty()
        assertThat(session.forms.forecast.problems.value).containsExactlyEntriesOf(mapOf(
            ForecastForm.Target.Setting(forecastSolar, "api_key") to FieldProblem.LettersAndDigits))
    }

    @Test
    fun aStoredPlainHttpAddressIsShownAndTheForecastPagesSaveIsRefusedAtItsFieldKeepingIt() = runTest {
        val session = sessionOverAStoredPlainHttpAddress()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        assertThat(session.forms.forecast.text(openMeteo, "base_url")).isEqualTo("http://localhost:8080")

        session.forms.forecast.chooseFallback(forecastSolar)
        session.save()
        runCurrent()

        assertThat(access.written).isEmpty()
        assertThat(session.refused.value).isTrue()
        assertThat(session.forms.forecast.problems.value).containsExactlyEntriesOf(mapOf(
            ForecastForm.Target.Setting(openMeteo, "base_url") to FieldProblem.ServerAddress))
        assertThat(session.forms.forecast.text(openMeteo, "base_url")).isEqualTo("http://localhost:8080")
        assertThat(storedNow().forecast().settingsOf(openMeteo)).containsEntry("base_url", "http://localhost:8080")
    }

    @Test
    fun aStoredPlainHttpAddressIsKeptWhenTheForecastPageSavesAnotherPrimaryWithoutAFallback() = runTest {
        val session = sessionOverAStoredPlainHttpAddress()
        session.open(SettingsPage.FORECAST)
        runCurrent()

        session.forms.forecast.choosePrimary(forecastSolar)
        session.save()
        runCurrent()

        assertThat(access.written).containsExactly("settings")
        assertThat(storedNow().forecast().primary()).isEqualTo(forecastSolar)
        assertThat(storedNow().forecast().fallback()).isEmpty()
        assertThat(storedNow().forecast().settingsOf(openMeteo)).containsEntry("base_url", "http://localhost:8080")
    }

    @Test
    fun checkConnectionShowsAProblemSaveWouldShowAtItsFieldAndAsksNothing() = runTest {
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(openMeteo, "base_url", "http://localhost:8080")
        val shownBefore = session.problemsShown.value

        session.checkConnection(SettingsSession.Role.PRIMARY)
        runCurrent()

        assertThat(access.checked).isEmpty()
        assertThat(access.written).isEmpty()
        assertThat(session.forms.forecast.problems.value).containsExactlyEntriesOf(mapOf(
            ForecastForm.Target.Setting(openMeteo, "base_url") to FieldProblem.ServerAddress))
        assertThat(session.problemsShown.value).isEqualTo(shownBefore + 1)

        session.forms.forecast.edit(openMeteo, "base_url", "https://localhost:8443")
        session.checkConnection(SettingsSession.Role.PRIMARY)
        runCurrent()

        assertThat(access.checked).containsExactly(openMeteo to mapOf("base_url" to "https://localhost:8443"))
        assertThat(session.forms.forecast.problems.value).isEmpty()
    }

    @Test
    fun anotherPageSavesAsBeforeWhileAPlainHttpAddressIsStored() = runTest {
        val session = sessionOverAStoredPlainHttpAddress()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")

        session.save()
        runCurrent()

        assertThat(access.written).containsExactly("settings")
        assertThat(storedNow().system().car().usableBatteryKwh()).isEqualTo(75.0)
        assertThat(storedNow().forecast().settingsOf(openMeteo)).containsEntry("base_url", "http://localhost:8080")
    }

    @Test
    fun aRealDifferenceInTheCoordinatesSavesTheLocationWithoutThePlaceName() = runTest {
        val named = stored.withSystem(stored.system().withPlace(Coordinates(52.0907, 5.1214), amsterdam,
            PlaceName("Utrecht, Netherlands")), stored.typical())
        access.settings = StartState.Ready(named)
        val session = SettingsSession(handle, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access,
            Saves(access, backgroundScope), phone, backgroundScope,
            StandardTestDispatcher(testScheduler), named, { }) { }
        session.open(SettingsPage.LOCATION)

        session.forms.location.edit(LocationForm.Field.LONGITUDE, "5.1215")
        session.save()
        runCurrent()

        assertThat(storedNow().system().place()).isEmpty()
        assertThat(storedNow().system().location()).isEqualTo(Coordinates(52.0907, 5.1215))
    }

    @Test
    fun inSettingsTypedCoordinatesLeaveTheStoredZone() = runTest {
        val lisbon = ZoneId.of("Europe/Lisbon")
        val stored = stored.withSystem(stored.system().withUnnamedLocation(Coordinates(38.72, -9.14), lisbon),
            stored.typical())
        access.settings = StartState.Ready(stored)
        val session = SettingsSession(handle, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access,
            Saves(access, backgroundScope), phone, backgroundScope,
            StandardTestDispatcher(testScheduler), stored, { }) { }
        session.open(SettingsPage.LOCATION)

        session.forms.location.edit(LocationForm.Field.LATITUDE, "38.8")

        assertThat(session.forms.location.timeZone()).isEqualTo(lisbon)
    }

    @Test
    fun thePlaceSearchUsesTheStoredPrimaryProvider() = runTest {
        access.settings = StartState.Ready(stored)
        val session = session()
        session.open(SettingsPage.LOCATION)

        session.places.edit("Utrecht")
        session.places.search()
        runCurrent()

        assertThat(access.searchedWith).containsExactly(openMeteo)
        assertThat(session.hasPlaceSearch(openMeteo)).isTrue()
        assertThat(session.hasPlaceSearch(forecastSolar)).isFalse()
    }

    @Test
    fun checkConnectionAsksWithTheValuesAsTypedNothingSaved() = runTest {
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        val forecast = session.forms.forecast
        forecast.edit(openMeteo, "base_url", "https://localhost:8443")
        forecast.edit(openMeteo, "api_key", "K1")
        forecast.chooseFallback(forecastSolar)

        session.checkConnection(SettingsSession.Role.PRIMARY)
        session.checkConnection(SettingsSession.Role.FALLBACK)
        runCurrent()

        assertThat(access.checked).containsExactly(
            openMeteo to mapOf("base_url" to "https://localhost:8443", "api_key" to "K1"),
            forecastSolar to mapOf())
        assertThat(access.written).isEmpty()
    }

    @Test
    fun aSaveOverAFileOfANewerVersionHandsItOn() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")
        access.settings = StartState.NewerVersion("version 99")

        session.save()
        runCurrent()

        assertThat(unusable).containsExactly(StartState.NewerVersion("version 99"))
    }

    @Test
    fun checkConnectionWithAnEmptiedKeyDoesNotUseTheStoredOne() = runTest {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(openMeteo, "api_key", "")

        session.checkConnection(SettingsSession.Role.PRIMARY)
        runCurrent()

        assertThat(access.checked).containsExactly(openMeteo to mapOf("api_key" to ""))
    }

    @Test
    fun checkConnectionWithAKeyLeftEmptyWhileTheKeysCouldNotBeReadLeavesItToTheStoredOne() = runTest {
        access.keysUnreadable = true
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(openMeteo, "api_key", "")

        session.checkConnection(SettingsSession.Role.PRIMARY)
        runCurrent()

        assertThat(access.checked).containsExactly(openMeteo to mapOf())
    }

    @Test
    fun anEmptiedKeyIsRemovedOnSave() = runTest {
        access.keys = Secrets(mapOf(openMeteo to mapOf("api_key" to "STORED1")))
        val session = session()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        session.forms.forecast.edit(openMeteo, "api_key", "")

        session.save()
        runCurrent()

        assertThat(access.keys.of(openMeteo)).doesNotContainKey("api_key")
        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Saved)
    }

    @Test
    fun anotherSavesOutcomeLeavesThePagesEditsAlone() = runTest {
        val saves = Saves(access, backgroundScope)
        val session = session(saves = saves)
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")

        val lisbon = Coordinates(38.72, -9.14)
        saves.update(KeyChanges.NONE) {
            it.withSystem(it.system().withUnnamedLocation(lisbon, amsterdam), it.typical())
        }
        runCurrent()

        assertThat(session.config.value.system().location()).isEqualTo(lisbon)
        assertThat(session.forms.car.text(CarForm.Field.BATTERY)).isEqualTo("75")
        assertThat(session.forms.car.isEdited()).isTrue()
        assertThat(session.saving.value).isEqualTo(SettingsSession.SaveState.Idle)
    }

    @Test
    fun aSavedValueShowsAsStored() = runTest {
        val session = session()
        session.open(SettingsPage.CAR_AND_HOUSE)
        session.forms.car.edit(CarForm.Field.BATTERY, "75")

        session.save()
        runCurrent()

        assertThat(session.forms.car.text(CarForm.Field.BATTERY)).isEqualTo("75.0")
    }

    @Test
    fun forgettingSettingsLeavesNoKeyOfAnyPageInTheHandle() = runTest {
        val session = session()
        // the Location page last, as leaving a page forgets its place search
        for (page in SettingsPage.entries.sortedBy { it == SettingsPage.LOCATION }) {
            session.open(page)
            runCurrent()
            val forms = session.forms
            when (page) {
                SettingsPage.SOLAR -> {
                    forms.panels.edit(forms.panels.rowIds.value.single(), PanelsForm.Field.NAME, "east roof")
                    forms.panels.add()
                }
                SettingsPage.LOCATION -> {
                    forms.location.choose(Place("Lisbon", Coordinates(38.7223, -9.1393), ZoneId.of("Europe/Lisbon"),
                        "", "Portugal", ""), "Lisbon, Portugal")
                    forms.location.edit(LocationForm.Field.LATITUDE, "52.1")
                    forms.location.choose(ZoneId.of("Europe/Lisbon"))
                    session.places.edit("Utrecht")
                }
                SettingsPage.CAR_AND_HOUSE -> {
                    forms.car.edit(CarForm.Field.BATTERY, "75")
                    forms.house.edit(HouseForm.Field.BASELOAD, "12")
                }
                SettingsPage.CHARGER -> forms.charger.edit(ChargerForm.Field.MAX_CURRENT, "20")
                SettingsPage.FORECAST -> {
                    forms.forecast.choosePrimary(forecastSolar)
                    forms.forecast.chooseFallback(openMeteo)
                    forms.forecast.edit(openMeteo, "base_url", "https://example.org")
                }
                SettingsPage.AWAY -> forms.away.choose(forms.away.add(), WeeklyAwayForm.Field.START, LocalTime.of(9, 0))
                SettingsPage.PLANNING -> forms.planning.edit(PlanningForm.Field.MARGIN, "50")
            }
            session.back()
            if (page != SettingsPage.LOCATION) {
                session.discard()
            }
        }
        assertThat(handle.keys()).contains("settings.place.text", "location.placeName", "forecast.primary",
            "planning.text.MARGIN")

        SettingsSession.forget(handle)

        assertThat(handle.keys()).isEmpty()
    }

    @Test
    fun leavingAPageStopsItsPlaceSearchAndItsChecks() = runTest {
        val session = session()
        session.open(SettingsPage.LOCATION)
        val places = session.places
        places.edit("Utrecht")
        places.search()
        runCurrent()
        session.back()
        session.open(SettingsPage.FORECAST)
        runCurrent()
        val check = session.primaryCheck
        session.checkConnection(SettingsSession.Role.PRIMARY)
        runCurrent()

        session.back()
        access.searches.single().complete(PlaceResults.Found(listOf()))
        access.checks.single().complete(ConnectionResult(true, 2, "Works"))
        runCurrent()

        assertThat(places.state.value).isEqualTo(PlaceSearch.State.Idle)
        assertThat(check.state.value).isNotInstanceOf(SetUpCheck.State.Works::class.java)
    }

    @Test
    fun inSettingsThePhonesLocationDropsTheStoredPlacesNameAndLeavesTheStoredZone() = runTest {
        val lisbon = ZoneId.of("Europe/Lisbon")
        val named = stored.withSystem(stored.system().withPlace(Coordinates(38.7223, -9.1393), lisbon,
            PlaceName("Lisbon, Portugal")), stored.typical())
        access.settings = StartState.Ready(named)
        val session = SettingsSession(handle, NumberText(Locale.ENGLISH), { amsterdam }, { "en" }, access,
            Saves(access, backgroundScope), phone, backgroundScope, StandardTestDispatcher(testScheduler), named,
            { }) { }
        session.open(SettingsPage.LOCATION)
        phone.finds(38.725, -9.125)

        session.phoneLocation.pressed(permitted = true, rationaleWanted = false)
        runCurrent()
        session.save()
        runCurrent()

        assertThat(storedNow().system().location()).isEqualTo(Coordinates(38.73, -9.13))
        assertThat(storedNow().system().timezone()).isEqualTo(lisbon)
        assertThat(storedNow().system().place()).isEmpty()
    }

    @Test
    fun leavingTheLocationPageStopsFindingThePhonesLocation() = runTest {
        val session = session()
        session.open(SettingsPage.LOCATION)
        val finding = session.phoneLocation
        finding.pressed(permitted = true, rationaleWanted = false)
        runCurrent()

        session.back()
        phone.finds(38.715, -9.135)
        runCurrent()
        session.open(SettingsPage.LOCATION)

        assertThat(finding.state.value).isEqualTo(LocationFinder.State.Idle)
        assertThat(session.forms.location.text(LocationForm.Field.LATITUDE)).isEqualTo("52.0907")
    }
}
