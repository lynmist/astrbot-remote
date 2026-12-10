package app.lingyun.astrbot.remote.ui.plugins

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.JsonTree
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

@Composable
internal fun FieldView(
    spec: FieldSpec,
    parent: JsonObject,
    path: List<String>,
    depth: Int,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    if (spec.invisible || !spec.visibleIn(parent)) return

    val value = parent[spec.key]
    when (spec.type) {
        "object" -> ObjectField(spec, value as? JsonObject ?: JsonObject(emptyMap()), path, depth, onSet)

        "bool" -> BoolField(spec, JsonTree.booleanOf(value), path, onSet)

        "string", "text" -> when {
            spec.candidates.isNotEmpty() ->
                SpecialField(spec, JsonTree.stringsOf(value), multi = false, path = path, onSet = onSet)
            spec.options.isNotEmpty() ->
                ChoiceField(spec, JsonTree.stringsOf(value), multi = false, path = path, onSet = onSet)
            else ->
                StringField(spec, JsonTree.stringOf(value), path, multiline = spec.type == "text", onSet = onSet)
        }

        "int", "float" -> NumberField(spec, JsonTree.numberOf(value), path, onSet)

        "list" -> when {
            spec.candidates.isNotEmpty() ->
                SpecialField(spec, JsonTree.stringsOf(value), multi = true, path = path, onSet = onSet)
            spec.options.isNotEmpty() ->
                ChoiceField(spec, JsonTree.stringsOf(value), multi = true, path = path, onSet = onSet)
            else ->
                FreeListField(spec, JsonTree.stringsOf(value), path, onSet)
        }

        "dict", "template_list" -> JsonField(spec, value, path, onSet)

        "file" -> StringField(spec, JsonTree.stringOf(value), path, multiline = false, onSet = onSet)

        // `_special`（select_provider / umo / sender_id）先按字符串处理，选择器以后再说。
        "_special" -> StringField(spec, JsonTree.stringOf(value), path, multiline = false, onSet = onSet)

        else -> UnsupportedField(spec)
    }
}

@Composable
internal fun FieldHint(spec: FieldSpec, extra: String? = null) {
    val colors = MaterialTheme.colorScheme
    val text = listOfNotNull(spec.hint, extra).joinToString(" · ").ifBlank { null } ?: return
    Spacer(Modifier.height(3.dp))
    Text(text = text, fontSize = 10.sp, lineHeight = 14.sp, color = colors.onSurfaceVariant)
}

@Composable
internal fun BoolField(
    spec: FieldSpec,
    checked: Boolean,
    path: List<String>,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(spec.title, fontSize = 13.sp, color = colors.onBackground, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = { onSet(path, JsonPrimitive(it)) })
        }
        FieldHint(spec)
    }
}

@Composable
internal fun StringField(
    spec: FieldSpec,
    initial: String,
    path: List<String>,
    multiline: Boolean,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    var text by remember(path) { mutableStateOf(initial) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onSet(path, JsonPrimitive(it))
        },
        label = { Text(spec.title, fontSize = 12.sp) },
        supportingText = { if (!spec.hint.isNullOrBlank()) Text(spec.hint, fontSize = 10.sp) },
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        textStyle = MaterialTheme.typography.bodySmall,
        visualTransformation = if (spec.secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    )
}

@Composable
internal fun NumberField(
    spec: FieldSpec,
    initial: Double?,
    path: List<String>,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    var text by remember(path) {
        mutableStateOf(initial?.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() } ?: "")
    }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            if (spec.type == "int") {
                it.toIntOrNull()?.let { value -> onSet(path, JsonPrimitive(value)) }
            } else {
                it.toDoubleOrNull()?.let { value -> onSet(path, JsonPrimitive(value)) }
            }
        },
        label = { Text(spec.title, fontSize = 12.sp) },
        supportingText = {
            val hint = spec.hint ?: spec.rangeHint
            if (!hint.isNullOrBlank()) Text(hint, fontSize = 10.sp)
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    )
}

@Composable
internal fun ChoiceField(
    spec: FieldSpec,
    selected: List<String>,
    multi: Boolean,
    path: List<String>,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(spec.title, fontSize = 13.sp, color = colors.onBackground)
        FieldHint(spec)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            spec.options.forEachIndexed { index, option ->
                val isOn = option in selected
                TextButton(onClick = {
                    val next = if (multi) {
                        if (isOn) selected - option else selected + option
                    } else {
                        listOf(option)
                    }
                    onSet(path, buildJsonArray { next.forEach { add(JsonPrimitive(it)) } })
                }) {
                    Text(
                        text = spec.labelOf(index).ifBlank { option },
                        fontSize = 11.sp,
                        color = if (isOn) colors.onBackground else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * `_special` 字段的选择器：候选由 ViewModel 预先加载（提供商 / UMO / 发送者）。
 * 多选（type == list）不关弹窗，单选点一条就写回并关闭。
 */
@Composable
internal fun SpecialField(
    spec: FieldSpec,
    selected: List<String>,
    multi: Boolean,
    path: List<String>,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(spec.title, fontSize = 13.sp, color = colors.onBackground)
        FieldHint(spec)
        Spacer(Modifier.height(4.dp))
        Text(
            text = selected.joinToString(", ").ifBlank { "未选择" },
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        TextButton(onClick = { open = true }) { Text("选择", fontSize = 12.sp) }
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(spec.title) },
            text = {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    item {
                        TextButton(onClick = {
                            onSet(path, if (multi) buildJsonArray { } else JsonPrimitive(""))
                            if (!multi) open = false
                        }) { Text("清空", fontSize = 12.sp, color = colors.error) }
                    }
                    items(items = spec.candidates, key = { it.value }) { option ->
                        val isOn = option.value in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next = if (multi) {
                                        if (isOn) selected - option.value else selected + option.value
                                    } else {
                                        listOf(option.value)
                                    }
                                    onSet(
                                        path,
                                        if (multi) {
                                            buildJsonArray { next.forEach { add(JsonPrimitive(it)) } }
                                        } else {
                                            JsonPrimitive(next.first())
                                        },
                                    )
                                    if (!multi) open = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 12.sp,
                                color = if (isOn) colors.onBackground else colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (isOn) Text("已选", fontSize = 10.sp, color = colors.tertiary)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("完成") } },
        )
    }
}

@Composable
internal fun FreeListField(
    spec: FieldSpec,
    initial: List<String>,
    path: List<String>,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    var text by remember(path) { mutableStateOf(initial.joinToString(", ")) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            val items = it.split(",").map { part -> part.trim() }.filter { part -> part.isNotEmpty() }
            onSet(path, buildJsonArray { items.forEach { item -> add(JsonPrimitive(item)) } })
        },
        label = { Text(spec.title, fontSize = 12.sp) },
        supportingText = {
            Text(spec.hint ?: "多项用英文逗号分隔", fontSize = 10.sp)
        },
        textStyle = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    )
}

@Composable
internal fun ObjectField(
    spec: FieldSpec,
    value: JsonObject,
    path: List<String>,
    depth: Int,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember(path) { mutableStateOf(!spec.collapsed) }

    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = spec.title,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (expanded) "收起" else "展开",
                fontSize = 10.sp,
                color = colors.onSurfaceVariant,
            )
        }
        if (expanded) {
            spec.children.forEach { child ->
                FieldView(
                    spec = child,
                    parent = value,
                    path = path + child.key,
                    depth = depth + 1,
                    onSet = onSet,
                )
            }
        }
    }
}

@Composable
internal fun UnsupportedField(spec: FieldSpec) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(spec.title, fontSize = 13.sp, color = colors.onBackground)
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${spec.type} · 需要桌面端编辑，保存时原样带回",
            fontSize = 10.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

/**
 * dict / template_list 的结构完全由插件决定，通用表单做不出来，
 * 就直接给一个 JSON 编辑框：改到合法 JSON 才回写，改坏了不会污染配置。
 */
@Composable
internal fun JsonField(
    spec: FieldSpec,
    initial: JsonElement?,
    path: List<String>,
    onSet: (List<String>, JsonElement) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var text by remember(path) { mutableStateOf(pretty(initial, spec.type)) }
    var error by remember(path) { mutableStateOf<String?>(null) }

    OutlinedTextField(
        value = text,
        onValueChange = { value ->
            text = value
            val parsed = runCatching { Json.parseToJsonElement(value) }.getOrNull()
            if (parsed == null) {
                error = "JSON 不合法，尚未写入配置"
            } else {
                error = null
                onSet(path, parsed)
            }
        },
        label = { Text(spec.title, fontSize = 12.sp) },
        supportingText = {
            Text(error ?: spec.hint ?: "JSON 结构，按插件文档填", fontSize = 10.sp)
        },
        minLines = 4,
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    )
    if (error != null) {
        Text(text = error ?: "", fontSize = 10.sp, color = colors.error)
    }
}

private fun pretty(element: JsonElement?, type: String): String {
    val value = element ?: return if (type == "template_list") "[]" else "{}"
    return runCatching { PRETTY.encodeToString(JsonElement.serializer(), value) }
        .getOrElse { if (type == "template_list") "[]" else "{}" }
}

private val PRETTY = Json { prettyPrint = true }
