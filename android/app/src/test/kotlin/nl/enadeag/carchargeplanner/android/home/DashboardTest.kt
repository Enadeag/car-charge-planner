package nl.enadeag.carchargeplanner.android.home

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod
import nl.enadeag.carchargeplanner.engine.config.ProviderId
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class DashboardTest {

    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.of(2026, 6, 1)
    private val madeAt = today.atTime(10, 0).atZone(amsterdam)

    private fun dashboard(away: List<OneOffAwayPeriod> = listOf()) =
        Dashboard.of(Plans.planned(madeAt, listOf(listOf(), listOf(), listOf())), away)

    @Test
    fun theAwayPeriodsAndFooterAreThoseOfTheEnginesDashboard() {
        val period = OneOffAwayPeriod.allDay(today.plusDays(1), amsterdam)
        val shown = dashboard(listOf(period))

        assertThat(shown.away).isEqualTo(shown.view.away()).isNotEmpty()
        assertThat(shown.footer).isEqualTo(shown.view.footer())
        assertThat(shown.describe(period)).isEqualTo(shown.view.describe(period))
    }

    @Test
    fun theStoredAwayPeriodsAsTheyAreNowMakeTheEnginesDashboardAgainFromTheKeptPlan() {
        val shown = dashboard()
        val period = OneOffAwayPeriod(at(today.plusDays(2), "09:00"), at(today.plusDays(2), "12:00"))

        val changed = shown.withAway(listOf(period))

        assertThat(changed.view).isEqualTo(shown.planned.dashboard(listOf(period)))
        assertThat(changed.away).isEqualTo(listOf(ComingAway.describe(period, amsterdam, today)))
    }

    @Test
    fun aPlanWithoutDaysIsNoDashboard() {
        assertThatThrownBy { Dashboard.of(Plans.planned(madeAt, listOf()), listOf()) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun theProvidersThatRefusedTheirKeyAreNamedInTheOrderTheyWereAskedAndNoneWithout() {
        val source = Plans.source(madeAt.toInstant(), keyRefusedBy = listOf(ProviderId("open-meteo"),
            ProviderId("forecast-solar")))
        val names = mapOf("open-meteo" to "Open-Meteo", "forecast-solar" to "Forecast.Solar")

        val refused = Dashboard.of(Plans.planned(madeAt, listOf(listOf()), source = source), listOf()) {
            names.getValue(it.value())
        }

        assertThat(refused.keyRefusedBy).containsExactly("Open-Meteo", "Forecast.Solar")
        assertThat(dashboard().keyRefusedBy).isEmpty()
    }

    @Test
    fun withoutTheirNamesTheProvidersThatRefusedTheirKeyAreNamedByTheirIds() {
        val source = Plans.source(madeAt.toInstant(), keyRefusedBy = listOf(ProviderId("open-meteo")))

        assertThat(Dashboard.of(Plans.planned(madeAt, listOf(listOf()), source = source), listOf()).keyRefusedBy)
            .containsExactly("open-meteo")
    }

    private fun at(day: LocalDate, time: String) = day.atTime(LocalTime.parse(time)).atZone(amsterdam).toInstant()
}
