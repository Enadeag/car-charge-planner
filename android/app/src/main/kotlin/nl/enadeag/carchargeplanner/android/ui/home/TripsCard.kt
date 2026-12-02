package nl.enadeag.carchargeplanner.android.ui.home

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.home.Dashboard
import nl.enadeag.carchargeplanner.android.home.TripChoice
import nl.enadeag.carchargeplanner.android.home.TripEntry
import nl.enadeag.carchargeplanner.android.ui.components.AppTextButton
import nl.enadeag.carchargeplanner.android.ui.components.HeldButton
import nl.enadeag.carchargeplanner.android.ui.components.NoneLine
import nl.enadeag.carchargeplanner.android.ui.components.RowFocus
import nl.enadeag.carchargeplanner.android.ui.components.RowLine
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.ListedTrip
import nl.enadeag.carchargeplanner.engine.trip.Trip

/**
 * A trip as the list names it, by the dashboard shown last; before any was shown, as the entry that saved it reads
 * it, in its zone and by the clock at Save; empty when neither is known.
 */
@Composable
internal fun tripWords(shown: Shown): (Trip, TripEntry.Entered?) -> String {
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val twentyFour = DateFormat.is24HourFormat(LocalContext.current)
    return { trip, entered ->
        val dashboard = shown.dashboard
        when {
            dashboard != null ->
                DashboardWords(resources, locale, twentyFour, dashboard.zone).trip(dashboard.describe(trip))
            entered != null -> DashboardWords(resources, locale, twentyFour, entered.zone).trip(entered.trip)
            else -> ""
        }
    }
}

/**
 * @property busy true while a change of the trips runs or waits its turn, so Add, Change and the choices are held
 * @property pending the choice being saved, shown at once in its new state; null while none is
 * @property going the trip whose Remove was pressed, whose neighbour takes the focus once it is out of the list
 * @property restoring the trip an Undo is adding back, whose row takes the focus once it is in the list
 * @property add moves the focus to the Add of the page in view
 */
internal class TripAction(val entry: TripEntry, val busy: Boolean, val pending: TripEntry.Pending?,
    val going: Going<Trip>, val restoring: Restoring<Trip>, val keys: TripKeys, val add: FocusRequester,
    val openers: TripOpeners)

/**
 * The Change of each row on the page in view, by the row's key, so the focus goes back to the Change that opened the
 * entry when it closes; and the trip a Save of that entry handed to the store, while the focus waits on that Change for
 * the store to come out. Drawing reads only [storing].
 */
internal class TripOpeners {
    private val changes = mutableMapOf<Trip, FocusRequester>()

    /** The key of the row whose trip the open entry, or the last one, opened on; null for a new trip. */
    var entryOn: Trip? = null

    /**
     * A trip handed to the store by an entry that opened on a row, until the row shows it, or its trip is no longer on
     * the page, or the store failed; null when none is. The Trips card reads it to look again as it is set.
     */
    var storing by mutableStateOf<Storing?>(null)

    /**
     * @param row the key of the row the entry opened on
     * @param trip the trip handed to the store
     */
    data class Storing(val row: Trip, val trip: Trip)

    fun shown(row: Trip, focus: FocusRequester) {
        changes[row] = focus
    }

    /**
     * @param focus the focus it was noted with, so a later row with the same key stays
     */
    fun gone(row: Trip, focus: FocusRequester) {
        changes.remove(row, focus)
    }

    /**
     * @return false when the row's Change is not on the page in view, so nothing moved
     */
    fun focus(row: Trip): Boolean = changes[row]?.requestFocus() == true
}

/**
 * What each trip's row is keyed by, which drawing reads but a choice pressed writes: a trip by itself, and a trip a
 * choice changed by the key of the trip it was. So the row and the focus on its checkbox stay as a choice saves, also
 * when the store puts the changed trip after another that leaves at the same time, and two trips that differ only in
 * a choice keep a row each. A trip a choice was to make but did not, as its save failed, may come later another way,
 * so a trip takes the key of the one it was only while that one is not listed too, and no two rows share a key. A
 * choice pressed forgets the trips its page no longer lists. The keys are not kept when the home is made again, such
 * as when the phone turns, which is fine, as the focus is lost then anyway.
 */
internal class TripKeys {
    private val before = mutableMapOf<Trip, Trip>()

    /**
     * @param trips the trips the page lists, each once
     * @return the key of each trip's row, in the same order, no two the same
     */
    fun of(trips: List<Trip>): List<Trip> {
        val taken = mutableSetOf<Trip>()
        return trips.map { trip -> before[trip]?.takeIf { it !in trips && taken.add(it) } ?: trip }
    }

    /** A choice is being saved, so the changed trip takes the row of the trip it was. */
    fun changing(key: Trip, changed: Trip, listed: List<Trip>) {
        before.keys.retainAll(listed.toSet())
        before[changed] = key
    }

    /** The key of a listed trip's row. */
    fun keyOf(trip: Trip): Trip = before[trip] ?: trip

    /** The entry saves a change of the trip in a row, so the changed trip takes that row, as a choice's does. */
    fun saving(row: Trip, changed: Trip) {
        before[changed] = row
    }
}

/**
 * The trips the car is away for on this page's day, under the heading "Trips", as the desktop's card: each with its
 * times and distance, its two choices as checkbox rows that save at once, and its Change and Remove; "No trip entered
 * for this day." when there is none. After a Remove the focus goes, once the trip is
 * gone, to the trip before it, or the one after, or the line that says there is none, as in the away list. After a
 * Save of the entry that a Change opened, the focus stays on that Change while its trip is on the page, and goes to Add
 * once it no longer is.
 *
 * @param inView true on the page in view, where a change was made and the focus follows it
 */
@Composable
internal fun TripsCard(dashboard: Dashboard, day: DashboardDay, words: DashboardWords, trips: TripAction,
    inView: Boolean) {
    val focus = remember { RowFocus<Trip>() }
    val listed = dashboard.tripsOn(day)
    val rows = listed.map { it.trip() }
    val storing = trips.openers.storing
    LaunchedEffect(rows, storing) {
        // only the page in view: the change was made on it, and a page beside it has its own rows
        if (!inView) {
            return@LaunchedEffect
        }
        if (storing != null) {
            when {
                storing.trip in rows -> trips.openers.storing = null
                storing.row !in trips.keys.of(rows) -> {
                    trips.openers.storing = null
                    trips.add.requestFocus()
                }
            }
        }
        val pressed = trips.going.row
        if (pressed != null && pressed !in rows) {
            focus.removing(trips.going.rows.filter { it == pressed || it in rows }, pressed)
            trips.going.row = null
        }
        val back = trips.restoring.row
        if (back != null && back in rows) {
            focus.next = back
            trips.restoring.row = null
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.trips_heading), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                // as the away list's Add: it may take the focus also in touch mode, so the focus comes back to it
                val opener = if (inView) Modifier.focusProperties { canFocus = true }.focusRequester(trips.add)
                    else Modifier
                HeldButton(busy = trips.busy, onClick = { trips.entry.add(day.name().date(), dashboard.zone) },
                    modifier = opener) {
                    Text(stringResource(R.string.trip_add))
                }
            }
            if (listed.isEmpty()) {
                NoneLine(stringResource(R.string.trips_none), focus)
            }
            listed.zip(trips.keys.of(rows)).forEach { (trip, row) ->
                key(row) {
                    TripRow(trip, row, words, trips, focus, rows, dashboard.zone, inView)
                }
            }
        }
    }
}

/**
 * One trip of the Trips card: its line, its two choices, its Change, which opens the entry on it, and its Remove,
 * side by side at the end while they fit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TripRow(listed: ListedTrip, key: Trip, words: DashboardWords, trips: TripAction,
    focus: RowFocus<Trip>, rows: List<Trip>, zone: ZoneId, inView: Boolean) {
    val trip = listed.trip()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RowLine(words.trip(listed), focus, trip)
        TripChoice.entries.forEach { choice ->
            val pending = trips.pending?.takeIf { it.trip == trip && it.choice == choice }
            ChoiceRow(stringResource(when (choice) {
                TripChoice.NOT_WITH_THIS_CAR -> R.string.trip_not_with_this_car
                TripChoice.CAN_CHARGE -> R.string.trip_can_charge
            }), pending?.on ?: choice.of(trip), trips.busy) {
                trips.keys.changing(key, choice.put(trip, it), rows)
                trips.entry.choose(trip, choice, it)
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            // on the page in view it may take the focus also in touch mode, so the focus comes back to it when the
            // entry closes
            val opener = remember { FocusRequester() }
            if (inView) {
                DisposableEffect(key, opener) {
                    trips.openers.shown(key, opener)
                    onDispose { trips.openers.gone(key, opener) }
                }
            }
            val reachable = if (inView) Modifier.focusProperties { canFocus = true }.focusRequester(opener)
                else Modifier
            HeldButton(busy = trips.busy, onClick = { trips.entry.change(trip, zone) }, modifier = reachable) {
                Text(stringResource(R.string.trip_change))
            }
            AppTextButton(onClick = {
                if (trips.entry.remove(trip)) {
                    trips.going.row = trip
                    trips.going.rows = rows
                }
            }) {
                Text(stringResource(R.string.trip_remove))
            }
        }
    }
}

/**
 * A choice as Material's checkbox in a row that toggles as a whole, at least 48 dp high, its words wrapping. While a
 * change runs it looks off and ignores a press, as [HeldButton] does, so it keeps the focus.
 */
@Composable
private fun ChoiceRow(label: String, checked: Boolean, busy: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(value = checked, role = Role.Checkbox, onValueChange = { if (!busy) onChange(it) }),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = !busy)
        val colour = LocalContentColor.current
        Text(label, modifier = Modifier.padding(start = 16.dp),
            color = if (busy) colour.copy(alpha = DISABLED_ALPHA) else colour)
    }
}

/** Material's alpha for a disabled control's content, as its [Checkbox] draws when it is off. */
private const val DISABLED_ALPHA = 0.38f
