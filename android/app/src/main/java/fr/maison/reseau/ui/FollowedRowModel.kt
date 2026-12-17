package fr.maison.reseau.ui

import fr.maison.reseau.RowDot

/**
 * VAO-68: dot for the home "Appareils suivis" row. With no followed device
 * (total == 0, agent reachable) the row is neutral grey, never green: it must
 * not claim "En ligne" when the destination screen says there is none.
 * Unreachable stays grey, any offline device stays red, otherwise green.
 * VAO-86: no longer used by the UI (the row keeps only its chevron); kept
 * because FollowedRowModelTest covers it and test files are immutable (TDD).
 */
fun followedRowDot(reachable: Boolean, total: Int, offline: Int): RowDot = when {
    !reachable -> RowDot.Grey
    total == 0 -> RowDot.Grey
    offline > 0 -> RowDot.Red
    else -> RowDot.Green
}

/**
 * VAO-68: subtitle for the same row. No followed device (agent reachable)
 * reads [emptyText], the destination screen's own wording; every other case
 * keeps the counts. The summary format carries non-breaking spaces inside
 * the counted phrases (R1/R2) so a wrap never leaves « ligne » alone.
 */
fun followedRowSubtitle(
    reachable: Boolean,
    total: Int,
    online: Int,
    offline: Int,
    summaryFormat: String,
    emptyText: String,
): String =
    if (reachable && total == 0) emptyText
    else homeDevicesSummary(online, offline, summaryFormat)
