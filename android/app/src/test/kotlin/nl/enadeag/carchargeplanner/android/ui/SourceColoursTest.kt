package nl.enadeag.carchargeplanner.android.ui

import nl.enadeag.carchargeplanner.android.ui.home.SourceFigure
import nl.enadeag.carchargeplanner.engine.config.Percent
import nl.enadeag.carchargeplanner.engine.dashboard.EnergySource
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SourceColoursTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun everySourcesTextReachesFourAndAHalfToOneOnItsContainer(dark: Boolean) {
        val colours = SourceColours.of(dark)

        for ((source, pair) in mapOf("solar" to colours.solar, "grid" to colours.grid)) {
            assertThat(contrast(pair.text, pair.container)).`as`("the contrast of %s in %s", source,
                if (dark) "dark" else "light").isGreaterThanOrEqualTo(4.5)
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun theSourcesAreTwoByTwoApartInTheirContainers(dark: Boolean) {
        val colours = SourceColours.of(dark)

        assertThat(colours.solar.container).isNotEqualTo(colours.grid.container)
        assertThat(colours.solar.text).isNotEqualTo(colours.grid.text)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun eachSourceHasItsOwnColours(dark: Boolean) {
        val colours = SourceColours.of(dark)

        assertThat(EnergySource.entries.map { colours.of(it) }).containsExactly(colours.solar, colours.grid)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun aFigureIsDrawnInTheColoursOfItsOwnSource(dark: Boolean) {
        val colours = SourceColours.of(dark)

        assertThat(colours.of(SourceFigure.SolarShare(Percent(92.0)))).isEqualTo(colours.solar)
        assertThat(colours.of(SourceFigure.FromGrid(0.4))).isEqualTo(colours.grid)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun eachInkOfTheChartsIsTheColourOfItsRole(dark: Boolean) {
        val chart = SourceColours.of(dark).chart

        assertThat(ChartInk.entries.associateWith(chart::of)).isEqualTo(mapOf(ChartInk.GROUND to chart.ground,
            ChartInk.TEXT to chart.text, ChartInk.MUTED to chart.muted, ChartInk.GRID_LINE to chart.gridLine,
            ChartInk.SOLAR to chart.solar, ChartInk.SOLAR_AREA to chart.solarArea, ChartInk.CAR to chart.car,
            ChartInk.CAR_AREA to chart.carArea))
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun everyInkOfTheChartsIsAColourOfItsOwn(dark: Boolean) {
        val chart = SourceColours.of(dark).chart

        assertThat(ChartInk.entries.map(chart::of).toSet()).hasSize(ChartInk.entries.size)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun theChartsTextsReachFourAndAHalfToOneAndTheirLinesAndMarksThreeToOneOnTheirGround(dark: Boolean) {
        val chart = SourceColours.of(dark).chart
        val texts = mapOf("text" to chart.of(ChartInk.TEXT), "muted" to chart.of(ChartInk.MUTED))
        val marks = mapOf("solar line" to ChartInk.SOLAR, "window mark" to ChartInk.CAR,
            "baseload line" to ChartInk.MUTED, "now line" to ChartInk.TEXT)
        val ground = chart.of(ChartInk.GROUND)

        texts.forEach { (name, colour) ->
            assertThat(contrast(colour, ground)).`as`("the contrast of %s in %s", name,
                if (dark) "dark" else "light").isGreaterThanOrEqualTo(4.5)
        }
        marks.forEach { (name, ink) ->
            assertThat(contrast(chart.of(ink), ground)).`as`("the contrast of %s in %s", name,
                if (dark) "dark" else "light").isGreaterThanOrEqualTo(3.0)
        }
    }
}
