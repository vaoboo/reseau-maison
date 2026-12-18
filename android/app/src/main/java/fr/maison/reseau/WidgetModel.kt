package fr.maison.reseau

import fr.maison.reseau.ui.HealthScore

enum class WidgetKind { Ok, Down, Unknown }

/** Texte du widget (VAO-93) : 2×1 = résumé seul ; 4×2 = noms max 3 + « +N autre(s) » + score. */
data class WidgetText(
    val kind: WidgetKind,
    val title: String,
    val scoreText: String,
    val lines: List<String>,
    val moreText: String?,
    val timeText: String,
)

fun widgetText(health: HealthScore?, downNames: List<String>, reachable: Boolean, configured: Boolean, timeLabel: String, compact: Boolean = false): WidgetText {
    val time = "lu à $timeLabel"
    if (!configured || !reachable || health == null) {
        return WidgetText(WidgetKind.Unknown, "État inconnu", "—", emptyList(), null, time)
    }
    if (downNames.isEmpty()) {
        return WidgetText(WidgetKind.Ok, "Maison OK", health.score.toString(), emptyList(), null, time)
    }
    val title = if (downNames.size == 1) "1 en coupure" else "${downNames.size} en coupure"
    if (compact) return WidgetText(WidgetKind.Down, title, health.score.toString(), emptyList(), null, time)
    val shown = downNames.take(3)
    val rest = downNames.size - shown.size
    val more = when {
        rest <= 0 -> null
        rest == 1 -> "+1 autre"
        else -> "+$rest autres"
    }
    return WidgetText(WidgetKind.Down, title, health.score.toString(), shown, more, time)
}
