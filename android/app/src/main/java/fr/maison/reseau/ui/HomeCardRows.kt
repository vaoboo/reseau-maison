package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus

/**
 * VAO-57 (périmètre VAO-59) : rangées de la carte unique « Appareils » de l'écran Accueil,
 * dans l'ordre d'affichage : infrastructure, rangée Scan (inventaire réseau), puis
 * la synthèse « Appareils suivis » en dernier. Il n'y a plus de carte réseau séparée.
 */
sealed interface HomeCardRow {
    data class Infra(val component: ComponentStatus) : HomeCardRow
    data object Scan : HomeCardRow
    data object Followed : HomeCardRow
}

fun homeCardRows(section: HomeDevicesSection): List<HomeCardRow> =
    section.infrastructure.map(HomeCardRow::Infra) + HomeCardRow.Scan + HomeCardRow.Followed
