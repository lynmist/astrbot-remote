package app.lingyun.astrbot.remote.ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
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
import app.lingyun.astrbot.remote.ui.common.RetryRow
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.AstrLine

/** 工作台 launcher：列出 `target=chat_workbench_with_launcher` 的插件视图。 */
@Composable
fun WorkbenchScreen(
    sessionId: String,
    onOpenView: (pluginName: String, viewName: String) -> Unit,
    viewModel: WorkbenchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) { viewModel.load() }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                text = "WORKBENCH",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "插件工作台",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (sessionId.isBlank()) "未选择会话" else "会话 ${sessionId.take(12)}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                TextButton(onClick = { viewModel.load() }) {
                    Text(if (state.loading) "读取中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            AstrDivider()
        }

        when {
            state.views.isEmpty() && state.loading -> Text(
                text = "读取工作台…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )

            state.views.isEmpty() && state.error != null -> RetryRow(
                message = state.error ?: "",
                onRetry = { viewModel.load() },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            state.views.isEmpty() -> Text(
                text = "这个 AstrBot 没有注册工作台视图。插件在 metadata 里声明 target=chat_workbench_with_launcher 后才会出现。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )

            else -> LazyColumn(modifier = Modifier.weight(1f)) {
                items(
                    items = state.views,
                    key = { view -> "${view.pluginName}/${view.name}" },
                ) { view ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenView(view.pluginName, view.name) }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        Text(view.displayTitleLocalized(), fontSize = 14.sp, color = colors.onBackground)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = view.pluginTitle,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                        )
                        view.description.takeIf { it.isNotBlank() }?.let { description ->
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = description,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    AstrDivider(AstrLine.FAINT)
                }
            }
        }
    }
}
