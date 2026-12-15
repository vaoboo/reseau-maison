package fr.maison.reseau.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PLOT_TOP = 24.dp
/** Space between the bottom of the plot and the bottom of the chart (88 dp for the 96 dp chart of the phone). */
private val PLOT_BOTTOM_MARGIN = 8.dp

/**
 * Area + line chart of one value per day (null: no measure, a gap in the line), axis from 0 to [top];
 * [axisLabel] sits above the top gridline and the three [dates] (start, middle, end) under the plot.
 * [height]: 96 dp on the phone, taller on the tablet in landscape (V3.3).
 */
@Composable
fun SpeedChart(
    values: List<Double?>,
    top: Double,
    axisLabel: String,
    dates: List<String>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
    curveAlpha: Float = 1f,
) {
    val c = LocalAppColors.current
    val lineColor = c.primary.copy(alpha = curveAlpha)
    val areaColor = c.primaryContainer.copy(alpha = curveAlpha)
    val small = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(height)) {
            Canvas(Modifier.fillMaxWidth().height(height).semantics { this.contentDescription = description }) {
                val topPx = PLOT_TOP.toPx()
                val bottomPx = (height - PLOT_BOTTOM_MARGIN).toPx()
                val grid = 1.dp.toPx()
                listOf(topPx, (topPx + bottomPx) / 2f, bottomPx).forEach {
                    drawLine(c.outlineCard, Offset(0f, it), Offset(size.width, it), grid)
                }
                ChartGeometry.points(values, top, size.width, bottomPx - topPx).forEach { seg ->
                    val pts = seg.map { (x, y) -> Offset(x, topPx + y) }
                    if (pts.size == 1) {
                        drawCircle(lineColor, 3.dp.toPx(), pts[0])
                        return@forEach
                    }
                    val line = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    val area = Path().apply {
                        addPath(line)
                        lineTo(pts.last().x, bottomPx)
                        lineTo(pts[0].x, bottomPx)
                        close()
                    }
                    drawPath(area, areaColor)
                    drawPath(line, lineColor, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Text(axisLabel, Modifier.padding(top = 4.dp), style = small)
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            dates.forEach { Text(it, style = small) }
        }
    }
}
