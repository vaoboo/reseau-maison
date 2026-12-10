package fr.maison.reseau.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.ui.color

@Composable
fun DailyStrip(cells: List<Thresholds.Level>, description: String, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description }) {
        if (cells.isEmpty()) return@Canvas
        val gap = 1.dp.toPx()
        val w = (size.width - gap * (cells.size - 1)) / cells.size
        val r = CornerRadius(minOf(2.dp.toPx(), w / 2f))
        cells.forEachIndexed { i, level ->
            drawRoundRect(level.color(), Offset(i * (w + gap), 0f), Size(w, size.height), r)
        }
    }
}
