package nl.enadeag.carchargeplanner.android.home

import androidx.lifecycle.SavedStateHandle
import java.time.Clock
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.enadeag.carchargeplanner.android.form.FieldProblem
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.form.forget
import nl.enadeag.carchargeplanner.android.form.readKept
import nl.enadeag.carchargeplanner.android.store.AwaySave
import nl.enadeag.carchargeplanner.android.store.EngineAccess
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayEntryRules
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayEntryRules.FIRST_END
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayEntryRules.FIRST_START
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayProblem
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway

/**
 * The dashboard's changes to the one-off away periods: the entry of one on a day of the plan, all day or part
 * of it, with an optional distance there and back in whole km, and Remove of a coming one with Undo; a period is
 * changed by removing it and adding it again. The entry opens on all day, with the times ready at 09:00 and 17:00 and
 * no distance; Save refuses, as the desktop does, an end that is not after the start, a period that has passed by the
 * clock at Save, and a distance that is not a whole number above 0 and at most the engine's longest, and nothing is
 * saved then; an empty distance is none. The times are read in the home's time zone, not the phone's. Save that takes the
 * period closes the entry at once; a store that worked then says so once and hands the stored periods on, and one that
 * failed keeps what was entered, with why, until Edit opens the entry on it again (see [EntryFlow]). Remove acts at
 * once and says so once, with the period, so Undo can add it back; a Remove or an Undo that failed says so once with
 * the engine's words. The changes run one at a time, in the order they came (see [ChangeQueue]): a Save, a Remove or
 * an Undo that comes while another runs waits its turn; Add does nothing then, as the screen holds it. Back, or a tap
 * beside the entry, asks before it throws changed times or choice away; Cancel throws them away at once. Whether it is
 * open, its day and zone, what was entered and the question survive turning the phone and the system ending the app in
 * the [SavedStateHandle], and are forgotten when it closes, or when they can no longer be read, such as a time zone
 * that an update removed; what a change came to, the problem shown and a failed store are not kept there.
 * Called from the main thread.
 *
 * @param handle the screen's saved state
 * @param access stores the changes
 * @param scope where the changes run, the home's
 * @param clock tells the time at Save, by which a period must not have ended
 * @param changed gets the stored periods after each change that worked, so the dashboard shows them and plans again
 */
class AwayEntry(private val handle: SavedStateHandle, private val access: EngineAccess,
    scope: CoroutineScope, private val clock: Clock,
    private val changed: (List<OneOffAwayPeriod>) -> Unit) {

    /** Whether the car is away the whole day or part of it. */
    enum class Kind {
        /** From the day's midnight to the next, so 23 or 25 hours on a day the clocks change. */
        ALL_DAY,

        /** From a start time to an end time on the day. */
        PART_OF_DAY,
    }

    /**
     * What the open entry holds.
     *
     * @property day the day of the plan the car is away
     * @property zone the home's time zone, in which the times are read
     * @property kind all day or part of it
     * @property start the time it leaves, for part of the day
     * @property end the time it is back, for part of the day
     * @property distance the distance there and back in km as typed; empty for none
     */
    data class Draft(val day: LocalDate, val zone: ZoneId, val kind: Kind, val start: LocalTime, val end: LocalTime,
        val distance: String = "") {

        /** True when the owner changed something since the entry opened, so Back asks before throwing it away. */
        val edited: Boolean
            get() = kind != Kind.ALL_DAY || start != FIRST_START || end != FIRST_END || distance.isNotEmpty()

        /**
         * The period entered, or why it cannot be saved, by the engine's entry rules.
         *
         * @param now the time of Save
         * @return the period, or the problem
         */
        fun check(now: Instant): OneOffAwayEntryRules.Checked = when (kind) {
            Kind.ALL_DAY -> OneOffAwayEntryRules.allDay(day, now, zone)
            Kind.PART_OF_DAY -> OneOffAwayEntryRules.partOfDay(day, start, end, now, zone)
        }
    }

    /**
     * A period as the entry that saved it reads it, in the entry's zone and by the clock at Save.
     *
     * @property zone the home's time zone, in which the period is told
     * @property away the period by kind, as the engine describes it, its days named from the day of Save; before any
     *     plan was shown there is no day the plan was made to name them from
     */
    data class Entered(val zone: ZoneId, val away: ComingAway)

    /** What a change came to, for the screen to say once. */
    sealed interface Notice {

        /**
         * A period was added, by Save or by Undo.
         *
         * @property period the period
         * @property entered how the entry that saved it reads the period, for a screen that has shown no plan yet to
         *     name it by; null for an Undo, which follows a plan that was shown
         */
        data class Saved(val period: OneOffAwayPeriod, val entered: Entered? = null) : Notice

        /**
         * A period was removed; Undo adds it back.
         *
         * @property period the period
         */
        data class Removed(val period: OneOffAwayPeriod) : Notice

        /**
         * Remove failed, so the period stays.
         *
         * @property detail the system's or the engine's words, in English
         */
        data class NotRemoved(val detail: String) : Notice

        /**
         * Undo failed, so the period stays removed.
         *
         * @property detail the system's or the engine's words, in English
         */
        data class NotSaved(val detail: String) : Notice
    }

    companion object {
        private const val PREFIX = "oneOffAway"
        private const val DAY = "$PREFIX.day"
        private const val ZONE = "$PREFIX.zone"
        private const val PART = "$PREFIX.part"
        private const val START = "$PREFIX.start"
        private const val END = "$PREFIX.end"
        private const val DISTANCE = "$PREFIX.distance"
        private const val DISCARD = "$PREFIX.discard"

        /**
         * Forgets everything the entry kept in the handle, as the home it belongs to ends.
         *
         * @param handle the screen's saved state
         */
        fun forget(handle: SavedStateHandle) = handle.forget(listOf(PREFIX))
    }

    private val draftNow = MutableStateFlow(kept())
    private val problemNow = MutableStateFlow<OneOffAwayProblem?>(null)
    private val distanceProblemNow = MutableStateFlow<FieldProblem?>(null)
    private val numbers = NumberText(Locale.ROOT)
    private val changes = ChangeQueue<Notice>(scope)
    private val flow = EntryFlow<Draft>(handle, DISCARD, changes, { draftNow.value != null },
        { draftNow.value?.edited == true }, ::closed, ::open)
    private val going = mutableSetOf<OneOffAwayPeriod>()

    /** What the open entry holds; null while it is closed. */
    val draft: StateFlow<Draft?> = draftNow.asStateFlow()

    /** Why Save refused what was entered, until it is changed; null when nothing is wrong. */
    val problem: StateFlow<OneOffAwayProblem?> = problemNow.asStateFlow()

    /** Why Save refused the distance, until it is changed; null when nothing is wrong with it. */
    val distanceProblem: StateFlow<FieldProblem?> = distanceProblemNow.asStateFlow()

    /** True while Back asks whether to throw what was entered away. */
    val discardAsked: StateFlow<Boolean> = flow.discardAsked

    /** The last store of the entry that failed, with what was entered, until Edit or Close; null when there is none. */
    val failed: StateFlow<EntryFlow.Failed<Draft>?> = flow.failed

    /** Why the store failed of what the entry holds, after Edit opened it on that; null otherwise. */
    val reason: StateFlow<String?> = flow.reason

    /** True while a change runs or waits its turn: a store, a Remove or an Undo; Add is held then. */
    val busy: StateFlow<Boolean> = changes.busy

    /** What the last change came to, until the screen said so, as [noticeShown] tells; null when nothing is to say. */
    val notice: StateFlow<Notice?> = changes.notice

    /**
     * Opens the entry on a day, all day with the times ready at [FIRST_START] and [FIRST_END]; one already open stays
     * as it is, and while a change runs it does nothing.
     *
     * @param day the day of the plan the car is away
     * @param zone the home's time zone, in which the times are read
     */
    fun open(day: LocalDate, zone: ZoneId) {
        open(Draft(day, zone, Kind.ALL_DAY, FIRST_START, FIRST_END))
    }

    /**
     * Chooses all day or part of it; the problem shown goes.
     *
     * @param kind the choice
     */
    fun choose(kind: Kind) = change { it.copy(kind = kind) }

    /**
     * Puts the time the car leaves; the problem shown goes.
     *
     * @param time the time, on the entry's day
     */
    fun start(time: LocalTime) = change { it.copy(start = time) }

    /**
     * Puts the time the car is back; the problem shown goes.
     *
     * @param time the time, on the entry's day
     */
    fun end(time: LocalTime) = change { it.copy(end = time) }

    /**
     * Puts the distance there and back as typed; the problem shown with it goes.
     *
     * @param text the distance in whole km; empty for none
     */
    fun distance(text: String) {
        val draft = draftNow.value ?: return
        distanceProblemNow.value = null
        put(draft.copy(distance = text))
    }

    /**
     * Saves the period entered, or shows why it cannot be saved: a period Save takes closes the entry at once and is
     * stored after the changes of the away periods before it.
     */
    fun save() {
        val draft = draftNow.value ?: return
        flow.save(draft, { checked(draft) }) { period ->
            when (val outcome = access.addAwayPeriod(period)) {
                is AwaySave.Saved -> {
                    changes.say(Notice.Saved(period, Entered(draft.zone,
                        ComingAway.describe(period, draft.zone, clock.instant().atZone(draft.zone).toLocalDate()))))
                    changed(outcome.periods)
                    null
                }
                is AwaySave.Failed -> outcome.detail
            }
        }
    }

    /**
     * Removes a coming period, in its turn. While the period's own Remove waits or runs, it does nothing: it is the
     * same row's change, not a new one.
     *
     * @param period the period as the dashboard lists it
     * @return true when the Remove was taken; false when the period's own Remove waits or runs already
     */
    fun remove(period: OneOffAwayPeriod): Boolean {
        if (!going.add(period)) {
            return false
        }
        run(period, access::removeAwayPeriod, { Notice.Removed(period) }, Notice::NotRemoved) { going.remove(period) }
        return true
    }

    /**
     * Adds a removed period back, as Undo does, in its turn.
     *
     * @param period the period that was removed
     */
    fun undo(period: OneOffAwayPeriod) = run(period, access::addAwayPeriod, { Notice.Saved(period) }, Notice::NotSaved)

    /**
     * Edit on the notice of a failed store: opens the entry on what was entered, with why the store failed. While
     * the entry is open, or a change of the away periods runs, it does nothing and the failed store stays.
     *
     * @return true when the entry opened
     */
    fun editFailed(): Boolean = flow.edit()

    /** Close on the notice of a failed store: forgets what was entered. */
    fun closeFailed() = flow.closeFailed()

    /** Cancel: closes the entry and throws away what was entered. */
    fun cancel() = flow.discard()

    /** Back, or a tap beside the entry: with something changed, asks whether to throw it away; without, closes. */
    fun back() = flow.back()

    /** Throws what was entered away and closes, as the owner chose Discard. */
    fun discard() = flow.discard()

    /** Stays in the entry with what was entered, as the owner chose Keep editing. */
    fun keepEditing() = flow.keepEditing()

    /** The screen said what the last change came to, so it is not said again after turning; the next change runs. */
    fun noticeShown() = changes.noticeShown()

    private fun run(period: OneOffAwayPeriod, store: suspend (OneOffAwayPeriod) -> AwaySave, saved: () -> Notice,
        failed: (String) -> Notice, done: () -> Unit = {}) {
        changes.run({
            when (val outcome = store(period)) {
                is AwaySave.Saved -> {
                    changes.say(saved())
                    changed(outcome.periods)
                }
                is AwaySave.Failed -> changes.say(failed(outcome.detail))
            }
        }, done)
    }

    /** The period entered; null when Save refuses it or its distance, the problems then shown. */
    private fun checked(draft: Draft): OneOffAwayPeriod? {
        val period = when (val checked = draft.check(clock.instant())) {
            is OneOffAwayEntryRules.Checked.Refused -> {
                problemNow.value = checked.problem()
                null
            }
            is OneOffAwayEntryRules.Checked.Valid -> checked.period()
        }
        val km = distanceOf(draft.distance)
        distanceProblemNow.value = (km as? Distance.Wrong)?.problem
        return if (period == null || km is Distance.Wrong) null else when (km) {
            is Distance.Km -> period.withDistance(km.value)
            else -> period
        }
    }

    private sealed interface Distance {
        data object None : Distance
        data class Km(val value: Int) : Distance
        data class Wrong(val problem: FieldProblem) : Distance
    }

    private fun distanceOf(typed: String): Distance {
        val text = typed.trim()
        if (text.isEmpty()) {
            return Distance.None
        }
        return when (val read = numbers.readWhole(text)) {
            is NumberText.WholeNumber.Read ->
                if (read.value in 1..OneOffAwayPeriod.MAX_DISTANCE_KM) Distance.Km(read.value)
                else Distance.Wrong(FieldProblem.DistanceOutOfRange)
            is NumberText.WholeNumber.Wrong ->
                // a number too large to read is above the longest distance
                Distance.Wrong(if (read.problem is FieldProblem.Refused) FieldProblem.DistanceOutOfRange else read.problem)
        }
    }

    private fun change(edit: (Draft) -> Draft) {
        val draft = draftNow.value ?: return
        problemNow.value = null
        put(edit(draft))
    }

    /** Opens the entry on a draft, unless one is open or a change runs; true when it opened. */
    private fun open(draft: Draft): Boolean {
        if (draftNow.value != null || changes.busy.value) {
            return false
        }
        handle[DAY] = draft.day.toString()
        handle[ZONE] = draft.zone.id
        put(draft)
        return true
    }

    private fun put(draft: Draft) {
        handle[PART] = draft.kind == Kind.PART_OF_DAY
        handle[START] = draft.start.toSecondOfDay()
        handle[END] = draft.end.toSecondOfDay()
        handle[DISTANCE] = draft.distance
        draftNow.value = draft
    }

    private fun kept(): Draft? = try {
        val day = handle.readKept<String>(DAY)
        val zone = handle.readKept<String>(ZONE)
        val part = handle.readKept<Boolean>(PART)
        val start = handle.readKept<Int>(START)
        val end = handle.readKept<Int>(END)
        val distance = handle.readKept<String>(DISTANCE)
        handle.readKept<Boolean>(DISCARD) // only its kind matters here: EntryFlow reads the question
        if (day == null || zone == null) null else Draft(LocalDate.parse(day), ZoneId.of(zone),
            if (part == true) Kind.PART_OF_DAY else Kind.ALL_DAY,
            start?.let { LocalTime.ofSecondOfDay(it.toLong()) } ?: FIRST_START,
            end?.let { LocalTime.ofSecondOfDay(it.toLong()) } ?: FIRST_END, distance.orEmpty())
    } catch (_: DateTimeException) {
        // a zone a time-zone update removed, or a value that is no date or time: the entry is closed
        forget(handle)
        null
    } catch (_: IllegalArgumentException) {
        // a value of another kind than the entry puts
        forget(handle)
        null
    }

    private fun closed() {
        forget(handle)
        problemNow.value = null
        distanceProblemNow.value = null
        draftNow.value = null
    }
}
