package nl.enadeag.carchargeplanner.android.ui.home

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.home.EntryFlow
import nl.enadeag.carchargeplanner.android.ui.components.FailureVisuals
import nl.enadeag.carchargeplanner.android.ui.components.makeRoom

/**
 * The row whose Remove was pressed, a one-off away period or a trip, and the rows as they were then, which drawing
 * never reads, so the focus moves on once the list no longer has it; a Remove that failed forgets it, as its row stays
 * in the list.
 *
 * @property row the row going, the last whose Remove was pressed when several wait their turn; null when none is
 * @property rows the rows before it went, in order
 */
internal class Going<K>(var row: K? = null, var rows: List<K> = listOf())

/**
 * The row an Undo is adding back, a one-off away period or a trip, which drawing never reads: the list on the page in
 * view puts the focus on it once it shows; an Undo that failed forgets it.
 *
 * @property row the row; null when no Undo is under way
 */
internal class Restoring<K>(var row: K? = null)

internal sealed interface Said<out K> {

    /**
     * @property text the snackbar's sentence, such as "Saved: Tomorrow, all day."
     */
    data class Saved(val text: String) : Said<Nothing>

    /**
     * A row was removed; Undo adds it back.
     *
     * @property text the snackbar's sentence, such as "Removed: Tomorrow, all day."
     * @property row the row removed, which Undo adds back
     */
    data class Removed<K>(val text: String, val row: K) : Said<K>

    /**
     * A Remove failed, so the row stays.
     *
     * @property detail the system's or the engine's words, in English
     */
    data class NotRemoved(val text: String, val detail: String) : Said<Nothing>

    /**
     * A change or an Undo failed, so the list stays as it was.
     *
     * @property detail the system's or the engine's words, in English
     */
    data class NotSaved(val text: String, val detail: String) : Said<Nothing>
}

/**
 * What the changes to a list of the dashboard came to, the one-off away periods' or the trips', each said once in a
 * snackbar: an added or changed row; a removed one, with Undo, which adds it back; a Remove or another change that
 * failed, with the English details and a button to close it.
 *
 * @param going the Remove that was pressed, forgotten when it failed
 * @param restoring gets the row an Undo adds back, so the list puts the focus on it, forgotten when it failed
 */
@Composable
internal fun <K, N : Any> ChangeOutcome(notices: StateFlow<N?>, shown: () -> Unit, snackbars: SnackbarHostState,
    going: Going<K>, restoring: Restoring<K>, said: (N) -> Said<K>, undo: (K) -> Unit) {
    val resources = LocalResources.current
    val words by rememberUpdatedState(said)
    LaunchedEffect(notices) {
        notices.collect { notice ->
            if (notice == null) {
                return@collect
            }
            shown()
            val saying = words(notice)
            // a change that failed leaves the list as it was, so no later change of the list moves the focus for it
            when (saying) {
                is Said.NotRemoved -> going.row = null
                is Said.NotSaved -> restoring.row = null
                else -> Unit
            }
            snackbars.makeRoom()
            launch {
                when (saying) {
                    is Said.Saved -> snackbars.showSnackbar(saying.text)
                    is Said.Removed -> {
                        // it stays until the next notice or Close: Material takes one with an action away after about
                        // 10 s, which is too soon to find Undo
                        val result = snackbars.showSnackbar(saying.text, resources.getString(R.string.action_undo),
                            withDismissAction = true, duration = SnackbarDuration.Indefinite)
                        if (result == SnackbarResult.ActionPerformed) {
                            restoring.row = saying.row
                            undo(saying.row)
                        }
                    }
                    is Said.NotRemoved -> snackbars.showSnackbar(FailureVisuals(saying.text, saying.detail))
                    is Said.NotSaved -> snackbars.showSnackbar(FailureVisuals(saying.text, saying.detail))
                }
            }
        }
    }
}

/**
 * The notice of an entry's store that failed, "Not saved: …" with the English details, Edit and Close. It stays until
 * the owner chose Edit or Close, also over later notices, which wait behind it, and comes back after turning the phone
 * while the entry keeps the failed store. Edit opens the entry on what was entered; while it cannot, as while an entry
 * of that kind is open, the notice stays.
 *
 * @param failed the entry's failed store
 * @param message what failed, such as "Not saved: the trip could not be written."
 * @param edit opens the entry on what the failed store kept; false when it did not open
 * @param close forgets the failed store
 * @param shown called as a failed store is shown
 */
@Composable
internal fun FailedStore(failed: StateFlow<EntryFlow.Failed<*>?>, message: String, snackbars: SnackbarHostState,
    edit: () -> Boolean, close: () -> Unit, shown: () -> Unit = {}) {
    val now by failed.collectAsStateWithLifecycle()
    val label = stringResource(R.string.action_edit)
    val onEdit by rememberUpdatedState(edit)
    val onClose by rememberUpdatedState(close)
    val onShown by rememberUpdatedState(shown)
    LaunchedEffect(now) {
        val failure = now ?: return@LaunchedEffect
        onShown()
        snackbars.makeRoom()
        while (true) {
            val result = snackbars.showSnackbar(FailureVisuals(message, failure.detail, label))
            if (result == SnackbarResult.Dismissed) {
                onClose()
                break
            }
            if (onEdit()) {
                break
            }
        }
    }
}
