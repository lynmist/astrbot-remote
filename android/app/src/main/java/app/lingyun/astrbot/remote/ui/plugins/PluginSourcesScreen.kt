package app.lingyun.astrbot.remote.ui.plugins
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.PluginSource
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun PluginSourcesScreen(viewModel: PluginSourcesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var adding by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PluginSource?>(null) }

    LoadOnce("plugin-sources") { viewModel.refresh() }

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
                text = "MANAGE / 04",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("插件源", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { adding = true }) { Text("添加", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个自定义源",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            state.defaultRegistryUrl?.takeIf { it.isNotBlank() }?.let { registry ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "默认源 $registry",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        when {
            state.locked -> item { Card("LOCKED", "当前凭据没有 plugin 权限。") }
            state.error != null -> item {
                RetryRow(message = state.error ?: "", onRetry = { viewModel.refresh() })
            }
            state.rows.isEmpty() && state.loading -> item {
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            state.rows.isEmpty() -> item {
                Text(
                    "还没有自定义插件源。默认源之外的 registry 可以在这里加。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.id.ifBlank { it.url } }) { source ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(source.title, fontSize = 14.sp, color = colors.onBackground)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            source.url,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { pendingDelete = source }) {
                        Text("删除", fontSize = 11.sp, color = colors.error)
                    }
                }
                AstrDivider(AstrLine.FAINT)
            }
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(14.dp))
                Text(message, fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
    }

    if (adding) {
        var url by rememberSaveable { mutableStateOf("") }
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("添加插件源") },
            text = {
                Column {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Registry URL") },
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("名称（可选）") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    adding = false
                    viewModel.add(url, name)
                }) { Text("添加") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("取消") } },
        )
    }

    pendingDelete?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除插件源？") },
            text = { Text(source.url) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.remove(source)
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun Card(title: String, message: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.6f))
            .padding(18.dp),
    ) {
        Text(title, fontSize = 10.sp, letterSpacing = 1.6.sp, fontFamily = FontFamily.Monospace, color = colors.error)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
    }
}
