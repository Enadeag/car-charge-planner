package nl.enadeag.carchargeplanner.android.form

import androidx.lifecycle.SavedStateHandle
import java.time.Duration
import java.util.Locale
import nl.enadeag.carchargeplanner.engine.config.PlanningPreferences
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PlanningFormTest {

    private val form = PlanningForm(SavedStateHandle(), NumberText(Locale.forLanguageTag("nl")))

    /** A margin with more decimals than its field shows. */
    private val stored = DRAFT.withPlanning(PlanningPreferences(0.8512, 0.2, Duration.ofMinutes(45),
        Duration.ofMinutes(15)))

    @Test
    fun theMarginIsShownInPercentAndAnUntouchedOneIsTheStoredShareExactly() {
        form.load(stored)

        assertThat(form.text(PlanningForm.Field.MARGIN)).isEqualTo("85")
        assertThat(form.text(PlanningForm.Field.IMPORT_TOLERANCE)).isEqualTo("0,20")
        assertThat(form.lead()).isEqualTo(Duration.ofMinutes(15))
        assertThat(form.read(stored)).isEqualTo(stored)
    }

    @Test
    fun typedValuesBecomeTheEnginesUnits() {
        form.load(stored)
        form.edit(PlanningForm.Field.MARGIN, "90")
        form.edit(PlanningForm.Field.MINIMUM_WINDOW, "60")
        form.choose(Duration.ZERO)

        val planning = form.read(stored)!!.planning()
        assertThat(planning.margin()).isEqualTo(0.9)
        assertThat(planning.minWindow()).isEqualTo(Duration.ofMinutes(60))
        assertThat(planning.notifyLead()).isZero()
    }

    @Test
    fun aDurationWithDecimalsIsNotAWholeNumberOfMinutes() {
        form.load(stored)
        form.edit(PlanningForm.Field.MINIMUM_WINDOW, "7,5")

        assertThat(form.check(stored)).isNull()
        assertThat(form.problems.value).containsExactlyEntriesOf(mapOf(
            PlanningForm.Field.MINIMUM_WINDOW to FieldProblem.NotAWholeNumber))
    }

    @Test
    fun aStoredLeadThatIsNoneOfTheChoicesIsChosenAsItIsAndKeptExactly() {
        val twenty = stored.withPlanning(PlanningPreferences(0.85, 0.2, Duration.ofMinutes(45),
            Duration.ofMinutes(20)))
        form.load(twenty)

        assertThat(form.lead()).isEqualTo(Duration.ofMinutes(20))
        assertThat(form.read(twenty)!!.planning().notifyLead()).isEqualTo(Duration.ofMinutes(20))
        form.choose(Duration.ofMinutes(30))
        assertThat(form.lead()).isEqualTo(Duration.ofMinutes(30))
    }

    @Test
    fun choosingTheLeadShownIsNoEdit() {
        form.load(stored)

        form.choose(Duration.ofMinutes(15))

        assertThat(form.isEdited()).isFalse()
        form.choose(Duration.ofMinutes(5))
        assertThat(form.isEdited()).isTrue()
    }

    @Test
    fun aMarginOfNoneIsOutOfRange() {
        form.load(stored)
        form.edit(PlanningForm.Field.MARGIN, "0")

        assertThat(form.check(stored)).isNull()
        assertThat(form.problems.value).containsExactlyEntriesOf(mapOf(
            PlanningForm.Field.MARGIN to FieldProblem.OutOfRange(Limit(0.0, false, 100.0, true))))
    }

    @Test
    fun aTypedTextAnOlderVersionKeptThatIsNoLeadAsksForALead() {
        form.load(stored)
        form.edit(PlanningForm.Field.NOTIFY_LEAD, "soon")

        assertThat(form.lead()).isNull()
        assertThat(form.check(stored)).isNull()
        assertThat(form.problems.value).containsExactlyEntriesOf(mapOf(
            PlanningForm.Field.NOTIFY_LEAD to FieldProblem.NotANumber))
    }

    @Test
    fun aKeptNegativeLeadIsNoLead() {
        form.load(stored)
        form.edit(PlanningForm.Field.NOTIFY_LEAD, "-5")

        assertThat(form.lead()).isNull()
    }
}
