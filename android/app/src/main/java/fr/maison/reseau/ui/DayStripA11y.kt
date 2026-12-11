package fr.maison.reseau.ui

/**
 * TalkBack text of a day strip: "60 jours : 57 disponibles, 2 avec coupure, 1 sans mesure".
 * A day in both [down] and [unknown] counts as an outage (it is drawn as one); zero counts are left out.
 */
fun dayStripDescription(days: Int, down: Set<Int>, unknown: Set<Int>): String {
    val d = down.count { it in 0 until days }
    val u = unknown.count { it in 0 until days && it !in down }
    val ok = days - d - u
    val parts = buildList {
        if (ok > 0) add("$ok disponible${if (ok > 1) "s" else ""}")
        if (d > 0) add("$d avec coupure")
        if (u > 0) add("$u sans mesure")
    }
    return "$days jours : " + parts.joinToString(", ")
}
