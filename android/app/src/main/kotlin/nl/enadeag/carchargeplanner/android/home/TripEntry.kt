package nl.enadeag.carchargeplanner.android.home

import androidx.lifecycle.SavedStateHandle
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.store.EngineAccess
import nl.enadeag.carchargeplanner.android.store.TripSave
import nl.enadeag.carchargeplanner.engine.dashboard.ListedTrip
import nl.enadeag.carchargeplanner.engine.trip.Trip

/**
 * The dashboard's changes to the trips: the entry of a new trip (Add) or of a change to one (Change), a trip's two
 * choices, "Not with this car" and "I can charge at the destination", each saved at once as the owner changes it, and
 * Remove of a trip with Undo, as the one-off away periods' ([AwayEntry]). A choice shows its new state at once while
 * it is saved; one whose save failed springs back and says so once with the engine's words; one saved says nothing, as
 * the choice shows it. Remove acts at once and says so once, with the trip, so Undo can add it back; a Remove or an
 * Undo that failed says so once with the engine's words. The changes run one at a time, in the order they came (see
 * [ChangeQueue]): a Save, a Remove or an Undo that comes while another runs waits its turn; Add, Change and a choice do
 * nothing then, as the screen holds them.
 *
 * The entry works as the desktop's, in the home's time zone: a new trip opens on the page's day, from 08:00 to 18:00,
 * with no distance and "I can charge at the destination" off; a change opens on the trip as it is, its times to the
 * minute, its distance in whole km and "Not with this car" carried along unseen. The days offered run from the home's
 * today, by the clock when the entry opens, to 20 days after it, widened to the days the entry opened on. A time the
 * clocks skip counts as the time after the gap, one they repeat as its first. Save checks, in the desktop's order,
 * that the departure is not before a trip's earliest moment, shown at the return as a trip that is over, that the
 * return is after the departure, that it has not passed by the clock at Save and is at most a trip's longest after the
 * departure, that the distance is a whole number of km more than 0 and at most a trip's longest, read as Settings
 * reads a whole number, and that the return is before a trip's latest moment; it shows the first problem only,
 * which goes at the next change.
 * A distance left as it first showed keeps the trip's own, so a change does not round it. Save that takes the trip
 * closes the entry at once; a store that worked then says so once and hands the stored trips on, and one that failed
 * keeps what was entered, with why, until Edit opens the entry on it again (see [EntryFlow]). Back, or Close, asks
 * before it throws a change away and closes at once when nothing differs from how the entry opened. What is entered,
 * how the entry opened and the question survive turning the phone and the system ending the app in the
 * [SavedStateHandle], and are forgotten when it closes, or when they can no longer be read; the problem shown, what a
 * change came to and a failed store are not kept there.
 * Called from the main thread.
 *
 * @param handle the screen's saved state
 * @param numbers reads the distance typed, and writes a trip's distance as the entry first shows it
 * @param access stores the changes
 * @param scope where the changes run, the home's
 * @param clock tells the home's today when the entry opens, and the time at Save, by which a trip must not be over
 * @param changed gets the stored trips after each change that worked, so the dashboard shows them and plans again
 */
class TripEntry(private val handle: SavedStateHandle, private val numbers: NumberText,
    private val access: EngineAccess, scope: CoroutineScope, private val clock: Clock,
    private val changed: (List<Trip>) -> Unit) {

    /**
     * A choice being saved, which the row shows at once in its new state.
     *
     * @property trip the trip as the dashboard listed it, before the change
     * @property choice the choice
     * @property on its new state
     */
    data class Pending(val trip: Trip, val choice: TripChoice, val on: Boolean)

    /** Where the owner fixes a problem. */
    enum class Field {
        /** The return's day and time. */
        RETURN,

        /** The distance there and back. */
        DISTANCE,
    }

    /**
     * A trip as the entry that saved it reads it, in the entry's zone and by the clock at Save.
     *
     * @property zone the home's time zone, in which the trip is told
     * @property trip the trip with its days, as the engine lists it, named from the day of Save; before any plan was
     *     shown there is no day the plan was made to name them from
     */
    data class Entered(val zone: ZoneId, val trip: ListedTrip)

    /** What a change came to, for the screen to say once. */
    sealed interface Notice {

        /**
         * A trip was saved by the entry, or a removed one added back by Undo.
         *
         * @property trip the trip
         * @property entered how the entry that saved it reads the trip, for a screen that has shown no plan yet to
         *     name it by; null for an Undo, which follows a plan that was shown
         */
        data class Saved(val trip: Trip, val entered: Entered? = null) : Notice

        /**
         * A trip was removed; Undo adds it back.
         *
         * @property trip the trip
         */
        data class Removed(val trip: Trip) : Notice

        /**
         * Remove failed, so the trip stays.
         *
         * @property detail the system's or the engine's words, in English
         */
        data class NotRemoved(val detail: String) : Notice

        /**
         * A choice or an Undo failed, so the trip stays as it was, or removed.
         *
         * @property detail the system's or the engine's words, in English
         */
        data class NotSaved(val detail: String) : Notice
    }

    companion object {
        /**
         * Forgets everything the entry kept in the handle, as the home it belongs to ends.
         *
         * @param handle the screen's saved state
         */
        fun forget(handle: SavedStateHandle) = TripDraftKept.forget(handle)
    }

    private val changes = ChangeQueue<Notice>(scope)
    private val kept = TripDraftKept(handle)
    private val pendingNow = MutableStateFlow<Pending?>(null)
    private val draftNow = MutableStateFlow(kept.kept())
    private val problemNow = MutableStateFlow<TripDraft.Problem?>(null)
    private val flow = EntryFlow<TripDraft>(handle, TripDraftKept.DISCARD, changes, { draftNow.value != null },
        { draftNow.value?.edited == true }, ::closed, ::reopen)
    private val going = mutableSetOf<Trip>()
    private var stored: List<Trip>? = null

    /**
     * True while a change runs or waits its turn: a choice, a Remove, an Undo or the entry's store; Add, Change and
     * the choices are held then.
     */
    val busy: StateFlow<Boolean> = changes.busy

    /** The choice being saved; null while none is. */
    val pending: StateFlow<Pending?> = pendingNow.asStateFlow()

    /** What the last change came to, until the screen said so, as [noticeShown] tells; null when nothing is to say. */
    val notice: StateFlow<Notice?> = changes.notice

    /** What the open entry holds; null while it is closed. */
    val draft: StateFlow<TripDraft?> = draftNow.asStateFlow()

    /** Why Save refused what was entered, until something is changed; null when nothing is wrong. */
    val problem: StateFlow<TripDraft.Problem?> = problemNow.asStateFlow()

    /** How many times Save refused what was entered, so the screen moves the focus to the problem each time. */
    val refusals: StateFlow<Int> = flow.refusals

    /** True while Back asks whether to throw what was entered away. */
    val discardAsked: StateFlow<Boolean> = flow.discardAsked

    /** The last store of the entry that failed, with what was entered, until Edit or Close; null when there is none. */
    val failed: StateFlow<EntryFlow.Failed<TripDraft>?> = flow.failed

    /** Why the store failed of what the entry holds, after Edit opened it on that; null otherwise. */
    val reason: StateFlow<String?> = flow.reason

    /**
     * Opens the entry of a new trip on a day, with the fields of [TripDraft.Fields.new]. One already open stays as it
     * is, and while a change runs it does nothing.
     *
     * @param day the page's day, on which the trip leaves and returns
     * @param zone the home's time zone, in which the days and times are read
     */
    fun add(day: LocalDate, zone: ZoneId) {
        open(TripDraft.Mode.ADD, zone, TripDraft.Fields.new(day), null)
    }

    /**
     * Opens the entry on a stored trip, to change it: its days and times in the home's time zone, to the minute, its
     * distance in whole km and its choices as stored. One already open stays as it is, and while a change runs it
     * does nothing.
     *
     * @param trip the trip as the dashboard lists it
     * @param zone the home's time zone, in which the days and times are read
     */
    fun change(trip: Trip, zone: ZoneId) {
        open(TripDraft.Mode.CHANGE, zone, TripDraft.Fields.of(trip, zone, numbers.write(trip.distanceKm(), 0)), trip)
    }

    /**
     * Puts the day the car leaves; the problem shown goes.
     *
     * @param day the day, one of [TripDraft.days]
     */
    fun departureDay(day: LocalDate) = edit { it.copy(departureDay = day) }

    /**
     * Puts the time the car leaves; the problem shown goes.
     *
     * @param time the time, of which the hours and minutes count
     */
    fun departureTime(time: LocalTime) = edit { it.copy(departureTime = time.truncatedTo(ChronoUnit.MINUTES)) }

    /**
     * Puts the day the car is back; the problem shown goes. The entry never moves it itself.
     *
     * @param day the day, one of [TripDraft.days]
     */
    fun returnDay(day: LocalDate) = edit { it.copy(returnDay = day) }

    /**
     * Puts the time the car is back; the problem shown goes.
     *
     * @param time the time, of which the hours and minutes count
     */
    fun returnTime(time: LocalTime) = edit { it.copy(returnTime = time.truncatedTo(ChronoUnit.MINUTES)) }

    /**
     * Puts the distance typed; the problem shown goes.
     *
     * @param text what the field holds, of which the first [TripDraft.Fields.DISTANCE_LENGTH] characters are kept
     */
    fun distance(text: String) = edit { it.copy(distance = text.take(TripDraft.Fields.DISTANCE_LENGTH)) }

    /**
     * Puts whether the owner can charge the car where the trip goes; the problem shown goes.
     *
     * @param on whether it is ticked
     */
    fun canCharge(on: Boolean) = edit { it.copy(canCharge = on) }

    /**
     * Saves the trip entered, a new one or the change, or shows why it cannot be saved: a trip Save takes closes the
     * entry at once and is stored after the changes of the trips before it.
     *
     * @return the trip handed to the store, so the screen keeps the row of the trip changed for it; null when Save
     *     refused what was entered, or the entry is closed
     */
    fun save(): Trip? {
        val draft = draftNow.value ?: return null
        val opened = draft.opened
        // the trip changed is the row's own change until its store ended, so its Remove waits for nothing
        opened?.let(going::add)
        val saved = flow.save(draft, { checked(draft) }) { trip ->
            try {
                when (val outcome = if (opened == null) access.addTrip(trip) else access.changeTrip(opened, trip)) {
                    is TripSave.Saved -> {
                        changes.say(Notice.Saved(trip, Entered(draft.zone, ListedTrip.of(trip, draft.zone,
                            clock.instant().atZone(draft.zone).toLocalDate()))))
                        stored(outcome.trips)
                        null
                    }
                    is TripSave.Failed -> outcome.detail
                }
            } finally {
                opened?.let(going::remove)
            }
        }
        if (saved == null) {
            opened?.let(going::remove)
        }
        return saved
    }

    /** Back, or the entry's Close: with something changed, asks whether to throw it away; without, closes. */
    fun back() = flow.back()

    /** Throws what was entered away and closes, as the owner chose Discard. */
    fun discard() = flow.discard()

    /** Stays in the entry with what was entered, as the owner chose Keep editing. */
    fun keepEditing() = flow.keepEditing()

    /**
     * Puts one of a trip's choices on or off and saves it at once. While a change runs it does nothing.
     *
     * @param trip the trip as the dashboard lists it
     * @param choice the choice
     * @param on its new state
     */
    fun choose(trip: Trip, choice: TripChoice, on: Boolean) {
        if (changes.busy.value) {
            return
        }
        pendingNow.value = Pending(trip, choice, on)
        run({ access.changeTrip(trip, choice.put(trip, on)) }, null, Notice::NotSaved)
    }

    /**
     * Edit on the notice of a failed store: opens the entry on what was entered, with why the store failed. While
     * the entry is open, or a change of the trips runs, it does nothing and the failed store stays. A failed Change
     * whose trip is no longer among the stored trips, as a later change of the trips that worked left them, opens as
     * a new trip (Add), so its Save adds it in plain view instead of a Change that would add it unseen beside the
     * trip's new version, or bring a removed trip back.
     *
     * @return true when the entry opened
     */
    fun editFailed(): Boolean = flow.edit()

    /** Close on the notice of a failed store: forgets what was entered. */
    fun closeFailed() = flow.closeFailed()

    /**
     * Removes a trip, in its turn. While a change of that trip of its own waits or runs, its Remove pressed before or
     * the store of its Change, it does nothing: it is the same row's change, not a new one.
     *
     * @param trip the trip as the dashboard lists it
     * @return true when the Remove was taken; false when a change of the trip's own waits or runs already
     */
    fun remove(trip: Trip): Boolean {
        if (!going.add(trip)) {
            return false
        }
        run({ access.removeTrip(trip) }, Notice.Removed(trip), Notice::NotRemoved) { going.remove(trip) }
        return true
    }

    /**
     * Adds a removed trip back, as Undo does, in its turn.
     *
     * @param trip the trip that was removed
     */
    fun undo(trip: Trip) = run({ access.addTrip(trip) }, Notice.Saved(trip), Notice::NotSaved)

    /** The screen said what the last change came to, so it is not said again after turning; the next change runs. */
    fun noticeShown() = changes.noticeShown()

    private fun run(store: suspend () -> TripSave, saved: Notice?, failed: (String) -> Notice,
        done: () -> Unit = {}) {
        changes.run({
            when (val outcome = store()) {
                is TripSave.Saved -> {
                    saved?.let { changes.say(it) }
                    stored(outcome.trips)
                }
                is TripSave.Failed -> changes.say(failed(outcome.detail))
            }
        }, done = {
            pendingNow.value = null
            done()
        })
    }

    /** Notes the stored trips after a change that worked and hands them on. */
    private fun stored(trips: List<Trip>) {
        stored = trips
        changed(trips)
    }

    /**
     * Opens the entry on what a failed store kept: a Change whose trip is no longer stored as a new trip. Before any
     * change of the trips worked the trip is stored still, as only these changes change the trips and a failed one
     * leaves them as they were.
     */
    private fun reopen(draft: TripDraft): Boolean {
        val gone = draft.opened?.let { opened -> stored?.let { opened !in it } } == true
        val added = draft.copy(mode = TripDraft.Mode.ADD, first = TripDraft.Fields.new(draft.first.departureDay),
            opened = null)
        return open(if (gone) added else draft)
    }

    private fun open(mode: TripDraft.Mode, zone: ZoneId, first: TripDraft.Fields, trip: Trip?) {
        open(TripDraft(mode, zone, clock.instant().atZone(zone).toLocalDate(), first, trip, first))
    }

    /** Opens the entry on a draft, unless one is open or a change runs; true when it opened. */
    private fun open(draft: TripDraft): Boolean {
        if (draftNow.value != null || changes.busy.value) {
            return false
        }
        kept.opened(draft)
        draftNow.value = draft
        return true
    }

    /** The trip entered; null when Save refuses it, its problem then shown. */
    private fun checked(draft: TripDraft): Trip? = when (val checked = draft.check(clock.instant(), numbers)) {
        is TripDraft.Checked.Refused -> {
            problemNow.value = checked.problem
            null
        }
        is TripDraft.Checked.Valid -> checked.trip
    }

    private fun edit(change: (TripDraft.Fields) -> TripDraft.Fields) {
        val draft = draftNow.value ?: return
        problemNow.value = null
        val fields = change(draft.fields)
        kept.put(fields)
        draftNow.value = draft.copy(fields = fields)
    }

    private fun closed() {
        forget(handle)
        problemNow.value = null
        draftNow.value = null
    }
}
