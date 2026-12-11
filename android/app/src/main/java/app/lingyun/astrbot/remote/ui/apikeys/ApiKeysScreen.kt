package app.lingyun.astrbot.remote.ui.apikeys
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.api.ApiKey
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

private val SCOPE_OPTIONS = listOf(
    "bot",
    "provider",
    "persona",
    "im",
    "config",
    "chat",
    "data",
    "file",
    "plugin",
    "mcp",
    "skill",
    "chat:admin",
    "config:edit_admin",
)

@Composable
fun ApiKeysScreen(viewModel: ApiKeysViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LoadOnce("apikeys") { viewModel.refresh() }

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
                text = "MANAGE / 12",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("API Key", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.openCreate() }) { Text("新建", fontSize = 12.sp) }
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rows.size} 个 Key · 新建后明文只显示一次",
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
                    "还没有 API Key。点右上角「新建」生成一个。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            else -> items(items = state.rows, key = { it.id }) { key ->
                ApiKeyRow(
                    key = key,
                    busy = state.busyId == key.id,
                    onRevoke = { viewModel.revoke(key) },
                    onDelete = { viewModel.delete(key) },
                )
            }
        }
    }

    val form = state.create
    if (form.open) {
        AlertDialog(
            onDismissRequest = { viewModel.closeCreate() },
            properties = DialogProperties(dismissOnClickOutside = false),
            title = { Text("新建 API Key") },
            text = {
                Column {
                    OutlinedTextField(
                        value = form.name,
                        onValueChange = viewModel::updateName,
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "权限（不选则用服务端默认的一组）",
                        fontSize = 10.sp,
                        color = colors.onSurfaceVariant,
                    )
                    Column(
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        SCOPE_OPTIONS.forEach { scope ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.toggleScope(scope) }
                                    .padding(vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = scope in form.scopes,
                                    onCheckedChange = null,
                                )
                                Text(scope, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = form.expiresDays,
                        onValueChange = viewModel::updateExpiresDays,
                        label = { Text("有效天数（留空表示永久）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    form.error?.let { message ->
                        Spacer(Modifier.height(6.dp))
                        Text(message, fontSize = 11.sp, color = colors.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.submitCreate() }, enabled = !form.busy) {
                    Text(if (form.busy) "创建中…" else "创建", fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeCreate() }) { Text("取消") }
            },
        )
    }

    state.created?.let { created ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissCreated() },
            title = { Text("已创建 ${created.title}") },
            text = {
                Column {
                    Text(
                        text = "明文只显示这一次，关掉就看不到了。",
                        fontSize = 11.sp,
                        color = colors.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            text = created.plaintext.orEmpty(),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onBackground,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = created.scopes.joinToString(" · ").ifBlank { "默认权限" },
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissCreated() }) { Text("我已保存") }
            },
        )
    }
}

@Composable
private fun ApiKeyRow(
    key: ApiKey,
    busy: Boolean,
    onRevoke: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(key.title, fontSize = 14.sp, color = colors.onBackground)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${key.prefix}… · ${key.status}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (key.active) colors.onSurfaceVariant else colors.error,
                )
            }
            Text(
                text = key.expiresAt?.take(10) ?: "永久",
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = key.scopes.joinToString(" · ").ifBlank { "默认权限" },
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
            maxLines = 2,
        )
        Row {
            if (key.active) {
                TextButton(onClick = onRevoke, enabled = !busy) {
                    Text("吊销", fontSize = 11.sp)
                }
            }
            TextButton(onClick = onDelete, enabled = !busy) {
                Text("删除", fontSize = 11.sp, color = colors.error)
            }
        }
    }
    AstrDivider(AstrLine.FAINT)
}
