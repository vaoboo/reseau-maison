package fr.maison.reseau.ui

import fr.maison.reseau.StatsUiState

/**
 * VAO-22 : légende d'état sous un KPI de l'Accueil. Nulle quand les statistiques sont là
 * (critère : aucune légende parasite), sinon elle explique le « — » affiché.
 */
enum class KpiCaption { Unavailable, Waiting }

fun kpiCaption(state: StatsUiState): KpiCaption? = when (state) {
    is StatsUiState.Data -> null
    StatsUiState.Unavailable -> KpiCaption.Unavailable
    StatsUiState.Loading -> KpiCaption.Waiting
    else -> KpiCaption.Unavailable
}
