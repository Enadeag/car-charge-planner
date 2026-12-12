package nl.enadeag.carchargeplanner.android.form

import androidx.lifecycle.SavedStateHandle
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FormStateTest {

    @Test
    fun forgetTakesAPrefixAndTheKeysUnderItButNotAKeyThatOnlyStartsAlike() {
        val handle = SavedStateHandle(mapOf("car" to true, "car.text.X" to "75", "carpet" to "red",
            "settings.page" to "SOLAR"))

        handle.forget(listOf("car"))

        assertThat(handle.keys()).containsExactlyInAnyOrder("carpet", "settings.page")
    }

    private enum class Field { A, B }

    @Test
    fun aValueOfTheWrongKindIsReadAsMissing() {
        val handle = SavedStateHandle(mapOf("f.text.A" to 7, "f.edited" to 3, "f.typical" to arrayListOf(1, "B")))
        val form = FormState(handle, "f", Field.entries)

        assertThat(form.text(Field.A)).isEmpty()
        assertThat(form.isEdited()).isFalse()
        assertThat(form.typical()).containsExactly(Field.B)
    }
}
