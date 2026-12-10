package fr.maison.reseau.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import fr.maison.reseau.Range
import fr.maison.reseau.ui.formatMbps

/** Average line with a light min..max band; one series value per day (null: no measure that day). */
@Composable
fun SpeedChart(series: List<Range?>, summary: Range?, firstDate: String, lastDate: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val lo = series.mapNotNull { it?.min }.minOrNull() ?: 0.0
    val hi = series.mapNotNull { it?.max }.maxOrNull() ?: 0.0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.weight(1f).height(140.dp)) {
                val n = series.size
                val band = color.copy(alpha = 0.18f)
                ChartGeometry.segments(series.map { it?.max }).forEach { upper ->
                    val lower = series.mapIndexedNotNull { i, r -> r?.min?.let { i to it } }
                        .filter { (i, _) -> upper.any { it.first == i } }
                    if (upper.size > 1 && lower.size == upper.size) {
                        val p = Path()
                        upper.forEachIndexed { k, (i, v) ->
                            val x = ChartGeometry.scaleX(i, n, size.width)
                            val y = ChartGeometry.scaleY(v, lo, hi, size.height)
                            if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
                        }
                        lower.asReversed().forEach { (i, v) ->
                            p.lineTo(ChartGeometry.scaleX(i, n, size.width), ChartGeometry.scaleY(v, lo, hi, size.height))
                        }
                        p.close()
                        drawPath(p, band)
                    }
                }
                ChartGeometry.segments(series.map { it?.avg }).forEach { seg ->
                    val pts = seg.map { (i, v) ->
                        Offset(ChartGeometry.scaleX(i, n, size.width), ChartGeometry.scaleY(v, lo, hi, size.height))
                    }
                    if (pts.size == 1) drawCircle(color, 3.dp.toPx(), pts[0])
                    else drawPath(Path().apply {
                        moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }, color, style = Stroke(2.dp.toPx()))
                }
            }
            Column(Modifier.width(72.dp), horizontalAlignment = Alignment.End) {
                Text(formatMbps(summary?.avg), style = MaterialTheme.typography.titleSmall, color = color)
                Text(formatMbps(summary?.min), style = MaterialTheme.typography.labelSmall)
                Text(formatMbps(summary?.max), style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(firstDate, style = MaterialTheme.typography.labelSmall)
            Text(lastDate, style = MaterialTheme.typography.labelSmall)
        }
    }
}
