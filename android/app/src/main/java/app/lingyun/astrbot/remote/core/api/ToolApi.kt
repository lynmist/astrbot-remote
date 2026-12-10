package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface ToolEndpoints {

    /** skills 的返回结构在版本间有出入，先按原始 JSON 取，屏幕层再做兜底。 */
    suspend fun skillsRaw(): JsonElement

    /** Skills 的启停走 `PATCH /skills/by-name`，`enabled` 是 `active` 的别名。 */
    suspend fun setSkillEnabled(skillName: String, enabled: Boolean)

    suspend fun deleteSkill(skillName: String)

    /** 技能目录：`path=""` 是根目录，目录项用返回的 `path` 继续下钻。 */
    suspend fun skillFiles(skillName: String, path: String = ""): SkillEntriesPayload

    /** 读技能里的文本文件；非文本 / 过大 / 插件内置只读文件由服务端拒绝。 */
    suspend fun skillFile(skillName: String, path: String): SkillFilePayload

    /** 写回技能文件：服务端按 `skill_name` + `path` 定位，只接受可编辑的文本文件。 */
    suspend fun saveSkillFile(skillName: String, path: String, content: String)

    /** Neo 技能候选；`data` 可能是数组或 `{items}`，用 [NeoSkillParser] 解析。 */
    suspend fun neoCandidates(skillKey: String? = null, status: String? = null): JsonElement

    /** Neo 已发布版本。 */
    suspend fun neoReleases(skillKey: String? = null, stage: String? = null): JsonElement

    /** 通过 / 拒绝候选；score 与 report 只是给 Neo 留档。 */
    suspend fun evaluateNeoCandidate(candidateId: String, passed: Boolean)

    /** 发布候选到 `canary` 或 `stable`，并同步到本地技能目录。 */
    suspend fun promoteNeoCandidate(candidateId: String, stage: String)

    /** 停用或回滚一个已发布版本，服务端是同一个接口。 */
    suspend fun rollbackNeoRelease(releaseId: String)

    /** 从 Neo 删除候选记录（不可恢复）。 */
    suspend fun deleteNeoCandidate(candidateId: String)

    /** 从 Neo 删除发布记录（不可恢复）。 */
    suspend fun deleteNeoRelease(releaseId: String)

    /** MCP 挂在 tools.py 下，返回结构同样按原始 JSON 取。 */
    suspend fun mcpServersRaw(): JsonElement

    suspend fun setMcpEnabled(serverName: String, enabled: Boolean)

    /** 新建：`active` 和服务器字段平铺在 body 里，服务端会原样存进 `mcpServers[name]`。 */
    suspend fun createMcpServer(name: String, fields: JsonObject, active: Boolean)

    /** 更新按旧名定位，`oldName` 和 `name` 不同就是改名。 */
    suspend fun updateMcpServer(oldName: String, name: String, fields: JsonObject, active: Boolean)

    suspend fun deleteMcpServer(serverName: String)

    /** 只传服务器名，服务端会拿已存的配置去连一次；成功时 data 是工具列表。 */
    suspend fun testMcpServer(serverName: String): JsonElement

    suspend fun commands(): CommandListPayload

    /** 服务端 PATCH 一次只处理一个分支：enabled / alias / permission_group。 */
    suspend fun setCommandEnabled(handler: String, enabled: Boolean)

    suspend fun renameCommand(handler: String, alias: String, aliases: List<String>)

    suspend fun setCommandPermission(handler: String, permission: String)
}

internal class ToolApi(private val client: AstrClient) : ToolEndpoints {

    override suspend fun skillsRaw(): JsonElement = client.get(
        path = "api/v1/skills",
        serializer = JsonElement.serializer(),
        scope = "skill",
    )

    override suspend fun setSkillEnabled(skillName: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/skills/by-name",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("skill_name", JsonPrimitive(skillName))
                    put("enabled", JsonPrimitive(enabled))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun deleteSkill(skillName: String) {
        client.delete(
            path = "api/v1/skills/by-name?skill_name=${queryParam(skillName)}",
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun skillFiles(skillName: String, path: String): SkillEntriesPayload = client.get(
        path = "api/v1/skills/files?skill_name=${queryParam(skillName)}&path=${queryParam(path)}",
        serializer = SkillEntriesPayload.serializer(),
        scope = "skill",
    )

    override suspend fun skillFile(skillName: String, path: String): SkillFilePayload = client.get(
        path = "api/v1/skills/file?skill_name=${queryParam(skillName)}&path=${queryParam(path)}",
        serializer = SkillFilePayload.serializer(),
        scope = "skill",
    )

    override suspend fun saveSkillFile(skillName: String, path: String, content: String) {
        client.put(
            path = "api/v1/skills/file",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("skill_name", JsonPrimitive(skillName))
                    put("path", JsonPrimitive(path))
                    put("content", JsonPrimitive(content))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun neoCandidates(skillKey: String?, status: String?): JsonElement {
        val query = buildString {
            append("limit=100")
            skillKey?.takeIf { it.isNotBlank() }?.let { append("&skill_key=").append(queryParam(it)) }
            status?.takeIf { it.isNotBlank() }?.let { append("&status=").append(queryParam(it)) }
        }
        return client.get(
            path = "api/v1/skills/neo/candidates?$query",
            serializer = JsonElement.serializer(),
            scope = "skill",
        )
    }

    override suspend fun neoReleases(skillKey: String?, stage: String?): JsonElement {
        val query = buildString {
            append("limit=100")
            skillKey?.takeIf { it.isNotBlank() }?.let { append("&skill_key=").append(queryParam(it)) }
            stage?.takeIf { it.isNotBlank() }?.let { append("&stage=").append(queryParam(it)) }
        }
        return client.get(
            path = "api/v1/skills/neo/releases?$query",
            serializer = JsonElement.serializer(),
            scope = "skill",
        )
    }

    override suspend fun evaluateNeoCandidate(candidateId: String, passed: Boolean) {
        client.post(
            path = "api/v1/skills/neo/evaluate",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("candidate_id", JsonPrimitive(candidateId))
                    put("passed", JsonPrimitive(passed))
                    put("score", JsonPrimitive(if (passed) 1.0 else 0.0))
                    put("report", JsonPrimitive(if (passed) "approved_from_app" else "rejected_from_app"))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun promoteNeoCandidate(candidateId: String, stage: String) {
        client.post(
            path = "api/v1/skills/neo/promote",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("candidate_id", JsonPrimitive(candidateId))
                    put("stage", JsonPrimitive(stage))
                    put("sync_to_local", JsonPrimitive(true))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun rollbackNeoRelease(releaseId: String) {
        client.post(
            path = "api/v1/skills/neo/rollback",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("release_id", JsonPrimitive(releaseId)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun deleteNeoCandidate(candidateId: String) {
        client.post(
            path = "api/v1/skills/neo/candidates/delete",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("candidate_id", JsonPrimitive(candidateId))
                    put("reason", JsonPrimitive("deleted_from_app"))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun deleteNeoRelease(releaseId: String) {
        client.post(
            path = "api/v1/skills/neo/releases/delete",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("release_id", JsonPrimitive(releaseId))
                    put("reason", JsonPrimitive("deleted_from_app"))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "skill",
        )
    }

    override suspend fun mcpServersRaw(): JsonElement = client.get(
        path = "api/v1/mcp/servers",
        serializer = JsonElement.serializer(),
        scope = "mcp",
    )

    override suspend fun setMcpEnabled(serverName: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/mcp/servers/${pathSegment(serverName)}/enabled",
            body = AstrClient.json.encodeToString(EnabledPatch.serializer(), EnabledPatch(enabled)),
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    override suspend fun createMcpServer(name: String, fields: JsonObject, active: Boolean) {
        client.post(
            path = "api/v1/mcp/servers",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("name", JsonPrimitive(name))
                    put("active", JsonPrimitive(active))
                    fields.forEach { (key, value) -> put(key, value) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    override suspend fun updateMcpServer(oldName: String, name: String, fields: JsonObject, active: Boolean) {
        client.put(
            path = "api/v1/mcp/servers/by-name",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("server_name", JsonPrimitive(oldName))
                    put("name", JsonPrimitive(name))
                    put("oldName", JsonPrimitive(oldName))
                    put("active", JsonPrimitive(active))
                    fields.forEach { (key, value) -> put(key, value) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    override suspend fun deleteMcpServer(serverName: String) {
        client.delete(
            path = "api/v1/mcp/servers/by-name?server_name=${queryParam(serverName)}",
            serializer = JsonObject.serializer(),
            scope = "mcp",
        )
    }

    override suspend fun testMcpServer(serverName: String): JsonElement = client.post(
        path = "api/v1/mcp/servers/test",
        body = AstrClient.json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject { put("server_name", JsonPrimitive(serverName)) },
        ),
        serializer = JsonElement.serializer(),
        scope = "mcp",
    )

    override suspend fun commands(): CommandListPayload = client.get(
        path = "api/v1/commands",
        serializer = CommandListPayload.serializer(),
        scope = "tool",
    )

    override suspend fun setCommandEnabled(handler: String, enabled: Boolean) {
        client.patch(
            path = "api/v1/commands/${pathSegment(handler)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("enabled", JsonPrimitive(enabled)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "tool",
        )
    }

    override suspend fun renameCommand(handler: String, alias: String, aliases: List<String>) {
        client.patch(
            path = "api/v1/commands/${pathSegment(handler)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("alias", JsonPrimitive(alias))
                    put("aliases", buildJsonArray { aliases.forEach { add(JsonPrimitive(it)) } })
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "tool",
        )
    }

    override suspend fun setCommandPermission(handler: String, permission: String) {
        client.patch(
            path = "api/v1/commands/${pathSegment(handler)}",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject { put("permission_group", JsonPrimitive(permission)) },
            ),
            serializer = JsonObject.serializer(),
            scope = "tool",
        )
    }
}
