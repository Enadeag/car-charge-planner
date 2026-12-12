package nl.enadeag.carchargeplanner.android.ui.home

import kotlin.math.max
import nl.enadeag.carchargeplanner.android.ui.ChartInk
import nl.enadeag.carchargeplanner.engine.dashboard.DayChart

/**
 * Where the solar chart's plot lies in the chart, and the hours and power it spans: turns hours and kW into pixels.
 *
 * @property left the plot's left edge in pixels from the chart's left
 * @property top the plot's top edge in pixels from the chart's top
 * @property width the plot's width in pixels, 0 or more
 * @property height the plot's height in pixels, 0 or more
 * @property fromHour the hour at the left edge
 * @property toHour the hour at the right edge, after [fromHour]
 * @property scaleKw the power at the top edge in kW, more than 0
 * @throws IllegalArgumentException when a size is negative, the hours do not run forwards or the scale is not more
 *     than 0
 */
internal data class PlotArea(val left: Float, val top: Float, val width: Float, val height: Float,
    val fromHour: Double, val toHour: Double, val scaleKw: Double) {

    init {
        if (!(width >= 0 && height >= 0)) {
            throw IllegalArgumentException("a plot cannot have a negative size, not $width by $height")
        }
        if (!(toHour > fromHour)) {
            throw IllegalArgumentException("a plot's hours must run forwards, not $fromHour to $toHour")
        }
        if (!(scaleKw > 0)) {
            throw IllegalArgumentException("a plot's scale must be more than 0 kW, not $scaleKw")
        }
    }

    /** The bottom edge, where the power is 0, in pixels from the chart's top. */
    val bottom: Float get() = top + height

    /** The right edge, in pixels from the chart's left. */
    val right: Float get() = left + width

    /**
     * @param hour the hour from the start of the day; one outside the plot's hours goes on its nearest edge
     * @return pixels from the chart's left
     */
    fun x(hour: Double): Float = left + width * ((hour.coerceIn(fromHour, toHour) - fromHour) / (toHour - fromHour))
        .toFloat()

    /**
     * @param kw the power in kW; below 0 goes on the bottom edge and above the scale on the top edge
     * @return pixels from the chart's top
     */
    fun y(kw: Double): Float = bottom - height * (kw.coerceIn(0.0, scaleKw) / scaleKw).toFloat()
}

/**
 * @property hour the hour from the start of the day
 * @property kw the power in kW
 */
internal data class CurvePoint(val hour: Double, val kw: Double)

/**
 * The solar curve's outline in hours and kW: it passes through the middle of each step at its power, and starts and
 * ends at 0 so it closes into an area.
 *
 * @param steps the forecast steps in time order; may be empty
 * @param fromHour the first hour shown; the outline does not start before it
 * @param toHour the last hour shown, after [fromHour]; the outline does not end after it
 * @return 0 at the first step's start, each step's middle, 0 at the last step's end; without steps a flat line at 0
 *     over the hours shown
 */
internal fun curveOf(steps: List<DayChart.Step>, fromHour: Double, toHour: Double): List<CurvePoint> {
    if (steps.isEmpty()) {
        return listOf(CurvePoint(fromHour, 0.0), CurvePoint(toHour, 0.0))
    }
    return listOf(CurvePoint(max(fromHour, steps.first().startHour()), 0.0)) +
        steps.map { CurvePoint(it.midHour.coerceIn(fromHour, toHour), it.kw()) } +
        CurvePoint(minOf(toHour, steps.last().endHour()), 0.0)
}

/** The middle of a step, where the curve passes through its power. */
private val DayChart.Step.midHour: Double get() = (startHour() + endHour()) / 2

/**
 * @property left the label's left edge in pixels from the chart's left
 * @property width the label's width in pixels
 */
internal data class PlacedTick(val tick: DayChart.Tick, val left: Float, val width: Float)

/** Which ticks the time axis marks, so that their labels never overlap, however large the font or small the chart. */
internal object TimeAxis {

    /** The clock hours between two ticks, densest first; every third hour as on the desktop. */
    val EVERY_HOURS = listOf(3, 6, 12)

    /**
     * The densest ticks whose labels fit side by side: every third hour, or fewer when the labels are wide, as at a
     * large font size or on a narrow chart. Each label is centred under its hour, but kept within the plot's width,
     * as on the desktop.
     *
     * @param chart the day's chart, with every whole hour as a tick
     * @param plot where the plot lies; the labels stay between its left and right edges when they fit there
     * @param gap the least room between two labels in pixels
     * @param labelWidth the width of a tick's label in pixels
     * @return the ticks to mark, in time order; when even every twelfth hour does not fit, as many of those as fit
     *     from the left
     */
    fun fit(chart: DayChart, plot: PlotArea, gap: Float, labelWidth: (DayChart.Tick) -> Float): List<PlacedTick> {
        for (every in EVERY_HOURS) {
            val placed = ticksEvery(chart, every).map { place(it, plot, labelWidth(it)) }
            if (placed.zipWithNext().all { (one, next) -> fits(one, next, gap) }) {
                return placed
            }
        }
        val kept = mutableListOf<PlacedTick>()
        ticksEvery(chart, EVERY_HOURS.last()).map { place(it, plot, labelWidth(it)) }.forEach { tick ->
            if (kept.isEmpty() || fits(kept.last(), tick, gap)) {
                kept += tick
            }
        }
        return kept
    }

    /**
     * @param chart the day's chart, with every whole hour as a tick
     * @param hours the clock hours between two ticks, more than 0
     * @return the ticks whose clock hour is a multiple of [hours], in time order
     */
    private fun ticksEvery(chart: DayChart, hours: Int): List<DayChart.Tick> =
        chart.ticks().filter { it.clockHour() % hours == 0 }

    private fun place(tick: DayChart.Tick, plot: PlotArea, labelWidth: Float) = PlacedTick(tick,
        (plot.x(tick.hour()) - labelWidth / 2).coerceIn(plot.left, max(plot.left, plot.right - labelWidth)), labelWidth)

    private fun fits(one: PlacedTick, next: PlacedTick, gap: Float) = one.left + one.width + gap <= next.left
}

/**
 * @property x pixels from the drawing's left
 * @property y pixels from the drawing's top
 */
internal data class Point(val x: Float, val y: Float)

/** A shape of a chart's drawing, in pixels, in one of the charts' colours. */
internal sealed interface Shape {

    val ink: ChartInk

    /**
     * @property width its width in pixels
     */
    data class Line(val from: Point, val to: Point, override val ink: ChartInk, val width: Float,
        val dashed: Boolean = false, val round: Boolean = false) : Shape

    /**
     * @property width its width in pixels
     * @property height its height in pixels
     * @property corner the radius of its round corners in pixels; 0 for square ones
     * @property outline the width of its outline in pixels; null when it is filled
     */
    data class Rect(val left: Float, val top: Float, val width: Float, val height: Float,
        override val ink: ChartInk, val corner: Float = 0f, val outline: Float? = null) : Shape

    /**
     * @property points its corners in order
     * @property outline the width of its outline in pixels; null when it is filled
     */
    data class Area(val points: List<Point>, override val ink: ChartInk, val outline: Float? = null) : Shape
}

/**
 * The solar chart's drawing, as the desktop's: the grid, the charge windows, the solar curve, the baseload's line and
 * "now", in the order they are drawn, and where its words go.
 *
 * @property shapes what is drawn, in order, under the words
 * @property nowAt the top left of "now"; null when the chart has no now
 */
internal data class SolarDrawing(val plot: PlotArea, val shapes: List<Shape>, val ticks: List<PlacedTick>,
    val tickTop: Float, val scaleAt: Point, val zeroAt: Point, val nowAt: Point?) {

    companion object {

        /** The room between the words and the plot, and half the least room between two labels of the axis. */
        private const val GAP_DP = 4f

        private const val CURVE_DP = 2f

        private const val WINDOW_MARK_DP = 4f

        /** The width of the dashed lines: the baseload and now. */
        private const val DASHED_DP = 1.5f

        /** The width of the grid's lines, in pixels: a hairline. */
        private const val GRID_PX = 1f

        /**
         * @param width the chart's width in pixels, 0 or more
         * @param height the chart's height in pixels, 0 or more
         * @param dp the pixels in a dp, more than 0
         * @param lineHeight the height of a line of the axis's words in pixels
         * @param scaleWidth the width of the scale's words, such as "4 kW", in pixels
         * @param zeroWidth the width of the 0 at the foot of the scale in pixels
         * @param nowWidth the width of "now" in pixels
         * @param tickWidth the width of a tick's label in pixels
         * @return the drawing; the plot is as wide as the chart leaves beside the scale's words, and as high as it
         *     leaves above the axis's labels
         */
        fun of(chart: DayChart, width: Float, height: Float, dp: Float, lineHeight: Float, scaleWidth: Float,
            zeroWidth: Float, nowWidth: Float, tickWidth: (DayChart.Tick) -> Float): SolarDrawing {
            val gap = GAP_DP * dp
            val left = max(scaleWidth, zeroWidth) + gap
            val plot = PlotArea(left, lineHeight / 2, max(0f, width - left - gap),
                max(0f, height - lineHeight * 1.5f - gap), chart.fromHour(), chart.toHour(), chart.scaleKw())
            val grid = listOf(chart.scaleKw(), chart.scaleKw() / 2, 0.0).map {
                Shape.Line(Point(plot.left, plot.y(it)), Point(plot.right, plot.y(it)), ChartInk.GRID_LINE, GRID_PX)
            }
            val windows = chart.windows().flatMap {
                val start = plot.x(it.startHour())
                val end = plot.x(it.endHour())
                listOf(Shape.Rect(start, plot.top, end - start, plot.height, ChartInk.CAR_AREA),
                    Shape.Line(Point(start, plot.bottom), Point(end, plot.bottom), ChartInk.CAR, WINDOW_MARK_DP * dp,
                        round = true))
            }
            val curve = curveOf(chart.steps(), chart.fromHour(), chart.toHour())
                .map { Point(plot.x(it.hour), plot.y(it.kw)) }
            val baseloadY = plot.y(chart.baseloadKw())
            val baseload = Shape.Line(Point(plot.left, baseloadY), Point(plot.right, baseloadY), ChartInk.MUTED,
                DASHED_DP * dp, dashed = true)
            val nowX = chart.now().orElse(null)?.let { plot.x(it.hour()) }
            val now = nowX?.let {
                Shape.Line(Point(it, plot.top), Point(it, plot.bottom), ChartInk.TEXT, DASHED_DP * dp, dashed = true)
            }
            val shapes = grid + windows + Shape.Area(curve, ChartInk.SOLAR_AREA) +
                Shape.Area(curve, ChartInk.SOLAR, CURVE_DP * dp) + baseload + listOfNotNull(now)
            return SolarDrawing(plot, shapes, TimeAxis.fit(chart, plot, gap * 2, tickWidth), plot.bottom + gap,
                Point(0f, plot.top - lineHeight / 2), Point(0f, plot.bottom - lineHeight / 2),
                nowX?.let { Point(minOf(it + gap / 2, plot.right - nowWidth), plot.top) })
        }
    }
}
