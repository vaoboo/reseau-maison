package fr.maison.reseau

import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

fun displayName(e: Entity): String = e.friendlyName ?: e.entityId

fun displayState(e: Entity): String =
    if (e.unit.isNullOrBlank()) e.state else "${e.state} ${e.unit}"

private fun sortKey(e: Entity): String = displayName(e).lowercase(Locale.ROOT)

/** Domains ascending; within a domain by display name (case-insensitive), then entityId. */
fun groupByDomain(entities: List<Entity>): Map<String, List<Entity>> =
    entities
        .groupBy { it.domain }
        .toSortedMap()
        .mapValues { (_, list) -> list.sortedWith(compareBy<Entity> { sortKey(it) }.thenBy { it.entityId }) }

fun filterEntities(entities: List<Entity>, query: String): List<Entity> {
    val q = query.trim().lowercase(Locale.ROOT)
    if (q.isEmpty()) return entities
    return entities.filter {
        it.entityId.lowercase(Locale.ROOT).contains(q) ||
            it.friendlyName?.lowercase(Locale.ROOT)?.contains(q) == true
    }
}

/** Strings shown raw, null as "null", objects/arrays as compact JSON. */
fun renderAttributeValue(v: JsonElement): String = when (v) {
    JsonNull -> "null"
    is JsonPrimitive -> if (v.isString) v.content else v.toString()
    else -> v.toString()
}

fun attributePairs(attributes: JsonObject): List<Pair<String, String>> =
    attributes.entries.sortedBy { it.key }.map { it.key to renderAttributeValue(it.value) }
