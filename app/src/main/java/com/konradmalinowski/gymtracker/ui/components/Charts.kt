package com.konradmalinowski.gymtracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.konradmalinowski.gymtracker.domain.APP_LOCALE
import com.konradmalinowski.gymtracker.domain.axisSteps
import com.konradmalinowski.gymtracker.domain.monday
import com.konradmalinowski.gymtracker.domain.short
import com.konradmalinowski.gymtracker.domain.tr
import com.konradmalinowski.gymtracker.domain.trimNumber
import com.konradmalinowski.gymtracker.ui.theme.Numerals
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class ChartPoint(val date: LocalDate, val value: Double)

/** A [goal] is a dashed line, always kept in view. Selected value above the plot; dragging or tapping moves the selection. The latest point is selected at first. */
@Composable
fun LineChart(points: List<ChartPoint>, format: (Double) -> String, description: String, modifier: Modifier = Modifier, goal: Double? = null) {
    if (points.isEmpty()) return
    var picked by remember(points) { mutableStateOf(points.lastIndex) }
    val index = picked.coerceIn(points.indices)
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labels = MaterialTheme.colorScheme.onSurfaceVariant
    val goalColor = MaterialTheme.colorScheme.tertiary
    val measurer = rememberTextMeasurer()
    val low = points.minOf { it.value }
    val high = points.maxOf { it.value }
    val floor = minOf(low, goal ?: low)
    val ceiling = maxOf(high, goal ?: high)
    val pad = if (ceiling == floor) (ceiling * .05).coerceAtLeast(1.0) else (ceiling - floor) * .1
    val bottom = floor - pad
    val span = ceiling + pad - bottom
    val first = points.first().date
    val days = ChronoUnit.DAYS.between(first, points.last().date).coerceAtLeast(1)

    fun x(i: Int, width: Float) = ChronoUnit.DAYS.between(first, points[i].date) / days.toFloat() * width
    fun pick(at: Float, width: Float) {
        picked = points.indices.minBy { kotlin.math.abs(x(it, width) - at) }
    }

    Column(modifier.padding(horizontal = GUTTER)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(format(points[index].value), style = Numerals.large)
            Text(points[index].date.short(), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = labels)
        }
        if (first != points.last().date) Canvas(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(168.dp)
                .semantics {
                    contentDescription = tr("$description. ${if (points.size == 1) "1 entry" else "${points.size} entries"}, from ${format(low)} to ${format(high)}, latest ${format(points.last().value)}.", "$description. Wpisy: ${points.size}, od ${format(low)} do ${format(high)}, ostatni ${format(points.last().value)}.")
                }
                .pointerInput(points) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
                .pointerInput(points) { detectHorizontalDragGestures { change, _ -> pick(change.position.x, size.width.toFloat()) } },
        ) {
            val inset = 6.dp.toPx()
            val width = size.width - inset * 2
            fun point(i: Int) = Offset(inset + x(i, width), size.height - ((points[i].value - bottom) / span * size.height).toFloat())
            for (value in listOf(low, high).distinct()) {
                val y = size.height - ((value - bottom) / span * size.height).toFloat()
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            if (goal != null) {
                val y = size.height - ((goal - bottom) / span * size.height).toFloat()
                drawLine(goalColor, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
                val text = measurer.measure(tr("Goal ${format(goal)}", "Cel ${format(goal)}"), Numerals.small.copy(color = goalColor))
                val above = y - text.size.height - 2.dp.toPx()
                drawText(text, topLeft = Offset(size.width - text.size.width, if (above < 0) y + 2.dp.toPx() else above))
            }
            val path = Path().apply { points.indices.forEach { i -> point(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
            drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (points.size <= 24) points.indices.forEach { drawCircle(line, 2.5.dp.toPx(), point(it)) }
            val selected = point(index)
            drawLine(labels, Offset(selected.x, 0f), Offset(selected.x, size.height), 1.dp.toPx())
            drawCircle(line, 5.dp.toPx(), selected)
            for (value in listOf(low, high).distinct()) {
                val y = size.height - ((value - bottom) / span * size.height).toFloat()
                val text = measurer.measure(format(value), Numerals.small.copy(color = labels))
                drawText(text, topLeft = Offset(0f, if (value == high) y + 2.dp.toPx() else y - text.size.height - 2.dp.toPx()))
            }
        }
        if (first != points.last().date) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                Text(points.first().date.short(), style = MaterialTheme.typography.bodySmall, color = labels)
                Text(points.last().date.short(), style = MaterialTheme.typography.bodySmall, color = labels)
            }
        }
    }
}

data class ChartBar(val label: String, val value: Double)

/** Horizontal lines carry round values, written with [axis]. [average] is a dashed line to hold the bars against. */
@Composable
fun BarChart(
    bars: List<ChartBar>,
    format: (Double) -> String,
    description: String,
    modifier: Modifier = Modifier,
    whole: Boolean = false,
    average: Double? = null,
    axis: (Double) -> String = { trimNumber(it, 1) },
) {
    if (bars.isEmpty()) return
    var picked by remember(bars) { mutableStateOf(bars.indexOfLast { it.value > 0 }.takeIf { it >= 0 } ?: bars.lastIndex) }
    val index = picked.coerceIn(bars.indices)
    val strong = MaterialTheme.colorScheme.primary
    val soft = MaterialTheme.colorScheme.secondary.copy(alpha = .45f)
    val base = MaterialTheme.colorScheme.outlineVariant
    val labels = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val lines = remember(bars, whole) { axisSteps(bars.maxOf { it.value }, whole) }
    val top = lines.lastOrNull() ?: 1.0
    val axisStyle = Numerals.small.copy(color = labels)
    val names = lines.map { measurer.measure(axis(it), axisStyle) }
    val gutter = names.maxOfOrNull { it.size.width }?.let { with(LocalDensity.current) { it + 8.dp.toPx() } } ?: 0f
    fun barAt(x: Float, width: Float) = ((x - gutter) / (width - gutter) * bars.size).toInt().coerceIn(bars.indices)

    Column(modifier.padding(horizontal = GUTTER)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(format(bars[index].value), style = Numerals.large)
            Text(bars[index].label, Modifier.weight(1f).padding(bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = labels)
            if (average != null) Text(tr("average ${axis(average)}", "średnia ${axis(average)}"), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = labels)
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(160.dp)
                .semantics { contentDescription = tr("$description. Highest ${format(bars.maxOf { it.value })}, latest ${format(bars.last().value)}.", "$description. Najwięcej ${format(bars.maxOf { it.value })}, ostatnio ${format(bars.last().value)}.") }
                .pointerInput(bars) { detectTapGestures { picked = barAt(it.x, size.width.toFloat()) } }
                .pointerInput(bars) {
                    detectHorizontalDragGestures { change, _ -> picked = barAt(change.position.x, size.width.toFloat()) }
                },
        ) {
            val head = 8.dp.toPx()
            val plot = size.height - head
            fun y(value: Double) = size.height - (value / top * plot).toFloat()
            lines.forEachIndexed { i, value ->
                drawLine(base, Offset(gutter, y(value)), Offset(size.width, y(value)), 1.dp.toPx())
                drawText(names[i], topLeft = Offset(gutter - 8.dp.toPx() - names[i].size.width, (y(value) - names[i].size.height / 2).coerceAtLeast(0f)))
            }
            val slot = (size.width - gutter) / bars.size
            val width = (slot * .7f).coerceAtMost(40.dp.toPx())
            bars.forEachIndexed { i, bar ->
                val height = (bar.value / top * plot).toFloat()
                if (height > 0) {
                    drawRoundRect(
                        if (i == index) strong else soft,
                        Offset(gutter + slot * i + (slot - width) / 2, size.height - height), Size(width, height),
                        CornerRadius(2.dp.toPx().coerceAtMost(width / 2)),
                    )
                }
            }
            if (average != null) drawLine(labels, Offset(gutter, y(average)), Offset(size.width, y(average)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
            drawLine(base, Offset(gutter, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(start = with(LocalDensity.current) { gutter.toDp() }, top = 4.dp), Arrangement.SpaceBetween) {
            Text(bars.first().label, style = MaterialTheme.typography.bodySmall, color = labels)
            if (bars.size > 1) Text(bars.last().label, style = MaterialTheme.typography.bodySmall, color = labels)
        }
    }
}

@Composable
fun ShareRow(label: String, value: String, fraction: Float) = Column(
    Modifier.padding(horizontal = GUTTER, vertical = 8.dp).semantics(mergeDescendants = true) {},
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    Row {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = Numerals.body)
    }
    Box(Modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.outlineVariant)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(4.dp).background(MaterialTheme.colorScheme.primary))
    }
}

private val monthOnly = DateTimeFormatter.ofPattern("MMM", APP_LOCALE)

/** 53 weeks, newest on the right. [color] returns null for days without data. */
@Composable
fun YearHeatmap(today: LocalDate, description: String, modifier: Modifier = Modifier, color: (LocalDate) -> Color?) {
    val scroll = rememberScrollState(Int.MAX_VALUE)
    val blank = MaterialTheme.colorScheme.surfaceContainerHighest
    val text = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val start = remember(today) { today.monday().minusWeeks(52) }
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = GUTTER)) {
        val cell = 13.dp
        val gap = 3.dp
        Canvas(Modifier.width((cell + gap) * 53).height(18.dp + (cell + gap) * 7).semantics { contentDescription = description }) {
            val step = (cell + gap).toPx()
            val side = cell.toPx()
            val header = 18.dp.toPx()
            var lastLabel = -4
            for (week in 0 until 53) {
                val monday = start.plusWeeks(week.toLong())
                if (monday.dayOfMonth <= 7 && week - lastLabel >= 3 && week < 51) {
                    drawText(measurer.measure(monday.format(monthOnly), text), topLeft = Offset(week * step, 0f))
                    lastLabel = week
                }
                for (day in 0 until 7) {
                    val date = monday.plusDays(day.toLong())
                    if (date > today) break
                    drawRoundRect(color(date) ?: blank, Offset(week * step, header + day * step), Size(side, side), CornerRadius(2.dp.toPx()))
                }
            }
        }
    }
}

@Composable
fun Legend(items: List<Pair<Color, String>>) = Row(
    Modifier.padding(horizontal = GUTTER, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    items.forEach { (color, label) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(12.dp).background(color, MaterialTheme.shapes.extraSmall))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
