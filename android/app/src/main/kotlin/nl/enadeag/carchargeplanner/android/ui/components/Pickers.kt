package nl.enadeag.carchargeplanner.android.ui.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.form.FieldProblem

/**
 * A time's or a day's button, such as one of part of the day's times: its name and the time or day, which opens the
 * picker; it may take the focus also in touch mode, so the focus comes back to it when the picker closes.
 *
 * @param name what it is, such as "Away from", read first
 * @param time the time or day, as the phone writes it
 * @param modifier its place in the layout; it fills the width it gets
 */
@Composable
internal fun TimeButton(name: String, time: String, focus: FocusRequester, modifier: Modifier = Modifier,
    onClick: () -> Unit) {
    AppOutlinedButton(onClick = onClick,
        modifier = modifier.fillMaxWidth().focusProperties { canFocus = true }.focusRequester(focus)) {
        Column(Modifier.fillMaxWidth()) {
            Text(name, style = MaterialTheme.typography.labelMedium)
            Text(time, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * A time the owner chooses on a form, such as the start of a weekly away period: its [TimeButton], which shows the time on
 * the phone's 12- or 24-hour clock and opens the [TimeDialog], and under it the problem that Next or Save found.
 * The focus comes back to the button when the picker closes, once the
 * page's window has it again.
 *
 * @param label what it is, such as "Start charging from": the button's name and the picker's title
 * @param time the time chosen now, shown on the button and where the picker starts
 * @param problem the problem it shows; null for none
 * @param focus moves the focus to the button, as to the first problem after Next or Save
 * @param onChoose gets the time on the picker's OK
 */
@Composable
internal fun TimeChoice(label: String, time: LocalTime, problem: FieldProblem?, focus: FocusRequester,
    onChoose: (LocalTime) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var returning by rememberSaveable { mutableStateOf(false) }
    val problemSentence = problem?.let { problemText(it) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(picking, windowFocused) {
        if (returning && !picking && windowFocused) {
            returning = false
            focus.requestFocus()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TimeButton(label, rememberClock().format(time), focus) {
            returning = true
            picking = true
        }
        problemSentence?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (picking) {
        TimeDialog(label, time, onChoose) { picking = false }
    }
}

/**
 * Material's time picker in its dialog, on the phone's 12- or 24-hour clock, with OK and Cancel; Back, or a tap beside
 * it, cancels. A text button switches between the dial and typing the time, which stays as it was when the phone
 * turns. Its content scrolls, so OK stays reachable at a large font size.
 *
 * @param chosen gets the time on OK
 * @param closed called as it closes, after OK or not
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(title: String, time: LocalTime, chosen: (LocalTime) -> Unit, closed: () -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, DateFormat.is24HourFormat(LocalContext.current))
    var typing by rememberSaveable { mutableStateOf(false) }
    TimePickerDialog(
        onDismissRequest = closed,
        title = { Text(title) },
        confirmButton = {
            AppTextButton(onClick = {
                chosen(LocalTime.of(state.hour, state.minute))
                closed()
            }) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            AppTextButton(onClick = closed) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            if (typing) TimeInput(state) else TimePicker(state)
            // Material's mode toggle is an icon; this one says in words what it switches to. It sits under the
            // picker, not in the dialog's `modeToggleButton` slot: that slot shares one row, as wide as the dial, with
            // Cancel and OK, which has no room for all three at a large font size or in Dutch
            AppTextButton(onClick = { typing = !typing }) {
                Text(stringResource(if (typing) R.string.one_off_clock else R.string.one_off_keyboard))
            }
        }
    }
}
