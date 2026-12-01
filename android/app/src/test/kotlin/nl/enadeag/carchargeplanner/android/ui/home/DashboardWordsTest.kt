package nl.enadeag.carchargeplanner.android.ui.home

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.Optional
import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import nl.enadeag.carchargeplanner.engine.dashboard.GridAdviceView
import nl.enadeag.carchargeplanner.engine.dashboard.GridWindow
import nl.enadeag.carchargeplanner.engine.plan.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The dashboard's words that only the drawing shows, so no screen test can read them, and the grid advice's sentences
 * from the app's real texts in English and Dutch.
 */
@RunWith(AndroidJUnit4::class)
class DashboardWordsTest {

    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private fun words(language: String): DashboardWords {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val locale = Locale.forLanguageTag(language)
        val resources = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }).resources
        return DashboardWords(resources, locale, true, amsterdam)
    }

    private val today = LocalDate.of(2026, 6, 7)
    private val levels = ChargeLevels(Percent(30.0), Percent(80.0))

    /** Today 07:00 to 23:10 in Amsterdam, 15 A at 3.5 kW, with a charge limit of 100%. */
    private val window = Optional.of(GridWindow(Window(Instant.parse("2026-06-07T05:00:00Z"),
        Instant.parse("2026-06-07T21:10:00Z"), 15, 3.5, 0.0, 55.6), DayName.Today(today), Percent(100.0)))

    @Test
    fun theScaleSaysThePowerAtTheTopOfTheChartInWholeKilowatts() {
        assertThat(words("en").scale(4.0)).isEqualTo("4 kW")
    }

    @Test
    fun gridAdviceThatAFullBatteryCannotFixSaysTheDayStillEndsLow() {
        val advice = GridAdviceView(DayName.Today(today), 55.6, -22.0, 28.0, true, false, window)

        assertThat(words("en").adviceDetail(advice, levels)).isEqualTo("Without it the battery runs empty today; the " +
            "minimum is 30%. Even with it, the battery ends today at 28%, below the minimum of 30%. Set 15 A " +
            "(3.5 kW), and a charge limit of 100% in the car or the charger.")
        assertThat(words("nl").adviceDetail(advice, levels)).isEqualTo("Anders raakt de accu vandaag leeg; het " +
            "minimum is 30%. Ook dan eindigt de accu vandaag op 28%, onder het minimum van 30%. Stel 15 A in " +
            "(3,5 kW), en een laadlimiet van 100% in de auto of de laadpaal.")
    }

    @Test
    fun gridAdviceThatAFullBatteryCannotFixSaysTheDayStillRunsEmpty() {
        val advice = GridAdviceView(DayName.Today(today), 55.6, -58.0, -8.0, true, true, window)

        assertThat(words("en").adviceDetail(advice, levels)).isEqualTo("Without it the battery runs empty today; the " +
            "minimum is 30%. Even with it, the battery runs empty today: that day's driving is more than a full " +
            "battery holds. Set 15 A (3.5 kW), and a charge limit of 100% in the car or the charger.")
        assertThat(words("nl").adviceDetail(advice, levels)).isEqualTo("Anders raakt de accu vandaag leeg; het " +
            "minimum is 30%. Ook dan raakt de accu vandaag leeg: het rijden van die dag is meer dan een volle accu " +
            "aankan. Stel 15 A in (3,5 kW), en een laadlimiet van 100% in de auto of de laadpaal.")
    }

    @Test
    fun gridAdviceThatLeavesTheDayEmptyWhileTheDrivingFitsTheBatteryNamesNoReason() {
        // 15 kWh and 50 km a day: the driving is about 57%, the charge is short for another reason
        val advice = GridAdviceView(DayName.Today(today), 3.39, -62.3, -39.7, true, false, window)

        assertThat(words("en").adviceDetail(advice, levels)).isEqualTo("Without it the battery runs empty today; the " +
            "minimum is 30%. Even with it, the battery runs empty today. Set 15 A (3.5 kW), and a charge limit of " +
            "100% in the car or the charger.")
        assertThat(words("nl").adviceDetail(advice, levels)).isEqualTo("Anders raakt de accu vandaag leeg; het " +
            "minimum is 30%. Ook dan raakt de accu vandaag leeg. Stel 15 A in (3,5 kW), en een laadlimiet van 100% " +
            "in de auto of de laadpaal.")
    }

    @Test
    fun gridAdviceThatBringsTheDayUpToTheMinimumSaysNothingMore() {
        val advice = GridAdviceView(DayName.Today(today), 55.6, -22.0, 30.0, false, false, window)

        assertThat(words("en").adviceDetail(advice, levels)).isEqualTo("Without it the battery runs empty today; the " +
            "minimum is 30%. Set 15 A (3.5 kW), and a charge limit of 100% in the car or the charger.")
    }
}
