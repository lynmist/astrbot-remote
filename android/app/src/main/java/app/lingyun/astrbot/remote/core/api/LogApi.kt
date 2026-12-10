package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface LogEndpoints {

    suspend fun logHistory(): List<LogEntry>

    suspend fun traceSettings(): Boolean

    suspend fun setTraceEnabled(enabled: Boolean)

    suspend fun traces(query: String = "", errors: Boolean = false): TraceListPayload

    suspend fun traceDetail(traceId: String): JsonObject
}

internal class LogApi(private val client: AstrClient) : LogEndpoints {

    override suspend fun logHistory(): List<LogEntry> = client.get(
        path = "api/v1/logs/history",
        serializer = LogHistoryPayload.serializer(),
        scope = "system",
    ).logs

    override suspend fun traceSettings(): Boolean = client.get(
        path = "api/v1/trace/settings",
        serializer = TraceSettings.serializer(),
        scope = "system",
    ).traceEnable

    override suspend fun setTraceEnabled(enabled: Boolean) {
        client.put(
            path = "api/v1/trace/settings",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("trace_enable", JsonPrimitive(enabled)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    override suspend fun traces(query: String, errors: Boolean): TraceListPayload {
        val params = buildString {
            append("limit=50&page=1")
            if (errors) append("&errors=true")
            query.trim().takeIf { it.isNotEmpty() }?.let { append("&query=").append(queryParam(it)) }
        }
        return client.get(
            path = "api/v1/trace/history?$params",
            serializer = TraceListPayload.serializer(),
            scope = "system",
        )
    }

    override suspend fun traceDetail(traceId: String): JsonObject = client.get(
        path = "api/v1/trace/${pathSegment(traceId)}",
        serializer = JsonObject.serializer(),
        scope = "system",
    )
}
