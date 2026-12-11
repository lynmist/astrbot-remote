package app.lingyun.astrbot.remote.ui.providers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.ProviderSource
import app.lingyun.astrbot.remote.core.api.ProviderSummary
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun ProviderDetailScreen(
    sourceId: String,
    onDeleted: () -> Unit,
    viewModel: ProvidersViewModel = hiltViewModel(),
) {
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingProviderDelete by remember { mutableStateOf<ProviderSummary?>(null) }

    LaunchedEffect(sourceId) { viewModel.select(sourceId) }

    val source = detail.source

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "MODEL SOURCE",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = source?.id ?: sourceId,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = listOfNotNull(
                source?.provider?.takeIf { it.isNotBlank() },
                source?.type?.takeIf { it.isNotBlank() },
            ).joinToString(" · ").ifBlank { "来源" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))

        if (source != null) {
            if (detail.editing) {
                OutlinedTextField(
                    value = detail.baseUrlDraft,
                    onValueChange = viewModel::updateBaseUrl,
                    label = { Text("Base URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = detail.keyDraft,
                    onValueChange = viewModel::updateKey,
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("启用", fontSize = 12.sp, color = colors.onBackground, modifier = Modifier.weight(1f))
                    Switch(checked = detail.enabledDraft, onCheckedChange = viewModel::updateEnabled)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.saveSource() }, enabled = detail.busyId != "save") {
                        Text(if (detail.busyId == "save") "保存中…" else "保存", fontSize = 12.sp)
                    }
                    TextButton(onClick = { viewModel.cancelEditing() }) {
                        Text("取消", fontSize = 12.sp)
                    }
                }
                Text(
                    text = "只回写 api_base / key / enable，其余字段（custom_headers、proxy、timeout）原样保留。",
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = colors.onSurfaceVariant,
                )
            } else {
                InfoRow("Base URL", source.apiBase ?: "未设置")
                InfoRow("API Key", source.maskedKey)
                InfoRow("状态", if (source.enable) "启用" else "停用")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.startEditing() }) {
                        Text(text = "编辑", fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = { viewModel.pullModels(source) },
                        enabled = detail.busyId != "models",
                    ) {
                        Text(
                            text = if (detail.busyId == "models") "拉取中…" else "拉取模型",
                            fontSize = 12.sp,
                        )
                    }
                    TextButton(onClick = { viewModel.select(sourceId) }) {
                        Text(text = "重新读取", fontSize = 12.sp)
                    }
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = detail.busyId != "delete",
                    ) {
                        Text(
                            text = if (detail.busyId == "delete") "删除中…" else "删除",
                            fontSize = 12.sp,
                            color = colors.error,
                        )
                    }
                }
            }
            AstrDivider()
            Spacer(Modifier.height(16.dp))
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "模型",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { viewModel.openCreateProvider() }, enabled = !detail.savingProvider) {
                Text("添加模型", fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))

        if (detail.providers.isEmpty()) {
            Text(
                text = if (detail.loading) "读取中…" else "这个来源下还没有模型。点「添加模型」新建。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        } else {
            detail.providers.forEach { provider ->
                ProviderRow(
                    provider = provider,
                    busy = detail.busyId == provider.id,
                    onToggle = { enabled -> viewModel.toggle(provider, enabled) },
                    onEdit = { viewModel.openEditProvider(provider) },
                    onTest = { viewModel.test(provider) },
                    onDelete = { pendingProviderDelete = provider },
                )
            }
        }

        if (detail.models.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "服务器返回的模型",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = detail.models.joinToString("  ·  "),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onBackground,
            )
        }

        detail.message?.let { message ->
            Spacer(Modifier.height(18.dp))
            Text(
                text = message,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除来源？") },
            text = { Text("会移除 ${source?.id ?: sourceId} 以及挂在这个来源下的模型配置，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    source?.let { viewModel.deleteSource(it, onDeleted) }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }

    pendingProviderDelete?.let { provider ->
        AlertDialog(
            onDismissRequest = { pendingProviderDelete = null },
            title = { Text("删除模型条目？") },
            text = { Text("${provider.title} 会从来源里移除；来源本身和其它模型不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingProviderDelete = null
                    viewModel.deleteProvider(provider)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingProviderDelete = null }) { Text("取消") }
            },
        )
    }

    detail.providerForm?.let { form ->
        AlertDialog(
            onDismissRequest = { if (!detail.savingProvider) viewModel.dismissProviderForm() },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text(if (form.originalId == null) "新增模型" else "编辑模型") },
            text = {
                Column {
                    OutlinedTextField(
                        value = form.model,
                        onValueChange = viewModel::updateProviderFormModel,
                        label = { Text("模型名（model）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "启用",
                            fontSize = 12.sp,
                            color = colors.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = form.enabled,
                            onCheckedChange = viewModel::updateProviderFormEnabled,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "条目标题固定写成 ${detail.sourceId}/${form.model.ifBlank { "模型名" }}；" +
                            "编辑只回写 id / model / enable，其余字段原样保留。",
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.saveProviderForm() }, enabled = !detail.savingProvider) {
                    Text(if (detail.savingProvider) "保存中…" else "保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissProviderForm() }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = label,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
        )
    }
}

@Composable
private fun ProviderRow(
    provider: ProviderSummary,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onEdit),
            ) {
                Text(
                    text = provider.title,
                    fontSize = 14.sp,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = provider.type.ifBlank { provider.id },
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
            TextButton(onClick = onTest, enabled = !busy) {
                Text(text = if (busy) "测试中" else "测试", fontSize = 11.sp)
            }
            TextButton(onClick = onDelete, enabled = !busy) {
                Text(text = "删除", fontSize = 11.sp, color = colors.error)
            }
            Switch(
                checked = provider.enable,
                onCheckedChange = onToggle,
            )
        }
        AstrDivider(AstrLine.FAINT)
    }
}
