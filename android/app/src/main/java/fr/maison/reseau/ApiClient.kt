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
)

@Serializable
private data class EntitiesResponse(val entities: List<Entity>)

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data object Unreachable : ApiResult<Nothing>
    data object Unauthorized : ApiResult<Nothing>

    /** The agent answered 503: it is reachable but Home Assistant is not (/entities only). */
    data object HaUnavailable : ApiResult<Nothing>
}

class AgentApi(
    baseUrl: String,
    private val token: String,
    private val client: OkHttpClient = defaultClient(),
) {
    private val base = baseUrl.trim().trimEnd('/')

    suspend fun status(): ApiResult<StatusResponse> =
        get("/status", StatusResponse.serializer(), client, unavailableOn503 = false)

    /** Longer timeouts than status(): the agent itself waits up to 10 s for Home Assistant. */
    suspend fun entities(): ApiResult<List<Entity>> {
        val slowClient = client.newBuilder()
            .readTimeout(ENTITIES_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(ENTITIES_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        return when (val r = get("/entities", EntitiesResponse.serializer(), slowClient, unavailableOn503 = true)) {
            is ApiResult.Ok -> ApiResult.Ok(r.value.entities)
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            ApiResult.Unreachable -> ApiResult.Unreachable
            ApiResult.HaUnavailable -> ApiResult.HaUnavailable
        }
    }

    private suspend fun <T> get(
        path: String,
        serializer: KSerializer<T>,
        client: OkHttpClient,
        unavailableOn503: Boolean,
    ): ApiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$base$path".toHttpUrl())
                    .header("Authorization", "Bearer $token")
                    .build()
                client.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 -> ApiResult.Unauthorized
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
