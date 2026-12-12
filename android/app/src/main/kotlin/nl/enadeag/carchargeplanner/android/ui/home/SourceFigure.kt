package nl.enadeag.carchargeplanner.android.ui.home

import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource

/** A figure about one energy source, as a day shows it. */
sealed interface SourceFigure {

    /** The source the figure is about, whose colours it is drawn in. */
    val source: EnergySource

    /**
     * How much of the main window's charge is solar.
     *
     * @property share the solar share
     */
    data class SolarShare(val share: Percent) : SourceFigure {
        override val source: EnergySource get() = EnergySource.SOLAR
    }

    /**
     * What the main window takes from the grid.
     *
     * @property kwh the energy, in kWh
     */
    data class FromGrid(val kwh: Double) : SourceFigure {
        override val source: EnergySource get() = EnergySource.GRID
    }

    companion object {

        /**
         * A day's figures by source, each shown in its source's colours.
         *
         * @param day the day
         * @return the main window's solar share, and what the main window takes from the grid when the day shows
         *     it
         */
        fun of(day: DashboardDay): List<SourceFigure> {
            val main = day.main().orElse(null)
            return listOfNotNull(main?.let { SolarShare(it.window().solarSharePct()) },
                main?.gridKwh()?.takeIf { it.isPresent }?.let { FromGrid(it.asDouble) })
        }
    }
}
