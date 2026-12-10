package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 插件市场源格式见 AstrBot `docs/zh/dev/plugin-market/2026-11-25.md`：
 * 根对象是 `$meta` + 每个插件一条记录，key 是 `author/name`（旧源可能只有 name）。
 */
data class MarketRegistry(
    val meta: MarketMeta = MarketMeta(),
    val plugins: List<MarketPlugin> = emptyList(),
)

data class MarketMeta(
    val schemaVersion: Int = 1,
    val name: String? = null,
    val categories: List<MarketCategory> = emptyList(),
)

data class MarketCategory(
    val id: String,
    val displayName: String,
) {
    val title: String get() = displayName.ifBlank { id }
}

data class MarketPlugin(
    val pluginId: String,
    val author: String,
    val name: String,
    val version: String?,
    val repo: String?,
    val desc: String?,
    val displayName: String?,
    val shortDesc: String?,
    val category: String?,
    val tags: List<String>,
    val stars: Int,
    val downloadCount: Int,
    val downloadUrl: String?,
) {
    val title: String get() = displayName?.takeIf { it.isNotBlank() } ?: name

    val summary: String
        get() = shortDesc?.takeIf { it.isNotBlank() } ?: desc?.takeIf { it.isNotBlank() } ?: ""

    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase()
        return title.lowercase().contains(q) ||
            name.lowercase().contains(q) ||
            author.lowercase().contains(q) ||
            summary.lowercase().contains(q)
    }
}

object MarketParser {

    fun parse(raw: JsonElement): MarketRegistry {
        val root = raw as? JsonObject ?: return MarketRegistry()
        val metaObj = root["\$meta"] as? JsonObject

        val meta = MarketMeta(
            schemaVersion = JsonTree.numberOf(metaObj?.get("schema_version"))?.toInt() ?: 1,
            name = JsonTree.stringOf(metaObj?.get("name")).takeIf { it.isNotBlank() },
            categories = (metaObj?.get("categories") as? JsonArray).orEmpty().mapNotNull { element ->
                val category = element as? JsonObject ?: return@mapNotNull null
                val id = JsonTree.stringOf(category["id"])
                if (id.isBlank()) return@mapNotNull null
                MarketCategory(
                    id = id,
                    displayName = localized(category, "display_name")
                        ?: JsonTree.stringOf(category["display_name"]),
                )
            },
        )

        val plugins = root.entries
            .filter { it.key != "\$meta" }
            .mapNotNull { (key, value) ->
                val record = value as? JsonObject ?: return@mapNotNull null
                val author = JsonTree.stringOf(record["author"])
                val name = JsonTree.stringOf(record["name"]).ifBlank { key }
                val pluginId = when {
                    key.contains('/') -> key
                    author.isNotBlank() -> "$author/$key"
                    else -> key
                }

                MarketPlugin(
                    pluginId = pluginId,
                    author = author,
                    name = name,
                    version = JsonTree.stringOf(record["version"]).takeIf { it.isNotBlank() },
                    repo = JsonTree.stringOf(record["repo"]).takeIf { it.isNotBlank() },
                    desc = localized(record, "desc") ?: JsonTree.stringOf(record["desc"]).takeIf { it.isNotBlank() },
                    displayName = localized(record, "display_name")
                        ?: JsonTree.stringOf(record["display_name"]).takeIf { it.isNotBlank() },
                    shortDesc = localized(record, "short_desc")
                        ?: JsonTree.stringOf(record["short_desc"]).takeIf { it.isNotBlank() },
                    category = JsonTree.stringOf(record["category"]).takeIf { it.isNotBlank() },
                    tags = JsonTree.stringsOf(record["tags"]),
                    stars = JsonTree.numberOf(record["stars"])?.toInt() ?: 0,
                    downloadCount = JsonTree.numberOf(record["download_count"])?.toInt() ?: 0,
                    downloadUrl = JsonTree.stringOf(record["download_url"]).takeIf { it.isNotBlank() },
                )
            }

        return MarketRegistry(meta = meta, plugins = plugins)
    }

    /** 中文界面优先 `zh-CN` / `zh`，市场规范要求匹配不区分大小写，取不到再用默认字段。 */
    private fun localized(record: JsonObject, field: String): String? {
        val i18n = record["i18n"] as? JsonObject ?: return null
        for (tag in listOf("zh-CN", "zh")) {
            val entry = i18n.entries
                .firstOrNull { it.key.equals(tag, ignoreCase = true) }
                ?.value as? JsonObject
                ?: continue
            val text = (entry[field] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            if (text != null) return text
        }
        return null
    }
}
