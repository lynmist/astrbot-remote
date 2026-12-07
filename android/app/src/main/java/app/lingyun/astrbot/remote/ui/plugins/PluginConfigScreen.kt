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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

@Composable
fun PluginConfigScreen(
    pluginId: String,
    viewModel: PluginConfigViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(pluginId) { viewModel.load(pluginId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 24.dp,
            bottom = 32.dp,
        ),
    ) {
        item {
            Text(
                text = "PLUGIN / CONFIG",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = pluginId,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (state.hasSchema) "字段来自插件的 _conf_schema.json" else "这个插件没有声明配置 schema",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
            Spacer(Modifier.height(10.dp))
        }

        if (state.loading) {
            item { Text("读取中…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        } else if (!state.hasSchema) {
            item {
                Text(
                    text = "没有可渲染的字段。保存时会原样回传现有配置，不会丢键。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (!state.loading) {
            items(state.fields) { spec ->
                FieldView(
                    spec = spec,
                    parent = state.config,
                    path = listOf(spec.key),
                    depth = 0,
                    onSet = viewModel::update,
                )
            }

            item {
                state.error?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, fontSize = 11.sp, color = colors.error)
                }
                state.message?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, fontSize = 11.sp, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { viewModel.save() },
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.saving) "保存中…" else "保存")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "保存后插件会热重载。dict / template_list / file 字段保持原值，需要在桌面端编辑。",
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** 一个字段的渲染入口；object 递归展开，不可编辑的类型只做只读说明。 */
@Composable
private fun FieldView(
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

        "string", "text" -> if (spec.options.isNotEmpty()) {
            ChoiceField(spec, JsonTree.stringsOf(value), multi = false, path = path, onSet = onSet)
        } else {
            StringField(spec, JsonTree.stringOf(value), path, multiline = spec.type == "text", onSet = onSet)
        }

        "int", "float" -> NumberField(spec, JsonTree.numberOf(value), path, onSet)

        "list" -> if (spec.options.isNotEmpty()) {
            ChoiceField(spec, JsonTree.stringsOf(value), multi = true, path = path, onSet = onSet)
        } else {
            FreeListField(spec, JsonTree.stringsOf(value), path, onSet)
        }

        else -> UnsupportedField(spec)
    }
}

@Composable
private fun FieldHint(spec: FieldSpec, extra: String? = null) {
    val colors = MaterialTheme.colorScheme
    val text = listOfNotNull(spec.hint, extra).joinToString(" · ").ifBlank { null } ?: return
    Spacer(Modifier.height(3.dp))
    Text(text = text, fontSize = 10.sp, lineHeight = 14.sp, color = colors.onSurfaceVariant)
}

@Composable
private fun BoolField(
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
private fun StringField(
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
private fun NumberField(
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
private fun ChoiceField(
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

@Composable
private fun FreeListField(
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
private fun ObjectField(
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
private fun UnsupportedField(spec: FieldSpec) {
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
