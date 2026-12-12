package nl.enadeag.carchargeplanner.android.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import nl.enadeag.carchargeplanner.android.R
import nl.enadeag.carchargeplanner.android.ui.LocalSourceColours
import nl.enadeag.carchargeplanner.android.ui.SourceColours
import nl.enadeag.carchargeplanner.engine.dashboard.DashboardDay

/** The tick labels the chart's time axis shows, for the tests: what is drawn has no semantics of its own. */
internal val AxisLabels = SemanticsPropertyKey<List<String>>("AxisLabels")
private var SemanticsPropertyReceiver.axisLabels by AxisLabels

/** The least height of the chart, so that a narrow column still shows its curve. */
private val MIN_CHART_HEIGHT = 160.dp

/**
 * A day's solar chart, as the desktop's: the expected solar power as an amber area, the baseload as a dashed line,
 * the charge windows as green bands with a mark on the axis, and "now" on today; a legend in words above it and the
 * same facts in a sentence under it, so the windows and now are told in words as well as in colour. It takes the
 * column's width, half as high but never lower than a minimum. The colours are fixed, on a ground of their own.
 */
@Composable
internal fun SolarCard(day: DashboardDay, words: DashboardWords) {
    val colours = LocalSourceColours.current.chart
    ChartCard(colours) {
        Text(stringResource(R.string.chart_heading), style = MaterialTheme.typography.titleMedium)
        Legend(colours)
        SolarCanvas(day, words, colours)
        Text(words.chart(day), style = MaterialTheme.typography.bodyMedium)
    }
}

/** A card in the charts' fixed colours, whose contrast is checked, rather than the wallpaper's. */
@Composable
private fun ChartCard(colours: SourceColours.Chart, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = colours.ground,
        contentColor = colours.text)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(colours: SourceColours.Chart) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LegendEntry(stringResource(R.string.chart_legend_solar), colours) { swatch(colours.solar) }
        LegendEntry(stringResource(R.string.chart_legend_house), colours) {
            dashed(colours.muted, Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
        }
        LegendEntry(stringResource(R.string.chart_legend_window), colours) { swatch(colours.car) }
    }
}

@Composable
private fun LegendEntry(text: String, colours: SourceColours.Chart, sign: DrawScope.() -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(14.dp), onDraw = sign)
        Text(text, style = MaterialTheme.typography.labelMedium, color = colours.muted)
    }
}

/** The drawing of the chart, measured to the column: the labels of the axis are those that fit side by side. */
@Composable
private fun SolarCanvas(day: DashboardDay, words: DashboardWords, colours: SourceColours.Chart) {
    LeftToRight {
        SolarPlot(day, words, colours)
    }
}

@Composable
private fun SolarPlot(day: DashboardDay, words: DashboardWords, colours: SourceColours.Chart) {
    val chart = day.chart()
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.typography.labelSmall.copy(color = colours.muted)
    val nowStyle = axis.copy(color = colours.text)
    val nowText = stringResource(R.string.chart_now)
    val scale = remember(measurer, axis, chart, words) { measurer.measure(words.scale(chart.scaleKw()), axis) }
    val zero = remember(measurer, axis, words) { measurer.measure(words.whole(0.0), axis) }
    val now = remember(measurer, nowStyle, nowText) { measurer.measure(nowText, nowStyle) }
    val labels = remember(measurer, axis, chart, words) {
        chart.ticks().associateWith { measurer.measure(words.tick(it), axis) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val height = max(maxWidth / 2, MIN_CHART_HEIGHT)
        val width = constraints.maxWidth.toFloat()
        val heightPx = with(density) { height.toPx() }
        val drawing = remember(chart, width, heightPx, density.density, scale, zero, now, labels) {
            SolarDrawing.of(chart, width, heightPx, density.density, scale.size.height.toFloat(),
                scale.size.width.toFloat(), zero.size.width.toFloat(), now.size.width.toFloat()) {
                labels.getValue(it).size.width.toFloat()
            }
        }
        Spacer(Modifier.fillMaxWidth().height(height).semantics {
            axisLabels = drawing.ticks.map { words.tick(it.tick) }
        }.drawn(drawing.shapes, colours) {
            drawing.nowAt?.let { drawText(now, topLeft = it.offset) }
            drawText(scale, topLeft = drawing.scaleAt.offset)
            drawText(zero, topLeft = drawing.zeroAt.offset)
            drawing.ticks.forEach { drawText(labels.getValue(it.tick), topLeft = Offset(it.left, drawing.tickTop)) }
        })
    }
}

/**
 * The chart's drawing runs left to right in every language, as its hours do, so the words placed over it are too.
 */
@Composable
private fun LeftToRight(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}

/**
 * Draws the shapes in the charts' colours, then what [over] adds; the paths and the dashes are made once per size
 * and set of shapes, not per frame.
 *
 * @param shapes what to draw, in order
 * @return the modifier that draws them behind its content
 */
internal fun Modifier.drawn(shapes: List<Shape>, colours: SourceColours.Chart, over: DrawScope.() -> Unit = {}) =
    drawWithCache {
        val dash = dashes()
        val steps = shapes.map { shape -> step(shape, colours.of(shape.ink), dash) }
        onDrawBehind {
            steps.forEach { it() }
            over()
        }
    }

/** How a shape is drawn, with its path made once. */
private fun step(shape: Shape, colour: Color, dash: PathEffect): DrawScope.() -> Unit = when (shape) {
    is Shape.Line -> {
        val cap = if (shape.round) StrokeCap.Round else StrokeCap.Butt
        val effect = if (shape.dashed) dash else null
        val draw: DrawScope.() -> Unit = {
            drawLine(colour, shape.from.offset, shape.to.offset, shape.width, cap, effect)
        }
        draw
    }
    is Shape.Rect -> {
        val style = styleOf(shape.outline)
        val draw: DrawScope.() -> Unit = {
            drawRoundRect(colour, Offset(shape.left, shape.top), Size(shape.width, shape.height),
                CornerRadius(shape.corner), style)
        }
        draw
    }
    is Shape.Area -> {
        val path = Path().apply {
            shape.points.forEachIndexed { index, point ->
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            close()
        }
        val style = styleOf(shape.outline)
        val draw: DrawScope.() -> Unit = { drawPath(path, colour, style = style) }
        draw
    }
}

private fun styleOf(outline: Float?): DrawStyle = outline?.let { Stroke(it) } ?: Fill

private val Point.offset: Offset get() = Offset(x, y)

private fun Density.dashes() = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()))

private fun DrawScope.swatch(colour: Color) =
    drawRoundRect(colour, cornerRadius = CornerRadius(2.dp.toPx()))

private fun DrawScope.dashed(colour: Color, from: Offset, to: Offset) =
    drawLine(colour, from, to, 1.5.dp.toPx(), pathEffect = dashes())
