package fr.maison.reseau.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Hand-drawn 24x24 icons (no icon library). Shapes are the maquette SVG paths (stroke 2, round caps). */
object AppIcons {
    private fun build(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    /** Outline icon from SVG path data strings; [width] is the stroke width. */
    private fun outline(name: String, vararg d: String, width: Float = 2f): ImageVector =
        build(name) {
            d.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }

    val Check: ImageVector by lazy { outline("Check", "M5 12.5 9.5 17 19 7.5", width = 2.4f) }
    val CheckCircle: ImageVector by lazy {
        outline("CheckCircle", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M8 12.5 10.8 15.3 16.5 9.5", width = 1.8f)
    }
    val Warning: ImageVector by lazy { outline("Warning", "M12 4 2.8 19.5h18.4z", "M12 10v4.5M12 17.2v.01") }
    val Lock: ImageVector by lazy {
        outline("Lock", "M7 11h10a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2z", "M8 11V8a4 4 0 0 1 8 0v3")
    }
    val Moon: ImageVector by lazy { outline("Moon", "M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z") }
    // VAO-21: eye of the token field (show/hide), same stroke style as the other icons.
    val Eye: ImageVector by lazy {
        outline("Eye", "M2 12s3.5-6.5 10-6.5S22 12 22 12s-3.5 6.5-10 6.5S2 12 2 12z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    }
    val EyeOff: ImageVector by lazy {
        outline("EyeOff", "M2 12s3.5-6.5 10-6.5S22 12 22 12s-3.5 6.5-10 6.5S2 12 2 12z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M4 4l16 16")
    }
    val Refresh: ImageVector by lazy { outline("Refresh", "M20 12a8 8 0 1 1-2.5-5.8M20 4v5h-5") }
    val MoreVert: ImageVector by lazy {
        build("MoreVert") {
            listOf(5.5f, 12f, 18.5f).forEach { cy ->
                path(fill = SolidColor(Color.Black)) {
                    moveTo(12f, cy - 1.8f)
                    arcToRelative(1.8f, 1.8f, 0f, true, false, 0f, 3.6f)
                    arcToRelative(1.8f, 1.8f, 0f, true, false, 0f, -3.6f)
                    close()
                }
            }
        }
    }
    val ChevronRight: ImageVector by lazy { outline("ChevronRight", "M9.5 6l6 6-6 6") }
    val ExpandMore: ImageVector by lazy { outline("ExpandMore", "m6 9 6 6 6-6") }
    val Back: ImageVector by lazy { outline("Back", "M19 12H5m0 0 6-6m-6 6 6 6") }
    val Home: ImageVector by lazy { outline("Home", "M4 11.5 12 4l8 7.5V20a1 1 0 0 1-1 1h-4.5v-6h-5v6H5a1 1 0 0 1-1-1z") }
    val Chart: ImageVector by lazy { outline("Chart", "M5 20v-8M12 20V4M19 20v-5") }
    val List: ImageVector by lazy {
        outline("List", "M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z", "M8 9h8M8 12h8M8 15h5")
    }
    val Bulb: ImageVector by lazy {
        outline("Bulb", "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z")
    }
    val Sensor: ImageVector by lazy { outline("Sensor", "M10 14.5V5a2 2 0 0 1 4 0v9.5a4 4 0 1 1-4 0z") }
    val Drop: ImageVector by lazy { outline("Drop", "M12 3s6 6.2 6 10.5a6 6 0 0 1-12 0C6 9.2 12 3 12 3z") }
    val Door: ImageVector by lazy { outline("Door", "M6 21V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v17M4 21h16M14.5 12v.01") }
    val Plug: ImageVector by lazy { outline("Plug", "M12 3v8M6.5 6.8a8 8 0 1 0 11 0") }
    val Gear: ImageVector by lazy {
        outline(
            "Gear",
            "M15 12a3 3 0 1 0-6 0a3 3 0 1 0 6 0",
            "M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8",
        )
    }
    // V3.2 entity icons (stroke 1.8).
    val Button: ImageVector by lazy {
        outline("Button", "M4 12a8 8 0 1 0 16 0a8 8 0 1 0-16 0", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0", width = 1.8f)
    }
    val Camera: ImageVector by lazy {
        outline(
            "Camera",
            "M4 8h3l1.5-2h7L17 8h3a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z",
            "M9 13.5a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            width = 1.8f,
        )
    }
    val Person: ImageVector by lazy {
        outline("Person", "M9 7.5a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M5 20a7 7 0 0 1 14 0", width = 1.8f)
    }
    val Bolt: ImageVector by lazy { outline("Bolt", "M13 3 5 13.5h6L10 21l8-10.5h-6z", width = 1.8f) }
    val Bell: ImageVector by lazy {
        outline("Bell", "M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15z", "M10 20.5a2 2 0 0 0 4 0", width = 1.8f)
    }
    val Dot: ImageVector by lazy { outline("Dot", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0", width = 1.8f) }
    val Close: ImageVector by lazy { outline("Close", "M6 6l12 12M18 6 6 18") }
    val Search: ImageVector by lazy { outline("Search", "M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0", "m16 16 4.5 4.5") }
    val Server: ImageVector by lazy {
        outline(
            "Server",
            "M5 13h14a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2z",
            "M7 16.5h.01M11 16.5h.01M8 13V9M16 13V9",
        )
    }
    val Wifi: ImageVector by lazy { outline("Wifi", "M2.5 9a14 14 0 0 1 19 0M5.5 12.5a9.5 9.5 0 0 1 13 0M8.7 16a5 5 0 0 1 6.6 0", "M12 19.3h.01") }
    val Computer: ImageVector by lazy {
        outline("Computer", "M5 4h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M9 20h6M12 16v4")
    }
    val Devices: ImageVector by lazy {
        outline("Devices", "M3 6h12a2 2 0 0 1 2 2v2M3 6v10a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2v-2", "M17 11h3a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-3a1 1 0 0 1-1-1v-6a1 1 0 0 1 1-1z")
    }
    val Router: ImageVector by lazy {
        outline("Router", "M3 15h18a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1z", "M7 18.5h.01M11 18.5h.01M12 15V9M8 11a6 6 0 0 1 8 0M5 8a10 10 0 0 1 14 0")
    }
    // VAO-90 : équipements manquants du catalogue réseau, dessinés à la main (aucune bibliothèque).
    val Phone: ImageVector by lazy {
        outline("Phone", "M8 3h8a1.5 1.5 0 0 1 1.5 1.5v15A1.5 1.5 0 0 1 16 21H8a1.5 1.5 0 0 1-1.5-1.5v-15A1.5 1.5 0 0 1 8 3z", "M11 18h2", width = 1.8f)
    }
    val Tv: ImageVector by lazy {
        outline("Tv", "M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z", "M8 21h8", "M12 18v3", width = 1.8f)
    }
    val Speaker: ImageVector by lazy {
        outline("Speaker", "M6 3h12a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", "M10 7.5a2 2 0 1 0 4 0a2 2 0 1 0-4 0", "M8.5 15.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0", width = 1.8f)
    }
    val Printer: ImageVector by lazy {
        outline("Printer", "M7 8V4h10v4", "M7 20v-4", "M17 20v-4", "M5 8h14a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2z", "M7 16h10v5H7z", "M17.5 11.5h.01", width = 1.8f)
    }
}
