package fr.maison.reseau.ui

/**
 * VAO-66 (revue G1) : sous-titre complet de la rangée Scan de l'Accueil — synthèse
 * réseau puis, quand /status la fournit, l'état de l'agent ([agentStatusText],
 * VAO-55) en forme courte (« Agent : en ligne · il y a 18 s »). Chaque syntagme
 * est lié par des espaces insécables (R1/R2, comme VAO-68 pour les décomptes) :
 * le retour à la ligne ne peut couper ni le syntagme compté (« 41 appareils
 * connectés »), ni l'état (« en ligne »), ni « il y a … » (durée comprise), ni
 * laisser un mot orphelin seul sur la deuxième ligne. Sans texte agent (agent
 * plus ancien), seule la synthèse réseau, liée, est rendue.
 */
fun scanRowSubtitle(networkSummary: String, agentText: String?): String {
    val network = networkSummary.bondedPhrases()
    if (agentText.isNullOrBlank()) return network
    val segments = agentText.split(" · ")
    val status = segments.first().bondStatusSegment()
    // Segment VAO-55 « Dernier succès il y a … » : la forme courte du ticket ne
    // garde que « il y a … » (l'ancienneté du dernier succès), synthèse + état
    // de l'agent suffisant à situer la durée dans la rangée.
    val ago = segments.getOrNull(1)?.let { lastSuccess ->
        val words = lastSuccess.split(' ')
        (if (words.size > 2) words.drop(2) else words).joinToString("\u00A0")
    }
    return listOfNotNull(network, status, ago).joinToString(" · ")
}

/** Lie tous les mots d'un syntagme pour interdire toute césure entre eux. */
private fun String.bondedPhrases(): String = replace(' ', '\u00A0')

/** « Agent : en ligne » -> « Agent\u00A0: en\u00A0ligne » : ni le « : » ni l'état ne passent à la ligne seuls. */
private fun String.bondStatusSegment(): String {
    val parts = split(" : ", limit = 2)
    return if (parts.size == 2) {
        "${parts[0].bondedPhrases()}\u00A0: ${parts[1].bondedPhrases()}"
    } else {
        bondedPhrases()
    }
}
