package nl.enadeag.carchargeplanner.android.home

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nl.enadeag.carchargeplanner.android.form.FieldProblem
import nl.enadeag.carchargeplanner.android.form.FormState
import nl.enadeag.carchargeplanner.android.form.NumberText
import nl.enadeag.carchargeplanner.android.form.forget
import nl.enadeag.carchargeplanner.android.store.BatteryLevelSave
import nl.enadeag.carchargeplanner.android.store.EngineAccess
import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.setting.InvalidSetting

/**
 * The entry of the battery level the car shows, which today's battery card opens (#337). It opens empty and takes a
 * whole number in % from 0 to 100, as the car shows it (maintainer, #337): a number with decimals, a text that is no
 * number, or one outside that range is refused with its problem, never rounded or clamped, and nothing is saved. Save
 * that takes the level closes the entry at once and stores it after the levels saved before it; a store that worked
 * then says so once and has the plan made again, and one that failed keeps what was typed, with why, until Edit opens
 * the entry on it again (see [EntryFlow]). Back, or a tap beside the entry, asks before it throws a typed level away;
 * Cancel throws it away at once, as its name says. Whether it is open, the typed text and the question survive turning
 * the phone and the system ending the app in the [SavedStateHandle], and are forgotten when it closes; what a save came
 * to, the problem shown and a failed store are not kept there. Called from the main thread.
 *
 * @param handle the screen's saved state
 * @param numbers reads the whole number typed
 * @param access stores the level
 * @param scope where the save runs, the home's
 * @param saved called once a level is stored, so a new plan is made from it
 */
class BatteryEntry(private val handle: SavedStateHandle, private val numbers: NumberText,
    private val access: EngineAccess, scope: CoroutineScope, private val saved: () -> Unit) {

    /** The entry's one field. */
    enum class Field {
        /** The battery level, in %. */
        LEVEL,
    }

    /** What a save came to, for the screen to say once. */
    sealed interface Notice {

        /** A level was stored. */
        data object Saved : Notice
    }

    companion object {
        private const val PREFIX = "battery"
        private const val OPEN = "$PREFIX.open"
        private const val DISCARD = "$PREFIX.discard"
        private val TOO_LARGE = FieldProblem.Refused(InvalidSetting.Rule.OUT_OF_RANGE)

        /**
         * Forgets everything the entry kept in the handle, as the home it belongs to ends.
         *
         * @param handle the screen's saved state
         */
        fun forget(handle: SavedStateHandle) = handle.forget(listOf(PREFIX))
    }

    private val form = FormState(handle, PREFIX, Field.entries)
    private val openNow = MutableStateFlow(keptOpen())
    private val textNow = MutableStateFlow(form.text(Field.LEVEL))
    private val changes = ChangeQueue<Notice>(scope)
    private val flow = EntryFlow<String>(handle, DISCARD, changes, { openNow.value }, { textNow.value.isNotEmpty() },
        ::closed, ::reopen)

    /** True while the entry is open. */
    val open: StateFlow<Boolean> = openNow.asStateFlow()

    /** What the field holds. */
    val text: StateFlow<String> = textNow.asStateFlow()

    /** The problem the field shows, by field; each until the field is edited. */
    val problems: StateFlow<Map<Field, FieldProblem>> = form.problems

    /** True while Back asks whether to throw the typed level away. */
    val discardAsked: StateFlow<Boolean> = flow.discardAsked

    /** The last store of the entry that failed, with what was typed, until Edit or Close; null when there is none. */
    val failed: StateFlow<EntryFlow.Failed<String>?> = flow.failed

    /** Why the store failed of what the entry holds, after Edit opened it on that; null otherwise. */
    val reason: StateFlow<String?> = flow.reason

    /** What the last save came to, until the screen said so, as [noticeShown] tells; null when nothing is to say. */
    val notice: StateFlow<Notice?> = changes.notice

    /** How many times Save showed a problem, so the screen can move the focus to the field. */
    val refusals: StateFlow<Int> = flow.refusals

    /** Opens the entry, empty; one already open stays as it is. */
    fun open() {
        if (openNow.value) {
            return
        }
        clear()
        handle[OPEN] = true
        openNow.value = true
    }

    /**
     * Puts what the owner typed; the field's problem goes.
     *
     * @param text what the field holds now
     */
    fun edit(text: String) {
        form.edit(Field.LEVEL, text)
        textNow.value = text
    }

    /**
     * Saves the typed level, or shows why it cannot be saved: a level Save takes closes the entry at once and is
     * stored after the levels saved before it.
     */
    fun save() {
        flow.save(textNow.value, ::level) { level -> store(level) }
    }

    /**
     * Edit on the notice of a failed store: opens the entry on what was typed, with why the store failed. While the
     * entry is open it does nothing and the failed store stays.
     *
     * @return true when the entry opened
     */
    fun editFailed(): Boolean = flow.edit()

    /** Close on the notice of a failed store: forgets what was typed. */
    fun closeFailed() = flow.closeFailed()

    private suspend fun store(level: Percent): String? =
        when (val outcome = access.saveBatteryLevel(level)) {
            BatteryLevelSave.Saved -> {
                changes.say(Notice.Saved)
                saved()
                null
            }
            is BatteryLevelSave.Failed -> outcome.detail
        }

    /** Cancel: closes the entry and throws away what was typed. */
    fun cancel() = flow.discard()

    /** Back, or a tap beside the entry: with a level typed, asks whether to throw it away; without, closes. */
    fun back() = flow.back()

    /** Throws the typed level away and closes, as the owner chose Discard. */
    fun discard() = flow.discard()

    /** Stays in the entry with what was typed, as the owner chose Keep editing. */
    fun keepEditing() = flow.keepEditing()

    /**
     * The screen said the level was saved, a message that goes by itself, so it is not said again after turning; the
     * next save runs.
     */
    fun noticeShown() = changes.noticeShown()

    /** The typed level; null when it is refused, its problem then shown. */
    private fun level(): Percent? {
        val problem = when (val typed = numbers.readWhole(form.text(Field.LEVEL))) {
            // a number too large to read is outside the range too
            is NumberText.WholeNumber.Wrong -> if (typed.problem == TOO_LARGE) FieldProblem.NotFrom0To100
                else typed.problem
            is NumberText.WholeNumber.Read -> if (typed.value in 0..100) return Percent(typed.value.toDouble())
                else FieldProblem.NotFrom0To100
        }
        form.show(mapOf(Field.LEVEL to problem))
        return null
    }

    private fun keptOpen(): Boolean {
        val open = handle.get<Any?>(OPEN)
        val question = handle.get<Any?>(DISCARD)
        if ((open == null || open is Boolean) && (question == null || question is Boolean) && form.isReadable()) {
            return open == true
        }
        // a value of another kind than the entry puts: the entry is closed
        forget(handle)
        return false
    }

    private fun closed() {
        forget(handle)
        clear()
        openNow.value = false
    }

    private fun reopen(typed: String): Boolean {
        if (openNow.value) {
            return false
        }
        open()
        edit(typed)
        return true
    }

    private fun clear() {
        form.forget()
        textNow.value = ""
    }
}
