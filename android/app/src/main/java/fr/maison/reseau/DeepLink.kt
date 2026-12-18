package fr.maison.reseau

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** VAO-95 : cibles deep link internes/exportées. Aucun bouton Home Assistant en 4.0. */
sealed interface DeepTarget {
    data class Entity(val entityId: String) : DeepTarget
    data class Network(val mac: String) : DeepTarget
}

private val MAC_REGEX = Regex("^[0-9A-Fa-f]{2}([:-][0-9A-Fa-f]{2}){5}$")

fun normalizeMac(raw: String): String? {
    val t = raw.trim()
    if (!MAC_REGEX.matches(t)) return null
    return t.uppercase().replace('-', ':')
}

/** Décodage pur d'un lien `caia://entity/<id>` ou `caia://reseau/<MAC>` (MAC brute, encodée ou à tirets). */
fun parseDeepLink(uri: String?): DeepTarget? {
    if (uri.isNullOrBlank()) return null
    val prefix = "caia://"
    if (!uri.startsWith(prefix)) return null
    val rest = uri.removePrefix(prefix)
    val host = rest.substringBefore('/')
    val rawPath = rest.substringAfter('/', missingDelimiterValue = "")
    if (rawPath.isBlank() || '/' in rawPath.trimEnd('/')) return null
    val decoded = runCatching { URLDecoder.decode(rawPath, StandardCharsets.UTF_8.name()) }.getOrNull() ?: return null
    return when (host) {
        "entity" -> if (decoded.isNotBlank() && !decoded.contains('/') && decoded.trim() == decoded) DeepTarget.Entity(decoded) else null
        "reseau" -> normalizeMac(decoded)?.let { DeepTarget.Network(it) }
        else -> null
    }
}

fun deepTargetFromExtras(entityId: String?, mac: String?): DeepTarget? {
    val e = entityId?.trim()
    if (!e.isNullOrEmpty()) return DeepTarget.Entity(e)
    val m = mac?.trim()
    if (!m.isNullOrEmpty()) normalizeMac(m)?.let { return DeepTarget.Network(it) }
    return null
}

fun deepLinkUri(target: DeepTarget): String = when (target) {
    is DeepTarget.Entity -> "caia://entity/${target.entityId}"
    is DeepTarget.Network -> "caia://reseau/${target.mac}"
}
