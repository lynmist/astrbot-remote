package app.lingyun.astrbot.remote.ui.im

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * 消息推送：选平台、选会话类型、填会话 ID，发一条纯文本。
 * 属于「管理」下的独立一页，不塞进聊天页，避免输入区堆太多东西。
 */
@Composable
fun ImScreen(viewModel: ImViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { viewModel.load() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "MANAGE / 09",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text("消息推送", style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "直接把一段文本发到已接入的群或私聊，不经过聊天流。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(22.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))

        SectionLabel("01", "平台")
        when {
            state.loading -> Hint("读取平台列表…")

            state.bots.isEmpty() -> {
                Hint(state.error ?: "没有配置平台适配器。先到「管理 · 适配器」接入一个。")
                TextButton(onClick = { viewModel.load() }) { Text("重试", fontSize = 12.sp) }
            }

            else -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                state.bots.forEach { bot ->
                    Chip(
                        label = bot,
                        subtitle = null,
                        selected = bot == state.bot,
                        onClick = { viewModel.setBot(bot) },
                    )
                }
            }
        }

        SectionLabel("02", "会话类型")
        Row(modifier = Modifier.fillMaxWidth()) {
            Chip(
                label = "群聊",
                subtitle = "GroupMessage",
                selected = state.group,
                onClick = { viewModel.setGroup(true) },
            )
            Chip(
                label = "私聊",
                subtitle = "FriendMessage",
                selected = !state.group,
                onClick = { viewModel.setGroup(false) },
            )
        }

        SectionLabel("03", "会话 ID")
        OutlinedTextField(
            value = state.sessionId,
            onValueChange = viewModel::setSessionId,
            placeholder = { Text("群号或用户 ID", fontSize = 12.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "UMO · ${state.umo}",
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )

        SectionLabel("04", "内容")
        OutlinedTextField(
            value = state.text,
            onValueChange = viewModel::setText,
            placeholder = { Text("要发送的文本…", fontSize = 12.sp) },
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        TextButton(
            onClick = { viewModel.send() },
            enabled = state.ready,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (state.sending) "发送中…" else "发送",
                fontSize = 13.sp,
            )
        }

        state.error?.takeIf { state.bots.isNotEmpty() }?.let { message ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
        state.sent?.let { message ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = colors.tertiary,
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "只支持纯文本。带图片或文件的消息请到聊天页用附件上传。",
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionLabel(index: String, title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = index,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 10.dp),
        )
        Text(text = title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** 选中态只换描边和字色，不加填充，和 dock 的强调线保持同一套语言。 */
@Composable
private fun Chip(
    label: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .padding(end = 10.dp)
            .border(
                width = 1.dp,
                color = if (selected) colors.tertiary else colors.outline.copy(alpha = 0.6f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = if (selected) colors.onBackground else colors.onSurfaceVariant,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
        } else if (selected) {
            Spacer(Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(2.dp)
                    .background(colors.tertiary),
            )
        }
    }
}
