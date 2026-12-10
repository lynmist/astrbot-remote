package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.Serializable

/**
 * `GET /skills/files` → `{name, path, entries:[{name,path,type,size,editable}]}`。
 * `path=""` 是技能根目录；目录项用返回的 `path` 继续下钻。
 */
@Serializable
data class SkillEntriesPayload(
    val name: String = "",
    val path: String = "",
    val entries: List<SkillEntry> = emptyList(),
)

@Serializable
data class SkillEntry(
    val name: String = "",
    val path: String = "",
    /** `directory` 或 `file`。 */
    val type: String = "file",
    val size: Long = 0,
    /** 服务端只允许编辑文本类文件；插件内置技能整体只读。 */
    val editable: Boolean = false,
) {
    val isDirectory: Boolean get() = type == "directory"
}

/** `GET /skills/file` → `{name,path,content,size,editable}`。 */
@Serializable
data class SkillFilePayload(
    val name: String = "",
    val path: String = "",
    val content: String = "",
    val size: Long = 0,
    val editable: Boolean = false,
)
