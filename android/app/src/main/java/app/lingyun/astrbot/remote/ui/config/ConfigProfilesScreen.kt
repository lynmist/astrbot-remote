package app.lingyun.astrbot.remote.ui.config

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.ChatConfig

@Composable
fun ConfigProfilesScreen(viewModel: ConfigProfilesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var renaming by remember { mutableStateOf<ChatConfig?>(null) }
    var deleting by remember { mutableStateOf<ChatConfig?>(null) }

    LaunchedEffect(Unit) { viewModel.refresh() }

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
                text = "SYSTEM / 16",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("配置档", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.openCreate() }) { Text("新建", fontSize = 12.sp) }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个配置档 · 会话可按 umo 路由到不同档",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(message, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = colors.tertiary)
            }
        }
        state.error?.let { message ->
            item {
                Spacer(Modifier.height(10.dp))
                Text(message, color = colors.error, style = MaterialTheme.typography.bodyMedium)
            }
        }

        when {
            state.rows.isEmpty() && state.loading -> item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
            state.rows.isEmpty() -> item {
                Spacer(Modifier.height(14.dp))
                Text(
                    "还没有配置档。点「新建」以默认配置为模板建一个。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.id }) { profile ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(profile.title, fontSize = 14.sp, color = colors.onBackground)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${profile.id} · ${profile.path ?: "—"}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Row {
                        TextButton(onClick = { renaming = profile }) {
                            Text("改名", fontSize = 11.sp)
                        }
                        TextButton(
                            onClick = { deleting = profile },
                            enabled = profile.id != "default",
                        ) {
                            Text(
                                text = if (profile.id == "default") "内置档" else "删除",
                                fontSize = 11.sp,
                                color = if (profile.id == "default") colors.onSurfaceVariant else colors.error,
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.35f))
            }
        }
    }

    if (state.creating) {
        AlertDialog(
            onDismissRequest = { viewModel.closeCreate() },
            title = { Text("新建配置档") },
            text = {
                Column {
                    OutlinedTextField(
                        value = state.newName,
                        onValueChange = viewModel::updateNewName,
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "新档会以当前默认配置为模板。",
                        fontSize = 10.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.create() }, enabled = !state.createBusy) {
                    Text(if (state.createBusy) "创建中…" else "创建", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeCreate() }) { Text("取消") }
            },
        )
    }

    renaming?.let { profile ->
        var name by remember(profile.id) { mutableStateOf(profile.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("改配置档名") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = profile
                    renaming = null
                    viewModel.rename(target, name)
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("取消") }
            },
        )
    }

    deleting?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除配置档？") },
            text = { Text("${profile.title} 的配置文件会从服务器删掉；已经路由到它的 umo 需要重新指定。") },
            confirmButton = {
                TextButton(onClick = {
                    val target = profile
                    deleting = null
                    viewModel.delete(target)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
    }
}
