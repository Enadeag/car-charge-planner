package nl.enadeag.carchargeplanner.android.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import nl.enadeag.carchargeplanner.android.R

/**
 * A snackbar that says what failed in the app's language and then the engine's English details, with a button to close
 * it. It stays until Close, or until the next notice when it has no action, as the details may take long to read.
 *
 * @param actionLabel the words of its one action, such as Edit on a store that failed, which no later notice takes
 *     away; null for none
 */
internal class FailureVisuals(override val message: String, val details: String,
    override val actionLabel: String? = null) : SnackbarVisuals {
    override val withDismissAction: Boolean = true
    override val duration: SnackbarDuration = SnackbarDuration.Indefinite
}

/**
 * Takes the snackbar shown away for a newer notice, unless it is the notice of a store that failed, with Edit: that one
 * stays until the owner chose Edit or Close, and the newer notice waits behind it.
 */
internal fun SnackbarHostState.makeRoom() {
    val shown = currentSnackbarData ?: return
    val visuals = shown.visuals
    if (visuals !is FailureVisuals || visuals.actionLabel == null) {
        shown.dismiss()
    }
}

/**
 * Material's snackbar, with its action as Material draws it and, on every snackbar that asks for one, the app's own
 * Close, named as every Close of the app, never Material's "Dismiss"; a [FailureVisuals] with its English details.
 */
@Composable
internal fun AppSnackbar(data: SnackbarData) {
    val visuals = data.visuals
    val action: (@Composable () -> Unit)? = visuals.actionLabel?.let { label ->
        {
            AppTextButton(onClick = data::performAction,
                colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) {
                Text(label)
            }
        }
    }
    val close: (@Composable () -> Unit)? = if (visuals.withDismissAction) {
        {
            IconButton(onClick = data::dismiss,
                colors = IconButtonDefaults.iconButtonColors(contentColor = SnackbarDefaults.dismissActionContentColor)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
        }
    } else {
        null
    }
    // Material's own padding around the snackbar, so it does not touch the screen's edge
    Snackbar(modifier = Modifier.padding(12.dp), action = action, dismissAction = close) {
        if (visuals is FailureVisuals) {
            val sentence = visuals.message + " " + stringResource(R.string.details_in_english, visuals.details)
            Text(sentence)
        } else {
            Text(visuals.message)
        }
    }
}
