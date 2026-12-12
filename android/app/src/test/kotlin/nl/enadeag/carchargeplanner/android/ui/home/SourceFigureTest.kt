package nl.enadeag.carchargeplanner.android.ui.home

import java.time.LocalDate
import java.time.ZoneId
import nl.enadeag.carchargeplanner.android.home.Plans
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource
import nl.enadeag.carchargeplanner.engine.plan.Window
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SourceFigureTest {

    private val amsterdam = ZoneId.of("Europe/Amsterdam")
    private val today = LocalDate.of(2026, 6, 1)

    private fun day(windows: List<Window>): DashboardDay {
        val planned = Plans.planned(today.atTime(8, 0).atZone(amsterdam), listOf(windows))
        return planned.dashboard(listOf()).days().single()
    }

    @Test
    fun aDayShowsItsFiguresEachInItsOwnSourcesColoursSolarThenGrid() {
        val day = day(listOf(Plans.window(amsterdam, today, 13, 15, importKwh = 0.69)))

        assertThat(SourceFigure.of(day).map { it.source to it }).containsExactly(
            EnergySource.SOLAR to SourceFigure.SolarShare(day.main().orElseThrow().window().solarSharePct()),
            EnergySource.GRID to SourceFigure.FromGrid(0.69))
    }

    @Test
    fun aDayWithoutAWindowShowsNoFigure() {
        assertThat(SourceFigure.of(day(listOf()))).isEmpty()
    }

    @Test
    fun aWindowThatTakesTooLittleFromTheGridHasNoGridFigure() {
        val day = day(listOf(Plans.window(amsterdam, today, 13, 15, importKwh = 0.049)))

        assertThat(SourceFigure.of(day).map { it.source }).containsExactly(EnergySource.SOLAR)
    }
}
