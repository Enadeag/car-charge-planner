package nl.enadeag.carchargeplanner.android.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.home.AwayEntry
import nl.enadeag.carchargeplanner.android.home.BatteryEntry
import nl.enadeag.carchargeplanner.android.home.Dashboard
import nl.enadeag.carchargeplanner.android.home.HomeNotice
import nl.enadeag.carchargeplanner.android.home.HomeOutlook
import nl.enadeag.carchargeplanner.android.home.NotificationCard
import nl.enadeag.carchargeplanner.android.store.SaveOutcome
import nl.enadeag.carchargeplanner.android.ui.LocalSourceColours
import nl.enadeag.carchargeplanner.android.ui.SourceColours
import nl.enadeag.carchargeplanner.android.ui.components.AppButton
import nl.enadeag.carchargeplanner.android.ui.components.AppOutlinedButton
import nl.enadeag.carchargeplanner.android.ui.components.BarIconButton
import nl.enadeag.carchargeplanner.android.ui.components.BarScaffold
import nl.enadeag.carchargeplanner.android.ui.components.EnglishDetails
import nl.enadeag.carchargeplanner.android.ui.components.makeRoom
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource
import nl.enadeag.carchargeplanner.engine.dashboard.Footer
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView

/**
 * The home after set-up: the dashboard. A tab per day of the plan, Today first, over a pager that swipes between them,
 * each day with its charge windows and figures; today's also with the grid advice; every day with its solar chart,
 * its battery bar, the coming one-off away periods and the forecast's footer. Refresh and Settings are the top app
 * bar's actions, and a pull asks for the plan too; coming back to the app asks again when the plan is old. The times
 * are in the home's time zone, named when it is not the phone's, on the phone's 12- or 24-hour clock. A Settings save
 * that no screen showed yet shows here until the owner closes it. Today's battery card opens the
 * entry of the level the car shows; a level saved there says so in a snackbar, and when the entry closes the focus
 * goes back to the button that opened it. Each day's "Car away" list has Add, which opens the entry of a one-off away
 * period on that day, and a Remove per period, which acts at once; a change says so in a snackbar, Remove's with Undo,
 * and the list shows the stored periods at once while the plan is made again. Save closes an entry at once; a store
 * that failed says so in a snackbar with Edit, which opens the entry again on what was entered, and which stays until
 * Edit or Close, the other notices waiting behind it. A provider that refused its API key gets a warning in the stale
 * warning's place, also without a plan. While notifications are not allowed, a card asks for them, after the warnings
 * and before the day; it is looked at again each time the owner comes back to the app.
 *
 * @param phoneZone the phone's time zone as it is now, read each time the plan is shown
 */
@Composable
internal fun HomeScreen(outlook: HomeOutlook, notice: HomeNotice, battery: BatteryEntry, away: AwayEntry,
    phoneZone: () -> ZoneId, card: NotificationCard, onSettings: () -> Unit) {
    val state by outlook.state.collectAsStateWithLifecycle()
    val refreshing by outlook.refreshing.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        outlook.returned()
        card.recheck()
    }
    val update = remember { FocusRequester() }
    val snackbars = remember { SnackbarHostState() }
    // the button is on today's page, which may be out of view; the focus then stays where the window gives it
    BatteryOutcome(battery, snackbars) { update.requestFocus() }
    FailedStore(battery.failed, stringResource(R.string.battery_not_saved), snackbars, battery::editFailed,
        battery::closeFailed)
    val add = remember { FocusRequester() }
    val shown = remember { Shown() }
    val planned = (state as? HomeOutlook.State.Planned)?.dashboard
    SideEffect { planned?.let { shown.dashboard = it } }
    val going = remember { Going<OneOffAwayPeriod>() }
    val restoring = remember { Restoring<OneOffAwayPeriod>() }
    val awayNamed = awayWords(shown)
    val resources = LocalResources.current
    ChangeOutcome(away.notice, away::noticeShown, snackbars, going, restoring, { notice ->
        when (notice) {
            is AwayEntry.Notice.Saved ->
                Said.Saved(resources.getString(R.string.one_off_saved, awayNamed(notice.period, notice.entered)))
            is AwayEntry.Notice.Removed ->
                Said.Removed(resources.getString(R.string.one_off_removed, awayNamed(notice.period, null)),
                    notice.period)
            is AwayEntry.Notice.NotRemoved ->
                Said.NotRemoved(resources.getString(R.string.one_off_not_removed), notice.detail)
            is AwayEntry.Notice.NotSaved ->
                Said.NotSaved(resources.getString(R.string.one_off_not_saved), notice.detail)
        }
    }, away::undo)
    val awayDraft by away.draft.collectAsStateWithLifecycle()
    AfterClose(awayDraft != null) { add.requestFocus() }
    FailedStore(away.failed, stringResource(R.string.one_off_not_saved), snackbars, away::editFailed,
        away::closeFailed)
    val busy by away.busy.collectAsStateWithLifecycle()
    BarScaffold(stringResource(R.string.app_name), onUp = null, snackbars = snackbars, actions = {
        BarIconButton(Icons.Filled.Refresh, stringResource(R.string.home_refresh),
            enabled = state != HomeOutlook.State.Asking && !refreshing) { outlook.refresh() }
        BarIconButton(Icons.Filled.Settings, stringResource(R.string.home_settings), onClick = onSettings)
    }) {
        val askCard: @Composable () -> Unit = { NotificationsCard(card) }
        when (val now = state) {
            is HomeOutlook.State.Planned -> Days(now.dashboard, refreshing, phoneZone(), outlook::refresh,
                BatteryAction(battery::open, update), AwayAction(away, add, busy, going, restoring), askCard) {
                Notice(notice)
            }
            else -> Refreshable(refreshing, outlook::refresh) {
                Notice(notice)
                KeyRefused(keyRefusedBy(now))
                askCard()
                NoPlan(now, outlook::refresh)
            }
        }
    }
    BatteryEntryDialog(battery)
    AwayEntryDialog(away)
}

/**
 * The plan's dashboard shown last, which drawing never reads: a change's snackbar names its period by it.
 *
 * @property dashboard the dashboard; null until a plan was shown
 */
internal class Shown(var dashboard: Dashboard? = null)

/**
 * What the battery entry's save came to, beside the entry itself: a level saved says so in a snackbar, once, also
 * after turning the phone; and when the entry closes, however it does, the focus moves on.
 *
 * @param closed moves the focus once the entry closed
 */
@Composable
private fun BatteryOutcome(battery: BatteryEntry, snackbars: SnackbarHostState, closed: () -> Unit) {
    val saved = stringResource(R.string.battery_saved)
    LaunchedEffect(battery) {
        battery.notice.collect { now ->
            if (now != null) {
                battery.noticeShown()
                snackbars.makeRoom()
                launch { snackbars.showSnackbar(saved) }
            }
        }
    }
    val open by battery.open.collectAsStateWithLifecycle()
    AfterClose(open, closed)
}

/** Calls [closed] once an entry dialog that was open is gone, however it closed. */
@Composable
private fun AfterClose(open: Boolean, closed: () -> Unit) {
    val seen = remember { Seen(open) }
    LaunchedEffect(open) {
        if (seen.open && !open) {
            // the dialog's window gives the focus back once it is gone, which this waits for
            withFrameNanos { }
            closed()
        }
        seen.open = open
    }
}

/** Whether an entry dialog was open when last looked at, which drawing never reads. */
private class Seen(var open: Boolean)

/** A tab per day over a pager, kept in step: a tab's click moves the pager, a swipe moves the tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnScope.Days(dashboard: Dashboard, refreshing: Boolean, phoneZone: ZoneId, refresh: () -> Unit,
    battery: BatteryAction, away: AwayAction, card: @Composable () -> Unit,
    notice: @Composable () -> Unit) {
    val words = dashboardWords(dashboard.zone)
    val days = dashboard.days
    val pager = rememberPagerState { days.size }
    val scope = rememberCoroutineScope()
    val selected = pager.currentPage.coerceIn(0, days.lastIndex)
    PrimaryScrollableTabRow(selectedTabIndex = selected) {
        days.forEachIndexed { index, day ->
            Tab(selected = index == selected, onClick = { scope.launch { pager.animateScrollToPage(index) } },
                text = { Text(words.tab(day)) })
        }
    }
    PullToRefreshBox(refreshing, refresh, Modifier.weight(1f).fillMaxWidth()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { index ->
            val day = days[index]
            Page {
                // once, on the day in view: a pager may draw its neighbours too, and the notice has one Close
                if (index == selected) {
                    notice()
                }
                // as the notice: once, on the day in view
                if (index == selected && dashboard.footer.stale()) {
                    // the engine's words, in English; unknown when another process failed to refresh
                    val why = dashboard.footer.staleReason().orElse(null)
                        ?.let { stringResource(R.string.details_in_english, it) }
                    Warning(listOfNotNull(stringResource(R.string.stale_warning,
                        words.time(dashboard.footer.fetchedAt())), why))
                }
                if (index == selected) {
                    KeyRefused(dashboard.keyRefusedBy)
                }
                if (index == selected) {
                    card()
                }
                if (dashboard.zone != phoneZone) {
                    Text(stringResource(R.string.home_zone, dashboard.zone.id))
                }
                DayCard(day, words)
                dashboard.adviceOn(day)?.let { GridAdviceCard(it, dashboard.levels, day.name().date(), words) }
                SolarCard(day, words)
                BatteryCard(day, dashboard.levels, words, battery.takeIf { day.name() is DayName.Today })
                AwayList(dashboard, day, words, away, inView = index == selected)
                FooterLine(dashboard.footer, words)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnScope.Refreshable(refreshing: Boolean, refresh: () -> Unit,
    content: @Composable ColumnScope.() -> Unit) {
    PullToRefreshBox(refreshing, refresh, Modifier.weight(1f).fillMaxWidth()) {
        Page(content)
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

/** The home while the first plan is made, or why there is none, with Try again. */
@Composable
private fun NoPlan(state: HomeOutlook.State, tryAgain: () -> Unit) {
    when (state) {
        HomeOutlook.State.Asking -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.home_asking), modifier = Modifier.padding(start = 8.dp))
        }
        is HomeOutlook.State.NoForecast -> NoForecast(tryAgain) {
            Text(stringResource(R.string.no_forecast_why))
            EnglishDetails(state.reason)
        }
        is HomeOutlook.State.NoDays -> {
            NoForecast(tryAgain) { Text(stringResource(R.string.no_forecast_no_days)) }
            FooterLine(state.footer, dashboardWords(state.zone))
        }
        is HomeOutlook.State.Planned -> Unit
    }
}

/** A card that says there is no forecast, why, and Try again. */
@Composable
private fun NoForecast(tryAgain: () -> Unit, why: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.no_forecast), style = MaterialTheme.typography.titleLarge)
            why()
            AppButton(onClick = tryAgain) { Text(stringResource(R.string.action_try_again)) }
        }
    }
}

/**
 * A day's card: its name and what it holds, the main charge window and what to set for it, the figures by source,
 * and its note.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayCard(day: DashboardDay, words: DashboardWords) {
    val sources = LocalSourceColours.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(words.title(day.name()), style = MaterialTheme.typography.titleLarge)
            Text(words.heading(day), style = MaterialTheme.typography.titleMedium)
            day.main().orElse(null)?.window()?.let { window ->
                Text(words.span(window), style = MaterialTheme.typography.headlineMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.day_set, window.amps(), words.decimal(window.powerKw())))
                    Text(stringResource(R.string.day_energy, words.decimal(window.energyKwh())))
                }
            }
            val figures = SourceFigure.of(day)
            if (figures.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    figures.forEach {
                        SourceChip(words.figure(it), sources.of(it))
                    }
                }
            }
            val note = words.note(day)
            if (note.isNotEmpty()) {
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Grid advice, on today's tab: how much, when, why and what to set. */
@Composable
private fun GridAdviceCard(advice: GridAdviceView, levels: ChargeLevels, today: LocalDate, words: DashboardWords) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceChip(stringResource(R.string.advice_label), LocalSourceColours.current.of(EnergySource.GRID))
            Text(words.adviceTitle(advice), style = MaterialTheme.typography.titleMedium)
            Text(words.adviceDetail(advice, levels, today), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The forecast's credit, which stays in the provider's English, its source and freshness. */
@Composable
private fun FooterLine(footer: Footer, words: DashboardWords) {
    Text(words.footer(footer), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A figure about an energy source in its fixed colours, which are never its only sign: the text names the source. */
@Composable
private fun SourceChip(text: String, colours: SourceColours.Pair, modifier: Modifier = Modifier) {
    Text(text, color = colours.text, style = MaterialTheme.typography.labelLarge,
        modifier = modifier.background(colours.container, MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp))
}

/**
 * What a Settings save came to, when no screen showed it, with Close beside it as a button of its own.
 */
@Composable
private fun Notice(notice: HomeNotice) {
    val shown by notice.notice.collectAsStateWithLifecycle()
    val outcome = shown ?: return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (outcome) {
            SaveOutcome.Saved -> Text(stringResource(R.string.settings_saved))
            SaveOutcome.KeysNotSaved -> Text(stringResource(R.string.settings_keys_not_saved),
                color = MaterialTheme.colorScheme.error)
            is SaveOutcome.Failed -> {
                Text(stringResource(R.string.settings_save_failed), color = MaterialTheme.colorScheme.error)
                EnglishDetails(outcome.detail)
            }
            is SaveOutcome.SettingsUnusable -> Unit
        }
        AppOutlinedButton(onClick = { notice.close() }) {
            Text(stringResource(R.string.action_close))
        }
    }
}
