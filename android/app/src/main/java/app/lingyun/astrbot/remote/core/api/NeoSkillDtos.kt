package app.lingyun.astrbot.remote.core.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Shipyard Neo 的技能候选 / 发布记录。接口的 `data` 既可能是裸数组，
 * 也可能是 `{items:[...]}`，桌面端两种都兼容，这里同样只取能认出来的字段。
 */
data class NeoSkillItem(
    val id: String,
    val skillKey: String,
    /** 候选是 `status`，发布是 `stage`，统一放在这里展示。 */
    val status: String,
    val score: String?,
    val version: String?,
    val active: Boolean,
)

object NeoSkillParser {

    fun parse(raw: JsonElement): List<NeoSkillItem> {
        // AstrClient 已经拆过信封，这里再兼容一次整包返回，测试/调试时不用记两种形状。
        val payload = (raw as? JsonObject)?.takeIf { it.containsKey("data") }?.get("data") ?: raw
        val array = when (payload) {
            is JsonArray -> payload
            is JsonObject -> payload["items"] as? JsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = JsonTree.stringOf(obj["id"])
                .takeIf { it != "null" }
                .orEmpty()
                .ifBlank { JsonTree.stringOf(obj["candidate_id"]).takeIf { it != "null" }.orEmpty() }
                .ifBlank { JsonTree.stringOf(obj["release_id"]).takeIf { it != "null" }.orEmpty() }
            if (id.isBlank()) return@mapNotNull null

            NeoSkillItem(
                id = id,
                skillKey = JsonTree.stringOf(obj["skill_key"])
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: JsonTree.stringOf(obj["skill_name"]).takeIf { it.isNotBlank() && it != "null" }
                    ?: "—",
                status = JsonTree.stringOf(obj["status"])
                    .takeIf { it.isNotBlank() && it != "null" }
                    ?: JsonTree.stringOf(obj["stage"]).takeIf { it.isNotBlank() && it != "null" }
                    ?: "—",
                score = JsonTree.stringOf(obj["latest_score"]).takeIf { it.isNotBlank() && it != "null" },
                version = JsonTree.stringOf(obj["version"]).takeIf { it.isNotBlank() && it != "null" },
                active = (obj["is_active"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false,
            )
        }
    }
}
