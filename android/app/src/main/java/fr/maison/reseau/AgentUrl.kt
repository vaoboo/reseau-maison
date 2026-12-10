package fr.maison.reseau

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** True for a usable agent address: an http(s) URL such as http://192.168.1.10:8765. */
fun isValidAgentUrl(url: String): Boolean = url.trim().toHttpUrlOrNull() != null
