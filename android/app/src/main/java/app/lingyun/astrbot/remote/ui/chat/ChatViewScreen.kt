package app.lingyun.astrbot.remote.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import app.lingyun.astrbot.remote.ui.plugins.PluginPageWebView
import app.lingyun.astrbot.remote.ui.theme.AstrDivider
import app.lingyun.astrbot.remote.ui.theme.LocalDarkTheme

/** 交互卡片的独立页面；webview 宿主的主题/动作/证书逻辑和插件页共用。 */
@Composable
fun ChatViewScreen(
    viewId: String,
    viewModel: ChatViewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current
    val page = state.page

    LaunchedEffect(viewId) { viewModel.load(viewId) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            Text(
                text = "CHAT VIEW",
                fontSize = 10.sp,
                letterSpacing = 1.6.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = page?.viewTitle ?: "交互卡片",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = viewId,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                TextButton(onClick = { viewModel.load(viewId) }) {
                    Text(if (state.loading) "读取中" else "刷新", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            AstrDivider()
        }

        when {
            page != null -> PluginPageWebView(
                session = page,
                dark = dark,
                revision = state.revision,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )

            state.loading -> Text(
                text = "读取交互卡片…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )

            else -> RetryRow(
                message = state.error ?: "找不到这张交互卡片",
                onRetry = { viewModel.load(viewId) },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}
