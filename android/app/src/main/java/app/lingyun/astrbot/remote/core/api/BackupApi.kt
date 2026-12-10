package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface BackupEndpoints {

    suspend fun backups(page: Int = 1, pageSize: Int = 50): BackupListPayload

    /** 导出是后台任务：只回 task_id，进度用 [backupTask] 轮询。 */
    suspend fun createBackup(): String

    suspend fun backupTask(taskId: String): BackupTask

    suspend fun checkBackup(filename: String): BackupPrecheck

    /** 必须显式 confirmed，否则服务端直接拒绝；导入会清空并覆盖现有数据。 */
    suspend fun importBackup(filename: String): String

    suspend fun renameBackup(filename: String, newName: String)

    suspend fun deleteBackup(filename: String)
}

internal class BackupApi(private val client: AstrClient) : BackupEndpoints {

    override suspend fun backups(page: Int, pageSize: Int): BackupListPayload = client.get(
        path = "api/v1/backups?page=$page&page_size=$pageSize",
        serializer = BackupListPayload.serializer(),
        scope = "system",
    )

    override suspend fun createBackup(): String = client.post(
        path = "api/v1/backups",
        body = null,
        serializer = BackupTaskCreated.serializer(),
        scope = "system",
    ).taskId

    override suspend fun backupTask(taskId: String): BackupTask = client.get(
        path = "api/v1/backups/tasks/$taskId",
        serializer = BackupTask.serializer(),
        scope = "system",
    )

    override suspend fun checkBackup(filename: String): BackupPrecheck = client.post(
        path = "api/v1/backups/${pathSegment(filename)}/check",
        body = null,
        serializer = BackupPrecheck.serializer(),
        scope = "system",
    )

    override suspend fun importBackup(filename: String): String = client.post(
        path = "api/v1/backups/${pathSegment(filename)}/import",
        body = AstrClient.json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject { put("confirmed", JsonPrimitive(true)) },
        ),
        serializer = BackupTaskCreated.serializer(),
        scope = "system",
    ).taskId

    override suspend fun renameBackup(filename: String, newName: String) {
        client.patch(
            path = "api/v1/backups/${pathSegment(filename)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("new_name", JsonPrimitive(newName)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }

    override suspend fun deleteBackup(filename: String) {
        client.delete(
            path = "api/v1/backups/${pathSegment(filename)}",
            serializer = JsonObject.serializer(),
            scope = "system",
        )
    }
}
