package fr.maison.reseau.ui

/** Lines of the state text in an entity row (V3.4, VAO-8): the duration stays whole at font scale 1.3 (rule R2). */
const val ENTITY_STATE_MAX_LINES = 2

/**
 * Texts of an entity row under its name. [idLine]: the end of the entity_id of a homonym, alone on its line (cut in
 * the middle if too long, rule R1), null without homonym; [state]: the state line, on [stateMaxLines] lines at most.
 */
data class EntityRowText(val idLine: String?, val state: String, val stateMaxLines: Int)

/** V3.4 (VAO-8): the homonym hint is no longer glued to the state ("hint · state"), it gets its own line. */
fun entityRowText(hint: String?, state: String): EntityRowText = EntityRowText(hint, state, ENTITY_STATE_MAX_LINES)
