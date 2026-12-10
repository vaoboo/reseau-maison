package fr.maison.reseau.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Hand-drawn 24x24 outline icons (no material-icons-extended dependency). */
object AppIcons {
    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    val Home: ImageVector by lazy {
        icon("Home") {
            moveTo(3f, 11f); lineTo(12f, 4f); lineTo(21f, 11f)
            moveTo(5f, 10f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 10f)
            moveTo(10f, 20f); lineTo(10f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
        }
    }
    val Chart: ImageVector by lazy {
        icon("Chart") {
            moveTo(4f, 4f); lineTo(4f, 20f); lineTo(20f, 20f)
            moveTo(8f, 16f); lineTo(8f, 11f)
            moveTo(12f, 16f); lineTo(12f, 7f)
            moveTo(16f, 16f); lineTo(16f, 13f)
        }
    }
    val List: ImageVector by lazy {
        icon("List") {
            moveTo(9f, 6f); lineTo(20f, 6f)
            moveTo(9f, 12f); lineTo(20f, 12f)
            moveTo(9f, 18f); lineTo(20f, 18f)
            moveTo(4f, 6f); lineTo(5f, 6f)
            moveTo(4f, 12f); lineTo(5f, 12f)
            moveTo(4f, 18f); lineTo(5f, 18f)
        }
    }
    val Gear: ImageVector by lazy {
        icon("Gear") {
            // Hub circle
            moveTo(15f, 12f)
            arcTo(3f, 3f, 0f, true, true, 9f, 12f)
            arcTo(3f, 3f, 0f, true, true, 15f, 12f)
            // Teeth
            moveTo(12f, 2.5f); lineTo(12f, 5f)
            moveTo(12f, 19f); lineTo(12f, 21.5f)
            moveTo(2.5f, 12f); lineTo(5f, 12f)
            moveTo(19f, 12f); lineTo(21.5f, 12f)
            moveTo(5.3f, 5.3f); lineTo(7.1f, 7.1f)
            moveTo(16.9f, 16.9f); lineTo(18.7f, 18.7f)
            moveTo(5.3f, 18.7f); lineTo(7.1f, 16.9f)
            moveTo(16.9f, 7.1f); lineTo(18.7f, 5.3f)
        }
    }
    val Wifi: ImageVector by lazy {
        icon("Wifi") {
            moveTo(2f, 9f); curveTo(7f, 4.5f, 17f, 4.5f, 22f, 9f)
            moveTo(5f, 12.5f); curveTo(9f, 9f, 15f, 9f, 19f, 12.5f)
            moveTo(8.5f, 16f); curveTo(10.5f, 14.3f, 13.5f, 14.3f, 15.5f, 16f)
            moveTo(12f, 19.5f); lineTo(12f, 19.6f)
        }
    }
    val Server: ImageVector by lazy {
        icon("Server") {
            moveTo(4f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(4f, 10f); close()
            moveTo(4f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(4f, 20f); close()
            moveTo(8f, 7f); lineTo(8.1f, 7f)
            moveTo(8f, 17f); lineTo(8.1f, 17f)
        }
    }
    val Plug: ImageVector by lazy {
        icon("Plug") {
            moveTo(9f, 3f); lineTo(9f, 8f)
            moveTo(15f, 3f); lineTo(15f, 8f)
            moveTo(6f, 8f); lineTo(18f, 8f); lineTo(18f, 12f)
            curveTo(18f, 15.3f, 15.3f, 18f, 12f, 18f)
            curveTo(8.7f, 18f, 6f, 15.3f, 6f, 12f); close()
            moveTo(12f, 18f); lineTo(12f, 22f)
        }
    }
    val Back: ImageVector by lazy {
        icon("Back") {
            moveTo(20f, 12f); lineTo(4f, 12f)
            moveTo(10f, 6f); lineTo(4f, 12f); lineTo(10f, 18f)
        }
    }
    val Search: ImageVector by lazy {
        icon("Search") {
            moveTo(17f, 10f)
            arcTo(7f, 7f, 0f, true, true, 3f, 10f)
            arcTo(7f, 7f, 0f, true, true, 17f, 10f)
            moveTo(15f, 15f); lineTo(21f, 21f)
        }
    }
    val VpnKey: ImageVector by lazy {
        icon("VpnKey") {
            moveTo(11f, 8f)
            arcTo(4f, 4f, 0f, true, true, 3f, 8f)
            arcTo(4f, 4f, 0f, true, true, 11f, 8f)
            moveTo(10f, 11f); lineTo(21f, 22f)
            moveTo(16f, 17f); lineTo(19f, 14f)
            moveTo(13f, 14f); lineTo(16f, 11f)
        }
    }
}
