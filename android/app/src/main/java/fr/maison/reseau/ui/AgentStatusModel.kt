package fr.maison.reseau.ui

import java.time.Instant

/**
 * VAO-55 (V3.7) : texte d'état de l'agent pour la rangée Scan de l'Accueil, à partir des
 * champs optionnels du composant `agent` de /status (`agent_status`, epoch de dernier
 * succès et de dernière lecture). Rend null sans données — agent plus ancien, statut
 * inconnu, ou aucune lecture — pour garder la seule synthèse réseau.
 *
 * Exemples : « Agent : en ligne · Dernier succès il y a 5 min », « Agent : hors ligne ».
 */
fun agentStatusText(
    status: String?,
    lastSuccessEpochS: Long?,
    lastSeenEpochS: Long?,
    now: Instant,
    strings: UiStrings,
): String? {
    val label = when (status) {
        "ok" -> strings.agentStatusOk
        "error" -> strings.agentStatusError
        "offline" -> strings.agentStatusOffline
        else -> return null
    }
    if (lastSuccessEpochS == null && lastSeenEpochS == null) return null
    val head = "${strings.agentLabel} : $label"
    if (lastSuccessEpochS == null || lastSuccessEpochS <= 0L) return head
    val ago = formatDuration((now.epochSecond - lastSuccessEpochS).coerceAtLeast(0))
    return "$head · ${String.format(strings.agentLastSuccess, ago)}"
}
