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
                    onManageFiles = viewModel::openFiles,
                )
            }

            item {
                if (state.configMissing) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "服务端没有返回现有配置，保存会把配置清空，已禁止本次保存。",
                        fontSize = 11.sp,
                        color = colors.error,
                    )
                }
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
                    text = "保存后插件会热重载。dict / template_list 可视化编辑，file 可上传与选择；" +
                        "其余未知类型仍按原值回传。",
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }

    state.fileDialog?.let { dialog ->
        PluginFileDialog(
            dialog = dialog,
            onToggle = viewModel::toggleFile,
            onDelete = viewModel::deleteFile,
            onUpload = viewModel::uploadFile,
            onClose = viewModel::closeFiles,
        )
    }
}
