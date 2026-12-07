package nl.enadeag.carchargeplanner.android.home

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Optional
import nl.enadeag.carchargeplanner.engine.away.OneOffAwayPeriod
import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.config.ProviderId
import nl.enadeag.carchargeplanner.engine.dashboard.ChargeLevels
import nl.enadeag.carchargeplanner.engine.dashboard.ComingAway
import nl.enadeag.carchargeplanner.engine.plan.GridAdvice
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class DashboardTest {

    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.of(2026, 6, 1)
    private val madeAt = today.atTime(10, 0).atZone(amsterdam)

    private fun dashboard(away: List<OneOffAwayPeriod> = listOf(), gridAdvice: GridAdvice? = null) =
        Dashboard.of(Plans.planned(madeAt, listOf(listOf(), listOf(), listOf()), gridAdvice = gridAdvice), away)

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

    @Test
    fun theGridAdviceIsTheEnginesAndWithoutOneThereIsNone() {
        val advice = GridAdvice(today.plusDays(1), 12.0, 8.0, 7.4, 20.0, Optional.empty(), Optional.empty())
        val shown = dashboard(gridAdvice = advice)

        assertThat(shown.gridAdvice).isEqualTo(shown.view.gridAdvice().orElseThrow())
        assertThat(shown.gridAdvice!!.day().date()).isEqualTo(today.plusDays(1))
        assertThat(shown.gridAdvice!!.energyKwh()).isEqualTo(7.4)
        assertThat(dashboard().gridAdvice).isNull()
    }

    @Test
    fun gridAdviceShowsOnTodaysTabAndNoOther() {
        val advice = GridAdvice(today.plusDays(1), 12.0, 8.0, 7.4, 20.0, Optional.empty(), Optional.empty())
        val shown = dashboard(gridAdvice = advice)

        assertThat(shown.days.map { shown.adviceOn(it) }).containsExactly(shown.gridAdvice, null, null)
    }

    @Test
    fun theBatteryBarsMarkThePlansMinimumAndTargetChargeLevels() {
        assertThat(dashboard().levels).isEqualTo(ChargeLevels(Percent(20.0), Percent(80.0)))
    }

    private fun at(day: LocalDate, time: String) = day.atTime(LocalTime.parse(time)).atZone(amsterdam).toInstant()
}
