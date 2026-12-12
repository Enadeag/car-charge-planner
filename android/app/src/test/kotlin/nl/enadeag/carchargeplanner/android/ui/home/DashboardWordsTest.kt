package nl.enadeag.carchargeplanner.android.ui.home

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import nl.enadeag.carchargeplanner.engine.dashboard.DayName
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/** The dashboard's words that only the drawing shows, so no screen test can read them, in English and Dutch. */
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

    @Test
    fun theScaleSaysThePowerAtTheTopOfTheChartInWholeKilowatts() {
        assertThat(words("en").scale(4.0)).isEqualTo("4 kW")
    }

    @Test
    fun aComingAwayPeriodIsListedByItsDayAndTimes() {
        val period = OneOffAwayPeriod.allDay(today.plusDays(1), amsterdam)
        val away = ComingAway.AllDay(DayName.Tomorrow(today.plusDays(1)), period)

        assertThat(words("en").away(away)).isEqualTo("Tomorrow, all day")
        assertThat(words("nl").away(away)).isEqualTo("Morgen, hele dag")
    }
}
