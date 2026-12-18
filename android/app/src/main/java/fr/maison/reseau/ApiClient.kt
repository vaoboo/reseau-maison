package fr.maison.reseau

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class ComponentStatus(
    val id: String,
    val label: String,
    val ok: Boolean,
    val detail: String?,
    val metrics: Map<String, Double>,
    @SerialName("checked_at") val checkedAt: String,
    /** Tapo only: entity ids of the offline devices (V3.2 agent); empty on an older agent. */
    val offline: List<String> = emptyList(),
    /** VAO-55 (V3.7) : état dédié de l'agent (composant `agent` seulement) ; nulls sur un agent plus ancien. */
    @SerialName("agent_status") val agentStatus: String? = null,
    @SerialName("agent_last_success") val agentLastSuccess: Long? = null,
    @SerialName("agent_last_seen") val agentLastSeen: Long? = null,
)

@Serializable
data class StatusResponse(
    @SerialName("generated_at") val generatedAt: String,
    val components: List<ComponentStatus>,
)

@Serializable
data class Entity(
    @SerialName("entity_id") val entityId: String,
    val domain: String,
    val state: String,
    @SerialName("friendly_name") val friendlyName: String?,
    val unit: String?,
    @SerialName("last_changed") val lastChanged: String,
    val attributes: JsonObject,
    /** V3.4 (VAO-11): Home Assistant device of the entity; null without device or from an older agent. */
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
)

/** /entities: [devicesKnown] is false when the agent could not read the devices, or is older than VAO-11. */
@Serializable
data class EntitiesResponse(
    val entities: List<Entity>,
    @SerialName("devices_known") val devicesKnown: Boolean = false,
)

/** Answer of [AgentApi.probeStatus]: HTTP [code], and [validBody] when it parses as a /status response. */
data class StatusProbe(val code: Int, val validBody: Boolean)

/** VAO-76 : sélection de suivi de CET appareil, stockée par l'agent et propre à chaque appareil. */
@Serializable
data class FollowedResponse(
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("entity_ids") val entityIds: List<String> = emptyList(),
)

/** VAO-76 : endpoints de suivi utilisés par [FollowedViewModel] (faked in tests). */
interface FollowedSource {
    suspend fun followed(deviceId: String): ApiResult<FollowedResponse>
    suspend fun putFollowed(deviceId: String, entityIds: Set<String>): ApiResult<FollowedResponse>
}

/** VAO-90 : profil réseau enregistré sur l'agent (réponse du PUT /network/devices/{mac}). */
@Serializable
data class NetworkProfile(
    val mac: String,
    @SerialName("custom_name") val customName: String? = null,
    val icon: String? = null,
    val room: String? = null,
    @SerialName("custom_link") val customLink: String? = null,
)

/** VAO-90 : corps du PUT /network/devices/{mac} ; un champ null efface la personnalisation. */
@Serializable
data class NetworkProfileBody(
    @SerialName("custom_name") val customName: String? = null,
    val icon: String? = null,
    val room: String? = null,
    @SerialName("custom_link") val customLink: String? = null,
)

/** VAO-90 : écriture de la personnalisation réseau (faked in tests). */
interface NetworkWriteSource {
    suspend fun putNetworkDevice(mac: String, body: NetworkProfileBody): ApiResult<NetworkProfile>
}

/** VAO-90 : détail d'un composant réseau, présence et coupures (faked in tests). */
interface ComponentStatsSource {
    suspend fun statsComponent(component: String, days: Int): ApiResult<ComponentDetailStats>
}

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data object Unreachable : ApiResult<Nothing>
    data object Unauthorized : ApiResult<Nothing>
    data object NotFound : ApiResult<Nothing>

    /** The agent answered 503: it is reachable but Home Assistant is not (/entities only). */
    data object HaUnavailable : ApiResult<Nothing>
}

/** The stats endpoints used by [StatsViewModel] (faked in tests). */
interface StatsSource {
    suspend fun statsComponents(days: Int): ApiResult<ComponentsStats>
    suspend fun statsBox(days: Int): ApiResult<BoxStats>
    suspend fun statsEntities(days: Int = DEFAULT_PERIOD, limit: Int = 500, offset: Int = 0): ApiResult<EntitiesStats>
    suspend fun statsEntity(entityId: String, days: Int = DEFAULT_PERIOD): ApiResult<EntityDetailStats>

    /**
     * VAO-73: entity ids currently listed by Home Assistant (/entities), the source of truth of the
     * "Avec coupures" counts; null when that list cannot be read (default: not provided).
     */
    suspend fun entityIds(): Set<String>? = null
}

class AgentApi(
    baseUrl: String,
    private val token: String,
    private val client: OkHttpClient = defaultClient(),
) : StatsSource, FollowedSource, NetworkWriteSource, ComponentStatsSource {
    private val base = baseUrl.trim().trimEnd('/')

    /** True when an agent address is configured (not blank). */
    fun isConfigured(): Boolean = base.isNotBlank()

    suspend fun status(): ApiResult<StatusResponse> =
        get("/status", StatusResponse.serializer(), client, unavailableOn503 = false)

    /** V3.6 (VAO-51): inventory from the Freebox; the contract contains no address. */
    suspend fun network(): ApiResult<NetworkResponse> =
        get("/network", NetworkResponse.serializer(), client, unavailableOn503 = false)

    /**
     * One GET /status for "Tester la connexion" (read only): the HTTP code and whether the body reads as a
     * status, or null when the agent gave no answer (network error, timeout, invalid address).
     */
    suspend fun probeStatus(): StatusProbe? =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(authorized("$base/status".toHttpUrl())).execute().use { response ->
                    val valid = response.isSuccessful &&
                        runCatching { json.decodeFromString(StatusResponse.serializer(), response.body.string()) }.isSuccess
                    StatusProbe(response.code, valid)
                }
            } catch (e: Exception) {
                null
            }
        }

    private fun authorized(url: okhttp3.HttpUrl, deviceId: String? = null): Request =
        Request.Builder().url(url).header("Authorization", "Bearer $token")
            .apply { if (deviceId != null) header("X-Device-Id", deviceId) }
            .build()

    /** Longer timeouts than status(): the agent itself waits up to 10 s for Home Assistant. */
    suspend fun entities(): ApiResult<EntitiesResponse> {
        val slowClient = client.newBuilder()
            .readTimeout(ENTITIES_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(ENTITIES_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        return when (val r = get("/entities", EntitiesResponse.serializer(), slowClient, unavailableOn503 = true)) {
            is ApiResult.Ok -> r
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            ApiResult.Unreachable, ApiResult.NotFound -> ApiResult.Unreachable
            ApiResult.HaUnavailable -> ApiResult.HaUnavailable
        }
    }

    override suspend fun statsComponents(days: Int): ApiResult<ComponentsStats> =
        get("/stats/components?days=$days", ComponentsStats.serializer(), client, unavailableOn503 = false)

    override suspend fun statsBox(days: Int): ApiResult<BoxStats> =
        get("/stats/box?days=$days", BoxStats.serializer(), client, unavailableOn503 = false)

    override suspend fun statsEntities(days: Int, limit: Int, offset: Int): ApiResult<EntitiesStats> =
        get(
            "/stats/entities?days=$days&limit=$limit&offset=$offset",
            EntitiesStats.serializer(),
            client.newBuilder().readTimeout(ENTITIES_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(ENTITIES_TIMEOUT_SECONDS, TimeUnit.SECONDS).build(),
            unavailableOn503 = false,
        )

    override suspend fun statsEntity(entityId: String, days: Int): ApiResult<EntityDetailStats> =
        get(
            "/stats/entities/{id}?days=$days",
            EntityDetailStats.serializer(),
            client,
            unavailableOn503 = false,
            segment = "/stats/entities" to entityId,
        )

    /** VAO-90 : détail d'un composant `net:<mac>` (présence, coupures, jours), MAC à deux-points gardée. */
    override suspend fun statsComponent(component: String, days: Int): ApiResult<ComponentDetailStats> =
        get(
            "/stats/components/{id}?days=$days",
            ComponentDetailStats.serializer(),
            client,
            unavailableOn503 = false,
            segment = "/stats/components" to component,
        )

    /** VAO-73: ids of /entities, the list both the Entités chip and the À surveiller link count on. */
    override suspend fun entityIds(): Set<String>? =
        (entities() as? ApiResult.Ok)?.value?.entities?.mapTo(HashSet()) { it.entityId }

    /** VAO-76 : sélection de CET appareil, propre à chaque appareil (lue chez l'agent). */
    override suspend fun followed(deviceId: String): ApiResult<FollowedResponse> =
        get("/followed", FollowedResponse.serializer(), client, unavailableOn503 = false, deviceId = deviceId)

    /** VAO-76 : remplace la sélection de CET appareil (corps trié pour être déterministe). */
    override suspend fun putFollowed(deviceId: String, entityIds: Set<String>): ApiResult<FollowedResponse> =
        put("$base/followed".toHttpUrl(), FollowedBody(entityIds.sorted()),
            FollowedBody.serializer(), FollowedResponse.serializer(), deviceId)

    /** VAO-92 : canal applicatif — événements en attente, réglages synchronisés, acquittement. */
    suspend fun appEvents(): ApiResult<AppEventsResponse> =
        get("/app-events", AppEventsResponse.serializer(), client, unavailableOn503 = false)

    suspend fun putAppSettings(thresholdMinutes: Int, entityIds: Set<String>): ApiResult<AppSettingsDto> =
        put("$base/app-events/settings".toHttpUrl(), AppSettingsBody(thresholdMinutes, entityIds.sorted()),
            AppSettingsBody.serializer(), AppSettingsDto.serializer())

    suspend fun ackAppEvents(ids: List<Int>): ApiResult<AppAckResponse> = post(
        "$base/app-events/ack".toHttpUrl(), AppAckBody(ids), AppAckBody.serializer(), AppAckResponse.serializer())

    private suspend fun <B, T> post(
        url: HttpUrl, body: B, bodySerializer: KSerializer<B>, serializer: KSerializer<T>,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        try {
            val payload = writeJson.encodeToString(bodySerializer, body)
            val request = authorized(url).newBuilder()
                .post(payload.toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 -> ApiResult.Unauthorized
                    response.isSuccessful -> ApiResult.Ok(json.decodeFromString(serializer, response.body.string()))
                    else -> ApiResult.Unreachable
                }
            }
        } catch (e: Exception) { ApiResult.Unreachable }
    }

    /** VAO-90 : enregistre la personnalisation d'un appareil (MAC en segment de chemin, encodée par HttpUrl). */
    override suspend fun putNetworkDevice(mac: String, body: NetworkProfileBody): ApiResult<NetworkProfile> =
        put("$base/network/devices".toHttpUrl().newBuilder().addPathSegment(mac).build(),
            body, NetworkProfileBody.serializer(), NetworkProfile.serializer())

    private suspend fun <B, T> put(
        url: HttpUrl,
        body: B,
        bodySerializer: KSerializer<B>,
        serializer: KSerializer<T>,
        deviceId: String? = null,
    ): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                val payload = writeJson.encodeToString(bodySerializer, body)
                val request = authorized(url, deviceId).newBuilder()
                    .put(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 -> ApiResult.Unauthorized
                        response.code == 404 -> ApiResult.NotFound
                        response.isSuccessful ->
                            ApiResult.Ok(json.decodeFromString(serializer, response.body.string()))
                        else -> ApiResult.Unreachable
                    }
                }
            } catch (e: Exception) {
                ApiResult.Unreachable
            }
        }

    private suspend fun <T> get(
        path: String,
        serializer: KSerializer<T>,
        client: OkHttpClient,
        unavailableOn503: Boolean,
        segment: Pair<String, String>? = null,
        deviceId: String? = null,
    ): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                val url = if (segment == null) {
                    "$base$path".toHttpUrl()
                } else {
                    // The id goes in a path segment (encoded by HttpUrl), then the query.
                    val (_, query) = path.split("?", limit = 2)
                    "$base${segment.first}".toHttpUrl().newBuilder()
                        .addPathSegment(segment.second)
                        .encodedQuery(query)
                        .build()
                }
                val request = authorized(url, deviceId)
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 -> ApiResult.Unauthorized
                        response.code == 404 -> ApiResult.NotFound
                        response.code == 503 && unavailableOn503 -> ApiResult.HaUnavailable
                        response.isSuccessful ->
                            ApiResult.Ok(json.decodeFromString(serializer, response.body.string()))
                        else -> ApiResult.Unreachable
                    }
                }
            } catch (e: Exception) {
                // IO error, timeout, invalid URL or unparseable body: all "injoignable".
                ApiResult.Unreachable
            }
        }

    companion object {
        const val ENTITIES_TIMEOUT_SECONDS = 15L
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * VAO-91 : corps d'écriture avec les valeurs par défaut comprises. L'agent fusionne les clés
         * présentes : un champ null omis garderait l'ancienne valeur au lieu de l'effacer
         * (« Sans pièce » ne retirerait jamais la pièce).
         */
        private val writeJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }
}

/** VAO-92 : événement du canal applicatif /app-events. */
@Serializable
data class AppEvent(
    val id: Int,
    val kind: String,
    val title: String,
    val body: String = "",
    @SerialName("entity_id") val entityId: String? = null,
    val mac: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class AppSettingsDto(
    @SerialName("threshold_minutes") val thresholdMinutes: Int = 15,
    @SerialName("entity_ids") val entityIds: List<String> = emptyList(),
)

@Serializable
data class AppEventsResponse(
    val events: List<AppEvent> = emptyList(),
    val settings: AppSettingsDto = AppSettingsDto(),
)

@Serializable
private data class AppSettingsBody(
    @SerialName("threshold_minutes") val thresholdMinutes: Int,
    @SerialName("entity_ids") val entityIds: List<String>,
)

@Serializable
private data class AppAckBody(val ids: List<Int>)

@Serializable
data class AppAckResponse(val acked: List<Int> = emptyList())

/** VAO-76 : corps du PUT /followed. */
@Serializable
private data class FollowedBody(@SerialName("entity_ids") val entityIds: List<String>)
