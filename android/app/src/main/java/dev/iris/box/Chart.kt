package dev.iris.box

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Live traffic and request latency share the same fixed-width time axis. */
@Composable
internal fun Chart(series: List<List<Long>>, tints: List<Color>, capacity: Int, empty: String) {
    val divider = colors.outlineVariant
    Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(3.dp)) {
            val maximum = series.maxOf { it.maxOrNull() ?: 0 }.coerceAtLeast(1)
            val w = size.width
            val h = size.height
            for (i in 0..2) {
                val y = h * i / 2
                drawLine(
                    divider,
                    Offset(0f, y),
                    Offset(w, y),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f)),
                )
            }
            series.forEachIndexed { index, values ->
                if (values.isEmpty()) return@forEachIndexed
                val points =
                    values.mapIndexed { i, v ->
                        Offset(
                            w * (capacity - values.size + i) / (capacity - 1),
                            h * (1 - .93f * v / maximum),
                        )
                    }
                val line = Path()
                points.forEachIndexed { i, pt ->
                    if (i == 0) line.moveTo(pt.x, pt.y)
                    else {
                        val prev = points[i - 1]
                        val middle = (prev.x + pt.x) * .5f
                        line.cubicTo(middle, prev.y, middle, pt.y, pt.x, pt.y)
                    }
                }
                val color = tints[index]
                drawPath(line, color, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
                line.lineTo(w, h)
                line.lineTo(points.first().x, h)
                line.close()
                drawPath(line, Brush.verticalGradient(listOf(color.copy(.19f), Color.Transparent)))
                drawCircle(color, 3.dp.toPx(), points.last())
            }
        }
        if (series.all { it.isEmpty() })
            Text(
                empty,
                Modifier.background(colors.surfaceContainerLowest).padding(horizontal = 12.dp),
                style = fonts.bodySmall,
                color = colors.onSurfaceVariant,
            )
    }
}
