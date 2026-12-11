package app.lingyun.astrbot.remote.ui.config
import app.lingyun.astrbot.remote.ui.common.LoadOnce

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.ChatConfig
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

@Composable
fun ConfigProfilesScreen(
    onOpen: (String) -> Unit,
    viewModel: ConfigProfilesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var renaming by remember { mutableStateOf<ChatConfig?>(null) }
    var deleting by remember { mutableStateOf<ChatConfig?>(null) }
    var addingRoute by remember { mutableStateOf(false) }
    var routeUmo by remember { mutableStateOf("") }
    var routeConfig by remember { mutableStateOf<String?>(null) }

    LoadOnce("config-profiles") { viewModel.refresh() }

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
                text = "MANAGE / 16",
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
            AstrDivider()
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
                RetryRow(message = message, onRetry = { viewModel.refresh() })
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(profile.id) }
                        .padding(vertical = 12.dp),
                ) {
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
                AstrDivider(AstrLine.FAINT)
            }
        }

        item {
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("路由", fontSize = 13.sp, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    routeUmo = ""
                    routeConfig = null
                    addingRoute = true
                }) {
                    Text("添加", fontSize = 11.sp)
                }
            }
            Text(
                text = "umo → 配置档；删掉路由就回到默认档",
                fontSize = 9.sp,
                color = colors.onSurfaceVariant,
            )
            AstrDivider()
        }

        if (state.routes.isEmpty()) {
            item {
                Text(
                    "没有自定义路由。",
                    fontSize = 10.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            items(items = state.routes.entries.toList(), key = { it.key }) { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.key,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onBackground,
                            maxLines = 1,
                        )
                        Text(
                            text = "→ ${entry.value}",
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { viewModel.deleteRoute(entry.key) },
                        enabled = state.routeBusy != entry.key,
                    ) {
                        Text("删除", fontSize = 10.sp, color = colors.error)
                    }
                }
                AstrDivider(AstrLine.FAINT)
            }
        }
    }

    if (state.creating) {
        AlertDialog(
            onDismissRequest = { viewModel.closeCreate() },
            properties = DialogProperties(dismissOnClickOutside = false),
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
            properties = DialogProperties(dismissOnClickOutside = false),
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

    if (addingRoute) {
        AlertDialog(
            onDismissRequest = { addingRoute = false },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("添加路由") },
            text = {
                Column {
                    OutlinedTextField(
                        value = routeUmo,
                        onValueChange = { routeUmo = it },
                        label = { Text("UMO") },
                        placeholder = { Text("aiocqhttp:GroupMessage:123456") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("选择配置档", fontSize = 10.sp, color = colors.onSurfaceVariant)
                    Column(
                        modifier = Modifier
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        state.rows.forEach { profile ->
                            TextButton(
                                onClick = { routeConfig = profile.id },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = (if (routeConfig == profile.id) "● " else "○ ") + profile.title,
                                    fontSize = 12.sp,
                                    color = if (routeConfig == profile.id) colors.tertiary else colors.onBackground,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = routeConfig
                        if (target != null) {
                            addingRoute = false
                            viewModel.setRoute(routeUmo, target)
                        }
                    },
                    enabled = routeConfig != null && routeUmo.isNotBlank(),
                ) { Text("保存", fontSize = 12.sp) }
            },
            dismissButton = {
                TextButton(onClick = { addingRoute = false }) { Text("取消") }
            },
        )
    }
}
