package app.lingyun.astrbot.remote.ui.plugins
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.ui.common.displayName
import app.lingyun.astrbot.remote.ui.common.readUriBytes
import kotlinx.coroutines.launch

@Composable
fun PluginsScreen(
    onOpenPlugin: (String) -> Unit,
    viewModel: PluginsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = readUriBytes(context, uri) ?: return@launch
                val rawName = displayName(uri, "")
                val filename = when {
                    rawName.isBlank() -> "plugin.zip"
                    rawName.endsWith(".zip", ignoreCase = true) -> rawName
                    else -> "$rawName.zip"
                }
                viewModel.installZip(bytes, filename)
            }
        }
    }

    LoadOnce("plugins") { viewModel.refresh() }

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
                text = "MANAGE / 03",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "插件",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { zipPicker.launch("*/*") }, enabled = !state.installing) {
                    Text(text = if (state.installing) "安装中…" else "本地安装", fontSize = 12.sp)
                }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(text = if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    state.locked -> "需要 plugin 权限"
                    state.rows.isEmpty() -> "还没有插件"
                    else -> "${state.rows.size} 个插件 · ${state.rows.count { it.activated }} 启用"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        when {
            state.locked -> item { LockedCard() }

            state.error != null -> item {
                Text(state.error ?: "", color = colors.error, style = MaterialTheme.typography.bodyMedium)
            }

            state.rows.isEmpty() && state.loading -> item {
                Text("读取中…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }

            else -> items(items = state.rows, key = { it.name }) { plugin ->
                PluginRow(
                    plugin = plugin,
                    onClick = { onOpenPlugin(plugin.name) },
                    onToggle = { enabled -> viewModel.toggle(plugin, enabled) },
                )
            }
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(16.dp))
                Text(message, fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PluginRow(plugin: app.lingyun.astrbot.remote.core.api.PluginSummary, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(plugin.title, fontSize = 15.sp, color = colors.onBackground)
                    if (plugin.hasUpdate) {
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("有更新", fontSize = 9.sp, color = colors.primary, fontFamily = FontFamily.Monospace)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = listOfNotNull(plugin.name, plugin.version).joinToString(" · "),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                if (plugin.failed) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = plugin.error ?: "加载失败",
                        fontSize = 10.sp,
                        color = colors.error,
                        maxLines = 2,
                    )
                }
            }
            Switch(checked = plugin.activated, onCheckedChange = onToggle)
        }
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
    }
}

@Composable
private fun LockedCard() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.6f))
            .padding(18.dp),
    ) {
        Text("LOCKED", fontSize = 10.sp, letterSpacing = 1.6.sp, fontFamily = FontFamily.Monospace, color = colors.error)
        Spacer(Modifier.height(8.dp))
        Text("当前凭据没有 plugin 权限。", style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            "换一把带 plugin scope 的 API Key，或在连接里建立管理员会话。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}
