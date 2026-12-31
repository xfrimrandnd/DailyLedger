package com.dailyledger.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

private val SERIES = listOf(
    Color(0xFF34D399), Color(0xFF60A5FA), Color(0xFFFBBF24), Color(0xFFF87171),
    Color(0xFFA78BFA), Color(0xFFF472B6), Color(0xFF22D3EE), Color(0xFFA3E635),
)

/** Grouped bars. Tap a group to read its values. */
@Composable
fun BarChart(labels: List<String>, series: List<Pair<Color, List<Long>>>, format: (Long) -> String) {
    var picked by remember(labels) { mutableStateOf<Int?>(null) }
    val max = series.flatMap { it.second }.maxOfOrNull { it }?.coerceAtLeast(1L) ?: 1L
    Canvas(
        Modifier.fillMaxWidth().height(140.dp).pointerInput(labels) {
            detectTapGestures { picked = (it.x / size.width * labels.size).toInt().coerceIn(0, labels.lastIndex) }
        },
    ) {
        val group = size.width / labels.size.coerceAtLeast(1)
        val bar = group * 0.8f / series.size.coerceAtLeast(1)
        series.forEachIndexed { s, (color, values) ->
            values.forEachIndexed { i, value ->
                val h = size.height * (value.coerceAtLeast(0).toFloat() / max)
                drawRect(color, Offset(i * group + group * 0.1f + s * bar, size.height - h), Size(bar, h))
            }
        }
    }
    if (labels.isNotEmpty()) {
        Text("${labels.first()} – ${labels.last()}", style = MaterialTheme.typography.bodySmall)
    }
    picked?.takeIf { it in labels.indices }?.let { i ->
        Text(labels[i] + ": " + series.joinToString(" / ") { format(it.second[i]) })
    }
}

@Composable
fun DonutChart(slices: List<Pair<String, Long>>, format: (Long) -> String) {
    val shown = slices.filter { it.second > 0 }.sortedByDescending { it.second }
    val total = shown.sumOf { it.second }
    if (total <= 0) return
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val side = size.height - 30f
        var start = -90f
        shown.forEachIndexed { i, slice ->
            val sweep = 360f * slice.second / total
            drawArc(
                SERIES[i % SERIES.size], start, sweep, false,
                Offset((size.width - side) / 2, 15f), Size(side, side), style = Stroke(30f),
            )
            start += sweep
        }
    }
    shown.forEachIndexed { i, (label, value) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(SERIES[i % SERIES.size], CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(label, Modifier.weight(1f))
            Text("${format(value)} (${value * 100 / total}%)")
        }
    }
}

@Composable
fun LineChart(labels: List<String>, values: List<Long>, format: (Long) -> String) {
    if (values.size < 2) return
    var picked by remember(labels) { mutableStateOf<Int?>(null) }
    val min = minOf(values.min(), 0L)
    val span = (values.max() - min).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.secondary
    Canvas(
        Modifier.fillMaxWidth().height(120.dp).pointerInput(labels) {
            detectTapGestures { picked = (it.x / size.width * values.size).toInt().coerceIn(0, values.lastIndex) }
        },
    ) {
        val step = size.width / (values.size - 1)
        fun point(i: Int) = Offset(i * step, size.height - size.height * ((values[i] - min).toFloat() / span))
        for (i in 1 until values.size) drawLine(color, point(i - 1), point(i), strokeWidth = 5f)
    }
    Text("${labels.first()} – ${labels.last()}", style = MaterialTheme.typography.bodySmall)
    picked?.takeIf { it in labels.indices }?.let { Text(labels[it] + ": " + format(values[it])) }
}
