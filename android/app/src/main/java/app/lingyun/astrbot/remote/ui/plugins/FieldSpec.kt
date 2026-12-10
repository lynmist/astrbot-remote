package app.lingyun.astrbot.remote.ui.plugins

import app.lingyun.astrbot.remote.core.api.JsonTree
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * `_conf_schema.json` 里的一项。只收 App 能安全处理的键，其余原样留在 config 里不动。
 * 约定见插件仓库 `astrbot_plugin_showcase/_conf_schema.json`。
 */
data class FieldSpec(
    val key: String,
    val type: String,
    val title: String,
    val hint: String?,
    val secret: Boolean,
    val invisible: Boolean,
    val collapsed: Boolean,
    val options: List<String>,
    val labels: List<String>,
    val condition: Map<String, JsonElement>,
    val children: List<FieldSpec>,
    val rangeHint: String?,
    val unsupported: Boolean,
    /** `_special` 原文（select_provider / umo / sender_id …），没写就是 null。 */
    val special: String? = null,
    /** 选择器候选，ViewModel 拿到 schema 后再填，所以不参与 parse。 */
    val candidates: List<PickerOption> = emptyList(),
    /** `template_list` 的模板定义；其它类型为空。 */
    val templates: List<TemplateSpec> = emptyList(),
    /** schema 里的 `default`，新增模板条目时用它初始化。 */
    val defaultValue: JsonElement? = null,
) {
    fun visibleIn(parent: JsonObject): Boolean =
        condition.all { (key, expected) -> parent[key] == expected }

    fun labelOf(index: Int): String =
        labels.getOrNull(index) ?: options.getOrNull(index) ?: ""

    /** 递归取出自己和所有子字段，用来判断页面里出现了哪些 `_special`。 */
    fun flatten(): List<FieldSpec> = listOf(this) + children.flatMap { it.flatten() }
}

/** `template_list` 里一个可添加的条目模板。 */
data class TemplateSpec(
    val key: String,
    val name: String,
    /** 列表摘要用哪个字段，比如 `keyword`。 */
    val displayItem: String?,
    val fields: List<FieldSpec>,
)

/** 选择器的一项：value 写回配置，label 给用户看，kind 只用于按能力过滤提供商。 */
data class PickerOption(
    val value: String,
    val label: String,
    val kind: String? = null,
)

object FieldSpecs {

    private val unsupportedTypes = setOf("template_list", "file", "dict")

    fun parse(schema: JsonObject): List<FieldSpec> {
        val result = mutableListOf<FieldSpec>()
        schema.forEach { (key, element) ->
            val meta = element as? JsonObject ?: return@forEach
            val type = JsonTree.stringOf(meta["type"])
            if (type.isBlank()) return@forEach

            val options = JsonTree.stringsOf(meta["options"])
            val labels = JsonTree.stringsOf(meta["labels"])
            val condition = (meta["condition"] as? JsonObject)?.toMap() ?: emptyMap()
            val children = if (type == "object") {
                (meta["items"] as? JsonObject)?.let { parse(it) } ?: emptyList()
            } else {
                emptyList()
            }
            val templates = if (type == "template_list") {
                (meta["templates"] as? JsonObject).orEmpty().mapNotNull { (templateKey, element) ->
                    val template = element as? JsonObject ?: return@mapNotNull null
                    TemplateSpec(
                        key = templateKey,
                        name = JsonTree.stringOf(template["name"]).ifBlank { templateKey },
                        displayItem = JsonTree.stringOf(template["display_item"])
                            .takeIf { it.isNotBlank() },
                        fields = (template["items"] as? JsonObject)?.let { parse(it) } ?: emptyList(),
                    )
                }
            } else {
                emptyList()
            }

            result += FieldSpec(
                key = key,
                type = type,
                title = JsonTree.stringOf(meta["description"]).ifBlank { key },
                hint = JsonTree.stringOf(meta["hint"]).takeIf { it.isNotBlank() },
                secret = JsonTree.booleanOf(meta["secret"]),
                invisible = JsonTree.booleanOf(meta["invisible"]),
                collapsed = JsonTree.booleanOf(meta["collapsed"]),
                options = options,
                labels = labels,
                condition = condition,
                children = children,
                rangeHint = sliderHint(meta["slider"] as? JsonObject),
                unsupported = type in unsupportedTypes,
                special = JsonTree.stringOf(meta["_special"]).takeIf { it.isNotBlank() },
                templates = templates,
                defaultValue = meta["default"],
            )
        }
        return result
    }

    private fun sliderHint(slider: JsonObject?): String? {
        if (slider == null) return null
        val min = JsonTree.stringOf(slider["min"])
        val max = JsonTree.stringOf(slider["max"])
        val step = JsonTree.stringOf(slider["step"])
        if (min.isBlank() && max.isBlank()) return null
        val range = listOf(min, max).filter { it.isNotBlank() }.joinToString(" – ")
        return if (step.isNotBlank()) "$range，步长 $step" else range
    }
}
