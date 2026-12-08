package app.lingyun.astrbot.remote.ui.adapters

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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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

@Composable
fun AdapterEditorScreen(
    botId: String?,
    onDone: () -> Unit,
    viewModel: AdapterEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var cleanupTargets by remember { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(botId) { viewModel.load(botId) }

    // 保存成功后由页面负责退出，ViewModel 不持有导航。
    LaunchedEffect(state.message) {
        if (state.message == "已保存") onDone()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = if (botId == null) "NEW ADAPTER" else "EDIT ADAPTER",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (botId == null) "新建适配器" else "编辑适配器",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "配置对象原样提交给 /api/v1/bots。内置适配器（QQ、Telegram）的类型字段来自服务端模板，直接在这里补 token 即可。",
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))

        Text(
            text = "类型",
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = state.type.ifBlank { "未选择" },
                fontSize = 14.sp,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (botId == null) {
                TextButton(onClick = { picking = true }, enabled = state.types.isNotEmpty()) {
                    Text(text = "选择", fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = state.botId,
            onValueChange = viewModel::setId,
            label = { Text("id") },
            placeholder = { Text("qq-main") },
            supportingText = { Text("平台实例的唯一 id，不能含斜杠", fontSize = 10.sp) },
            singleLine = true,
            enabled = botId == null,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "启用",
                fontSize = 12.sp,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Switch(
                checked = state.enabled,
                onCheckedChange = viewModel::setEnabled,
            )
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = state.configText,
            onValueChange = viewModel::updateConfig,
            label = { Text("配置 JSON") },
            minLines = 10,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth(),
        )

        state.error?.let { error ->
            Spacer(Modifier.height(8.dp))
            Text(text = error, fontSize = 11.sp, color = colors.error)
        }
        state.message?.let { message ->
            Spacer(Modifier.height(8.dp))
            Text(text = message, fontSize = 11.sp, color = colors.onSurfaceVariant)
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { viewModel.save(botId) },
            enabled = !state.saving && !state.loading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.saving) "保存中…" else "保存")
        }

        if (botId != null) {
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "删除适配器", fontSize = 12.sp, color = colors.error)
            }
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("选择类型") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    state.types.forEach { option ->
                        TextButton(
                            onClick = {
                                picking = false
                                viewModel.pickType(option)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(text = option.title, fontSize = 13.sp)
                                if (option.description.isNotBlank()) {
                                    Text(
                                        text = option.description,
                                        fontSize = 10.sp,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { picking = false }) { Text("取消") }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除适配器？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "会从服务器配置里移除这个平台实例，连带它的连接参数。可选顺带清掉关联数据：",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant,
                    )
                    CLEANUP_TARGETS.forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    cleanupTargets = if (key in cleanupTargets) {
                                        cleanupTargets - key
                                    } else {
                                        cleanupTargets + key
                                    }
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = key in cleanupTargets,
                                onCheckedChange = null,
                            )
                            Text(text = label, fontSize = 12.sp, color = colors.onBackground)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    if (botId != null) viewModel.delete(botId, cleanupTargets.toList(), onDone)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

/** 与服务端 `BotCleanupTarget` 一一对应，默认一个都不勾。 */
private val CLEANUP_TARGETS = listOf(
    "custom_rules" to "自定义规则",
    "preferences" to "偏好设置",
    "routing" to "会话路由",
    "cron_jobs" to "定时任务",
    "conversations" to "会话记录",
    "message_history" to "消息历史",
    "traces" to "调用链",
    "stats" to "统计",
)
