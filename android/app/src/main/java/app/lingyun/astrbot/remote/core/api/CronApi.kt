package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

interface CronEndpoints {

    suspend fun cronJobs(): List<CronJob>

    /** body 是自由结构：`{name, cron_expression, session, note, enabled}`，服务端再翻成 payload。 */
    suspend fun createCronJob(payload: JsonObject)

    /** 局部更新：只传 `{enabled}` 也能用，服务端会保留其它字段。 */
    suspend fun updateCronJob(jobId: String, payload: JsonObject)

    suspend fun deleteCronJob(jobId: String)

    suspend fun runCronJob(jobId: String)
}

internal class CronApi(private val client: AstrClient) : CronEndpoints {

    override suspend fun cronJobs(): List<CronJob> = client.get(
        path = "api/v1/cron/jobs",
        serializer = ListSerializer(CronJob.serializer()),
        scope = "system",
    )

    override suspend fun createCronJob(payload: JsonObject) {
        client.post(
            path = "api/v1/cron/jobs",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), payload),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    override suspend fun updateCronJob(jobId: String, payload: JsonObject) {
        client.patch(
            path = "api/v1/cron/jobs/$jobId",
            body = AstrClient.json.encodeToString(JsonObject.serializer(), payload),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    override suspend fun deleteCronJob(jobId: String) {
        client.delete(
            path = "api/v1/cron/jobs/$jobId",
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    override suspend fun runCronJob(jobId: String) {
        client.post(
            path = "api/v1/cron/jobs/$jobId/run",
            body = null,
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }
}
