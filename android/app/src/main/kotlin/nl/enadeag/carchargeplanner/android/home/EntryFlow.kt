package nl.enadeag.carchargeplanner.android.home

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The steps an entry of the dashboard goes through, the same for the trip, away and battery entries, which each
 * compose one: Save, which closes the entry at once and stores what was entered as one of the entry's changes, in
 * turn; a store that failed, kept with what was entered until Edit opens the entry on it again; "Discard changes?"
 * with Back, Keep editing and Discard; and how many times Save refused what was entered. What is entered stays the
 * entry's own, as do how it is kept in the saved state, when it counts as changed and what a store that worked does
 * next. The question survives turning the phone and the system ending the app in the [SavedStateHandle], and comes
 * back only with an entry that came back open; a store that failed is kept in memory only, so it is gone when the
 * system ends the app. Called from the main thread.
 *
 * @param D what the open entry holds, which a failed store keeps so Edit can open the entry on it again
 * @param handle the screen's saved state
 * @param discardKey the key under which the question is kept, one of the entry's own; the flow forgets it as the
 *     entry closes, and as the flow is made without an open entry
 * @param changes the entry's changes, on which a store runs as one of them
 * @param isOpen tells whether the entry is open now; asked as the flow is made and on each save, back, discard and
 *     Edit, so the entry's open state must be declared before the flow
 * @param edited tells whether something was changed since the entry opened, so Back asks before throwing it away
 * @param onClosed closes the entry: forgets what it kept in the handle and what it holds
 * @param reopen opens the entry on what a failed store kept, through the entry's own way of opening; false when it
 *     did not open, as while one of the entry's changes runs
 */
class EntryFlow<D : Any>(private val handle: SavedStateHandle, private val discardKey: String,
    private val changes: ChangeQueue<*>, private val isOpen: () -> Boolean, private val edited: () -> Boolean,
    private val onClosed: () -> Unit, private val reopen: (D) -> Boolean) {

    /**
     * A store that failed.
     *
     * @property draft what the entry held at Save, which Edit opens it on again
     * @property detail the system's or the engine's words, in English
     */
    data class Failed<D : Any>(val draft: D, val detail: String)

    private val openAtStart = isOpen()
    private val discardNow = MutableStateFlow(openAtStart && handle.get<Any?>(discardKey) == true)
    private val refusalsNow = MutableStateFlow(0)
    private val failedNow = MutableStateFlow<Failed<D>?>(null)
    private val reasonNow = MutableStateFlow<String?>(null)

    init {
        if (!openAtStart) {
            handle.remove<Any?>(discardKey)
        }
    }

    /** True while Back asks whether to throw what was entered away. */
    val discardAsked: StateFlow<Boolean> = discardNow.asStateFlow()

    /** How many times Save refused what was entered, so the screen moves the focus to the problem each time. */
    val refusals: StateFlow<Int> = refusalsNow.asStateFlow()

    /**
     * The last store that failed, which the screen says with Edit until Edit, the notice's Close, or a newer store of
     * the entry that failed; null when there is none. Notices of other changes leave it as it is.
     */
    val failed: StateFlow<Failed<D>?> = failedNow.asStateFlow()

    /**
     * Why the store of what the open entry holds failed, which the entry shows after Edit opened it on what that store
     * kept, the trip entry at its top, the battery and away entries under their field; null otherwise, and once the
     * entry closes.
     */
    val reason: StateFlow<String?> = reasonNow.asStateFlow()

    /**
     * Saves what was entered, or counts a refusal: what Save takes closes the entry at once and is stored once the
     * entry's changes before it ran. While the entry is closed it does nothing.
     *
     * @param T what is stored
     * @param draft what the entry holds, which a failed store keeps for Edit
     * @param entered what was entered, checked; null when Save refuses it, the entry then staying open and showing
     *     why
     * @param store stores it and, when that worked, does what follows; gives the system's or the engine's words, in
     *     English, when it failed, or null when it worked
     * @return what was handed to the store; null when Save refused it or the entry is closed
     */
    fun <T : Any> save(draft: D, entered: () -> T?, store: suspend (T) -> String?): T? {
        if (!isOpen()) {
            return null
        }
        val value = entered()
        if (value == null) {
            refusalsNow.value++
            return null
        }
        close()
        changes.run({
            store(value)?.let { failedNow.value = Failed(draft, it) }
        })
        return value
    }

    /**
     * Edit on the notice of a failed store: opens the entry on what it kept, with why it failed (see [reason]). While
     * the entry is open, or does not open, it does nothing and the failed store stays.
     *
     * @return true when the entry opened
     */
    fun edit(): Boolean {
        val failed = failedNow.value ?: return false
        if (isOpen() || !reopen(failed.draft)) {
            return false
        }
        failedNow.value = null
        reasonNow.value = failed.detail
        return true
    }

    /** Close on the notice of a failed store: forgets what it kept. */
    fun closeFailed() {
        failedNow.value = null
    }

    /** Back: with something changed, asks whether to throw it away; without, closes. While closed it does nothing. */
    fun back() {
        when {
            !isOpen() -> Unit
            edited() -> ask(true)
            else -> close()
        }
    }

    /**
     * Throws what was entered away and closes, as the owner chose Discard, or Cancel. While the entry is closed it does
     * nothing.
     */
    fun discard() {
        if (isOpen()) {
            close()
        }
    }

    /** Stays in the entry with what was entered, as the owner chose Keep editing. */
    fun keepEditing() = ask(false)

    /** Closes the entry, its question and the reason it showed with it, also in the handle. */
    private fun close() {
        reasonNow.value = null
        ask(false)
        onClosed()
    }

    private fun ask(asking: Boolean) {
        if (asking) handle[discardKey] = true else handle.remove<Any?>(discardKey)
        discardNow.value = asking
    }
}
