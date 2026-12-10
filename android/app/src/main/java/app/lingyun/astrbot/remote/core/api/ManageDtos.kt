package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /api/v1/personas` 直接返回数组，元素没有 name，标题用 persona_id。 */
@Serializable
data class Persona(
    @SerialName("persona_id") val id: String = "",
    @SerialName("system_prompt") val prompt: String = "",
    @SerialName("folder_id") val folderId: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("custom_error_message") val customErrorMessage: String? = null,
) {
    val title: String get() = id.ifBlank { "未命名人格" }
}

/**
 * `GET /api/v1/persona-folders` 只回根目录；`GET /personas/tree` 会带 `children`，
 * 用同一个 DTO 承载，`children` 默认空列表即可兼容两种返回。
 */
@Serializable
data class PersonaFolder(
    @SerialName("folder_id") val id: String = "",
    val name: String = "",
    @SerialName("parent_id") val parentId: String? = null,
    @SerialName("sort_order") val sortOrder: Int = 0,
    val children: List<PersonaFolder> = emptyList(),
) {
    val title: String get() = name.ifBlank { id }
}

/** `POST /personas/reorder` 的一项：type 只能是 `persona` 或 `folder`。 */
@Serializable
data class PersonaSortItem(
    val id: String,
    val type: String,
    @SerialName("sort_order") val sortOrder: Int,
)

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
