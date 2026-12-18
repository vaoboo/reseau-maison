package fr.maison.reseau.ui

/** Espace insécable : un nombre reste collé à son unité (VAO-110). */
private const val NBSP = "\u00A0"

/** Word Joiner : aucune césure possible autour du « / » d'une unité de débit (VAO-110). */
private const val WORD_JOINER = "\u2060"

/** « 1 j 9 h » : le nombre et l'unité de durée ne se séparent pas à la police 1,3. */
private val NUMBER_BEFORE_UNIT = Regex("(\\d) (?=(?:s|min|h|j|Mb|Gb|%)(?![\\p{L}]))")

/** « 1 j 9 h », « 5 h 37 » : l'unité reste avec le nombre qui la suit. */
private val UNIT_BEFORE_NUMBER = Regex("(?<=[hj]) (?=\\d)")

/** « 4 Mb/s » : le « s » ne part pas seul après le « / ». */
private val UNIT_AFTER_SLASH = Regex("([MG]b)/(?=s)")

/**
 * Lie à l'affichage les fragments qui ne doivent jamais être coupés (VAO-110) :
 * nombre + unité, unité + nombre d'une durée, et unité de débit après le « / ».
 * Les chaînes produites par [formatDuration] / [formatMbps] restent inchangées.
 */
fun bondUnits(text: String): String =
    text
        .replace(NUMBER_BEFORE_UNIT, "$1$NBSP")
        .replace(UNIT_BEFORE_NUMBER, NBSP)
        .replace(UNIT_AFTER_SLASH, "$1/$WORD_JOINER")
