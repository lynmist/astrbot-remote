package app.lingyun.astrbot.remote.core.api

import app.lingyun.astrbot.remote.core.net.AstrClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface PersonaEndpoints {

    suspend fun personas(): List<Persona>

    suspend fun updatePersona(personaId: String, prompt: String)

    suspend fun createPersona(personaId: String, prompt: String)

    suspend fun deletePersona(personaId: String)

    suspend fun personaFolders(): List<PersonaFolder>

    /** 完整文件夹树：只有这个接口能拿到子文件夹。 */
    suspend fun personaFolderTree(): List<PersonaFolder>

    /** 拖拽/上下移最后都走这里：一次提交完整的 sort_order 列表。 */
    suspend fun reorderPersonas(items: List<PersonaSortItem>)

    /** `folder_id` 传 null 表示移回未分组。 */
    suspend fun movePersona(personaId: String, folderId: String?)

    suspend fun createPersonaFolder(name: String, parentId: String? = null)

    suspend fun deletePersonaFolder(folderId: String)
}

internal class PersonaApi(private val client: AstrClient) : PersonaEndpoints {

    override suspend fun personas(): List<Persona> = client.get(
        path = "api/v1/personas",
        serializer = ListSerializer(Persona.serializer()),
        scope = "persona",
    )

    override suspend fun updatePersona(personaId: String, prompt: String) {
        client.put(
            path = "api/v1/personas/by-id",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("persona_id", JsonPrimitive(personaId))
                    put("system_prompt", JsonPrimitive(prompt))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    override suspend fun createPersona(personaId: String, prompt: String) {
        client.post(
            path = "api/v1/personas",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("persona_id", JsonPrimitive(personaId))
                    put("system_prompt", JsonPrimitive(prompt))
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    override suspend fun deletePersona(personaId: String) {
        client.delete(
            path = "api/v1/personas/$personaId",
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    override suspend fun personaFolders(): List<PersonaFolder> = client.get(
        path = "api/v1/persona-folders",
        serializer = ListSerializer(PersonaFolder.serializer()),
        scope = "persona",
    )

    override suspend fun personaFolderTree(): List<PersonaFolder> = client.get(
        path = "api/v1/personas/tree",
        serializer = ListSerializer(PersonaFolder.serializer()),
        scope = "persona",
    )

    override suspend fun reorderPersonas(items: List<PersonaSortItem>) {
        client.post(
            path = "api/v1/personas/reorder",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put(
                        "items",
                        buildJsonArray {
                            items.forEach { item ->
                                add(
                                    buildJsonObject {
                                        put("id", JsonPrimitive(item.id))
                                        put("type", JsonPrimitive(item.type))
                                        put("sort_order", JsonPrimitive(item.sortOrder))
                                    },
                                )
                            }
                        },
                    )
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    override suspend fun movePersona(personaId: String, folderId: String?) {
        client.post(
            path = "api/v1/personas/move",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("persona_id", JsonPrimitive(personaId))
                    put("folder_id", folderId?.let { JsonPrimitive(it) } ?: JsonNull)
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    override suspend fun createPersonaFolder(name: String, parentId: String?) {
        client.post(
            path = "api/v1/persona-folders",
            body = AstrClient.json.encodeToString(
                JsonObject.serializer(),
                buildJsonObject {
                    put("name", JsonPrimitive(name))
                    parentId?.takeIf { it.isNotBlank() }?.let { put("parent_id", JsonPrimitive(it)) }
                },
            ),
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }

    override suspend fun deletePersonaFolder(folderId: String) {
        client.delete(
            path = "api/v1/persona-folders/$folderId",
            serializer = JsonObject.serializer(),
            scope = "persona",
        )
    }
}
