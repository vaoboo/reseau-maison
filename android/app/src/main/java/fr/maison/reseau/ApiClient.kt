package fr.maison.reseau

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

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
) : StatsSource {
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

    private fun authorized(url: okhttp3.HttpUrl): Request =
        Request.Builder().url(url).header("Authorization", "Bearer $token").build()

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
            entityId = entityId,
        )

    /** VAO-73: ids of /entities, the list both the Entités chip and the À surveiller link count on. */
    override suspend fun entityIds(): Set<String>? =
        (entities() as? ApiResult.Ok)?.value?.entities?.mapTo(HashSet()) { it.entityId }

    private suspend fun <T> get(
        path: String,
        serializer: KSerializer<T>,
        client: OkHttpClient,
        unavailableOn503: Boolean,
        entityId: String? = null,
    ): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                val url = if (entityId == null) {
                    "$base$path".toHttpUrl()
                } else {
                    // The entity id goes in a path segment (encoded by HttpUrl), then the query.
                    val (_, query) = path.split("?", limit = 2)
                    "$base/stats/entities".toHttpUrl().newBuilder()
                        .addPathSegment(entityId)
                        .encodedQuery(query)
                        .build()
                }
                val request = authorized(url)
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

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }
}
