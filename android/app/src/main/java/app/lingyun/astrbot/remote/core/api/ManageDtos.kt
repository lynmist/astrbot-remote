package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /api/v1/personas` 直接返回数组，元素没有 name，标题用 persona_id。 */
@Serializable
data class Persona(
    @SerialName("persona_id") val id: String = "",
    @SerialName("system_prompt") val prompt: String = "",
    @SerialName("folder_id") val folderId: String? = null,
    @SerialName("custom_error_message") val customErrorMessage: String? = null,
) {
    val title: String get() = id.ifBlank { "未命名人格" }
}

/** `GET /api/v1/persona-folders` → `[{folder_id,name,parent_id,...}]`。 */
@Serializable
data class PersonaFolder(
    @SerialName("folder_id") val id: String = "",
    val name: String = "",
    @SerialName("parent_id") val parentId: String? = null,
) {
    val title: String get() = name.ifBlank { id }
}

/** `GET /api/v1/plugin-sources` → `{sources:[...], default_registry_url}`。 */
@Serializable
data class PluginSourcesPayload(
    val sources: List<PluginSource> = emptyList(),
    @SerialName("default_registry_url") val defaultRegistryUrl: String? = null,
)

@Serializable
data class PluginSource(
    val id: String = "",
    val url: String = "",
    val name: String? = null,
) {
    val title: String get() = name?.takeIf { it.isNotBlank() } ?: id.ifBlank { url }
}
