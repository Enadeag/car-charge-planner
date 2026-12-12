package nl.enadeag.carchargeplanner.android.ui.notify

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import nl.enadeag.carchargeplanner.android.notify.NoticePlan
import nl.enadeag.carchargeplanner.engine.config.Phases
import nl.enadeag.carchargeplanner.engine.notify.Announcement
import nl.enadeag.carchargeplanner.engine.notify.Notice
import nl.enadeag.carchargeplanner.engine.plan.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The notifications' words, from the app's real texts in English and Dutch; 7 June 2026 is a Sunday, in summer time in
 * Amsterdam (UTC+2).
 */
@RunWith(AndroidJUnit4::class)
class NoticeWordsTest {

    private val amsterdam = ZoneId.of("Europe/Amsterdam")

    /** 11:15 to 14:30 in Amsterdam, 10 A at 2.3 kW, 7.3 kWh of solar and 0.6 from the grid: 92% solar. */
    private val window = Window(Instant.parse("2026-06-07T09:15:00Z"), Instant.parse("2026-06-07T12:30:00Z"), 10,
        2.3, 7.3, 0.6)

    private fun words(language: String, twentyFour: Boolean = true): NoticeWords {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val locale = Locale.forLanguageTag(language)
        val resources = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }).resources
        return NoticeWords(resources, locale, twentyFour)
    }

    /** A notice's words with what its plan shows on a locked screen, as the notifications ask them. */
    private fun NoticeWords.of(notice: Notice): NoticeText = of(notice, NoticePlan.of(notice).lockScreen)

    private fun solar(phases: Phases = Phases.ONE) = Announcement(window, amsterdam, phases)

    /** The text with the narrow spaces that some clocks put before AM and PM made plain ones. */
    private fun plain(text: String) = text.replace(' ', ' ').replace(' ', ' ')

    @Test
    fun aSolarWindowSaysItsTimesInWordsWhatToSetTheEnergyAndTheSolarShare() {
        assertThat(words("en").of(solar())).isEqualTo(NoticeText("Charge window 11:15 to 14:30",
            "Set the charge current to 10 A (2.3 kW) in your charger's app. About 7.9 kWh, 92% solar.",
            "Charge window soon"))
    }

    @Test
    fun inDutchASolarWindowHasTheGlossarysWordsAndADecimalComma() {
        assertThat(words("nl").of(solar())).isEqualTo(NoticeText("Laadvenster 11:15 tot 14:30",
            "Stel in de app van je laadpaal de laadstroom in op 10 A (2,3 kW). Ongeveer 7,9 kWh, 92% zonnestroom.",
            "Laadvenster binnenkort"))
    }

    @Test
    fun onA12HourClockTheTimesFollowIt() {
        val text = words("en", twentyFour = false).of(solar())

        assertThat(plain(text.title)).isEqualTo("Charge window 11:15 AM to 2:30 PM")
    }

    @Test
    fun onThreePhasesTheCurrentIsPerPhase() {
        assertThat(words("en").of(solar(Phases.THREE)).body)
            .startsWith("Set the charge current to 10 A per phase (2.3 kW)")
        assertThat(words("nl").of(solar(Phases.THREE)).body)
            .startsWith("Stel in de app van je laadpaal de laadstroom in op 10 A per fase (2,3 kW)")
    }

    @Test
    fun aWindowOverTheClocksGoingBackIsToldOnTheHomesClock() {
        // 25 October 2026: at 03:00 summer time the clocks go back to 02:00
        val overTheChange = Window(Instant.parse("2026-10-25T00:30:00Z"), Instant.parse("2026-10-25T02:30:00Z"), 6,
            1.4, 2.8, 0.0)
        val notice = Announcement(overTheChange, amsterdam, Phases.ONE)

        assertThat(Duration.between(overTheChange.start(), overTheChange.end())).isEqualTo(Duration.ofHours(2))
        assertThat(words("en").of(notice).title).isEqualTo("Charge window 02:30 to 03:30")
    }

    @Test
    fun theProblemsNotificationSaysTheForecastIsNotUpdatedAndWhereTheDetailsAre() {
        assertThat(words("en").problems()).isEqualTo(NoticeText("Forecast not updated",
            "The forecast could not be updated. Open the app for details.", "Forecast not updated"))
        assertThat(words("nl").problems()).isEqualTo(NoticeText("Voorspelling niet vernieuwd",
            "De voorspelling kon niet worden vernieuwd. Open de app voor details.", "Voorspelling niet vernieuwd"))
    }
}
