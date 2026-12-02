package nl.enadeag.carchargeplanner.android.home

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nl.enadeag.carchargeplanner.android.afterTheSystemEndedTheApp
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntryFlowTest {

    private val handle = SavedStateHandle()
    private var open = true
    private var edited = false
    private var shut = 0
    private val stored = mutableListOf<String>()
    private lateinit var changes: ChangeQueue<String>

    private fun TestScope.flow(kept: SavedStateHandle = handle): EntryFlow<String> {
        changes = ChangeQueue(backgroundScope)
        return EntryFlow(kept, KEY, changes, { open }, { edited }, {
            open = false
            shut++
        }, { false })
    }

    /** A save of "level", which stores it. */
    private fun EntryFlow<String>.saveLevel(entered: () -> String? = { "level" }) =
        save("typed", entered) { value ->
            stored += value
            null
        }

    @Test
    fun anOpenedEntryHasNoQuestionOrRefusal() = runTest {
        val flow = flow()

        assertThat(flow.discardAsked.value).isFalse()
        assertThat(flow.refusals.value).isZero()
    }

    @Test
    fun backWithAChangeAsksAndKeepsTheQuestionInTheHandle() = runTest {
        val flow = flow()
        edited = true

        flow.back()

        assertThat(flow.discardAsked.value).isTrue()
        assertThat(handle.get<Boolean>(KEY)).isTrue()
        assertThat(shut).isZero()
    }

    @Test
    fun backWithoutAChangeClosesWithoutAsking() = runTest {
        val flow = flow()

        flow.back()

        assertThat(shut).isEqualTo(1)
        assertThat(flow.discardAsked.value).isFalse()
    }

    @Test
    fun backOfAClosedEntryNeitherAsksNorCloses() = runTest {
        val flow = flow()
        open = false
        edited = true

        flow.back()

        assertThat(flow.discardAsked.value).isFalse()
        assertThat(handle.keys()).isEmpty()
        assertThat(shut).isZero()
    }

    @Test
    fun keepEditingForgetsTheQuestionAndStaysOpen() = runTest {
        val flow = flow()
        edited = true
        flow.back()

        flow.keepEditing()

        assertThat(flow.discardAsked.value).isFalse()
        assertThat(handle.keys()).isEmpty()
        assertThat(shut).isZero()
    }

    @Test
    fun discardClosesAndTheQuestionGoes() = runTest {
        val flow = flow()
        edited = true
        flow.back()

        flow.discard()

        assertThat(shut).isEqualTo(1)
        assertThat(flow.discardAsked.value).isFalse()
    }

    @Test
    fun discardOfAClosedEntryDoesNotCloseItAgain() = runTest {
        val flow = flow()
        open = false

        flow.discard()

        assertThat(shut).isZero()
    }

    @Test
    fun theQuestionComesBackWithAnEntryThatCameBackOpen() = runTest {
        edited = true
        flow().back()

        val again = flow(handle.afterTheSystemEndedTheApp())

        assertThat(again.discardAsked.value).isTrue()
    }

    @Test
    fun aKeptQuestionWithoutAnOpenEntryDoesNotShow() = runTest {
        handle[KEY] = true
        open = false

        val flow = flow()

        assertThat(flow.discardAsked.value).isFalse()
        assertThat(handle.contains(KEY)).isFalse()
    }

    @Test
    fun aKeptQuestionWithoutAnOpenEntryDoesNotComeBackWithTheNextEntry() = runTest {
        handle[KEY] = true
        open = false
        flow()
        open = true

        val again = flow(handle.afterTheSystemEndedTheApp())

        assertThat(again.discardAsked.value).isFalse()
    }

    @Test
    fun aKeptValueThatIsNoYesIsNoQuestion() = runTest {
        handle[KEY] = "yes"

        val flow = flow()

        assertThat(flow.discardAsked.value).isFalse()
    }





    @Test
    fun eachRefusedSaveCountsARefusalAndStartsNothing() = runTest {
        val flow = flow()

        flow.saveLevel { null }
        flow.saveLevel { null }
        runCurrent()

        assertThat(flow.refusals.value).isEqualTo(2)
        assertThat(changes.busy.value).isFalse()
        assertThat(stored).isEmpty()
    }


    @Test
    fun aSaveOfAClosedEntryNeitherChecksNorStarts() = runTest {
        val flow = flow()
        open = false
        var checked = 0

        flow.saveLevel { checked++; "level" }
        runCurrent()

        assertThat(checked).isZero()
        assertThat(flow.refusals.value).isZero()
        assertThat(stored).isEmpty()
    }



    private companion object {
        const val KEY = "entry.discard"
    }
}
