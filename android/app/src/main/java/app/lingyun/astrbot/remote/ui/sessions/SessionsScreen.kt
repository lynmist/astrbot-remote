package app.lingyun.astrbot.remote.ui.sessions
import app.lingyun.astrbot.remote.ui.common.LoadOnce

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
import app.lingyun.astrbot.remote.core.api.SessionGroup
import app.lingyun.astrbot.remote.core.api.SessionRuleItem

@Composable
fun SessionsScreen(viewModel: SessionsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var deletingGroup by remember { mutableStateOf<SessionGroup?>(null) }

    LoadOnce("sessions") { viewModel.refresh() }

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
                text = "MANAGE / 19",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("会话管理", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.refresh() }) {
                    Text(if (state.loading) "刷新中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${state.rules.size} 条规则 · ${state.groups.size} 个分组",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
            Spacer(Modifier.height(10.dp))
            Text(
                text = "规则",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        }

        state.message?.let { message ->
            item {
                Spacer(Modifier.height(8.dp))
                Text(message, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = colors.tertiary)
            }
        }
        state.error?.let { message ->
            item {
                Spacer(Modifier.height(8.dp))
                Text(message, color = colors.error, style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (state.rules.isEmpty() && state.loading) {
            item {
                Spacer(Modifier.height(14.dp))
                Text("读取中…", color = colors.onSurfaceVariant)
            }
        } else if (state.rules.isEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                Text(
                    "没有自定义会话规则，所有会话都走默认配置档。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            items(items = state.rules, key = { it.umo }) { item ->
                RuleRow(
                    item = item,
                    busy = state.busy?.startsWith(item.umo) == true,
                    onUnbind = { viewModel.deleteRule(item, "config_binding") },
                    onClearOverrides = { viewModel.deleteRule(item, "config_overrides") },
                )
            }
        }

        item {
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "分组",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { viewModel.openCreateGroup() }) {
                    Text("新建分组", fontSize = 11.sp)
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        }

        if (state.groups.isEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                Text(
                    "还没有自定义分组。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            items(items = state.groups, key = { it.id }) { group ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(group.title, fontSize = 13.sp, color = colors.onBackground)
                        Text(
                            text = "${group.umoCount} 个会话 · ${group.id}",
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { deletingGroup = group }) {
                        Text("删除", fontSize = 10.sp, color = colors.error)
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.3f))
            }
        }
    }

    if (state.creatingGroup) {
        AlertDialog(
            onDismissRequest = { viewModel.closeCreateGroup() },
            title = { Text("新建分组") },
            text = {
                OutlinedTextField(
                    value = state.newGroupName,
                    onValueChange = viewModel::updateGroupName,
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.createGroup() }) { Text("创建", fontSize = 12.sp) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.closeCreateGroup() }) { Text("取消") }
            },
        )
    }

    deletingGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { deletingGroup = null },
            title = { Text("删除分组？") },
            text = { Text("${group.title} 只是会话集合，删除不会影响会话本身。") },
            confirmButton = {
                TextButton(onClick = {
                    deletingGroup = null
                    viewModel.deleteGroup(group)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deletingGroup = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun RuleRow(
    item: SessionRuleItem,
    busy: Boolean,
    onUnbind: () -> Unit,
    onClearOverrides: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Text(item.title, fontSize = 13.sp, color = colors.onBackground, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            text = buildString {
                append(item.umo)
                item.profileId?.let { append(" · → ").append(it) }
                if (item.overrideCount > 0) append(" · ${item.overrideCount} 项覆盖")
            },
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
            maxLines = 2,
        )
        Row {
            TextButton(onClick = onUnbind, enabled = !busy) {
                Text("解绑配置", fontSize = 10.sp)
            }
            TextButton(onClick = onClearOverrides, enabled = !busy) {
                Text("清除覆盖", fontSize = 10.sp)
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.3f))
}
