package nl.enadeag.carchargeplanner.android.home

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The dashboard's changes of one kind, such as the one-off away periods' or the trips', in the order they came, one
 * at a time, with what the last one came to until the screen said it. No change is ignored: one that comes while
 * another runs, or while the screen has not yet said what the one before came to, waits its turn, so no change is lost
 * and no notice is said over another. A change cut off as the home ends may or may not have stored what it was to
 * store, and the changes still waiting are dropped. Called from the main thread.
 *
 * @param N what a change comes to, for the screen to say once
 * @param scope where the changes run, the home's
 */
class ChangeQueue<N : Any>(private val scope: CoroutineScope) {

    private class Change(val run: suspend () -> Unit, val done: () -> Unit)

    private val busyNow = MutableStateFlow(false)
    private val noticeNow = MutableStateFlow<N?>(null)
    private val waiting = ArrayDeque<Change>()
    private var running = false

    /** True while a change runs or waits its turn. */
    val busy: StateFlow<Boolean> = busyNow.asStateFlow()

    /** What the last change came to, until the screen said so, as [noticeShown] tells; null when nothing is to say. */
    val notice: StateFlow<N?> = noticeNow.asStateFlow()

    /**
     * Runs a change once those before it ran and the screen said what the last of them came to.
     *
     * @param change the change, which may [say] what it came to
     * @param done called once the change ended, however it ended, before the next may start
     */
    fun run(change: suspend () -> Unit, done: () -> Unit = {}) {
        waiting.addLast(Change(change, done))
        next()
    }

    /**
     * Notes what the running change came to, for the screen to say.
     *
     * @param notice what it came to
     */
    fun say(notice: N) {
        noticeNow.value = notice
    }

    /** The screen said what the last change came to, so it is not said again after turning; the next change runs. */
    fun noticeShown() {
        noticeNow.value = null
        next()
    }

    private fun next() {
        if (!running && noticeNow.value == null) {
            waiting.removeFirstOrNull()?.let(::start)
        }
        busyNow.value = running || waiting.isNotEmpty()
    }

    private fun start(change: Change) {
        running = true
        scope.launch {
            try {
                change.run()
            } finally {
                change.done()
                running = false
                next()
            }
        }
    }
}
