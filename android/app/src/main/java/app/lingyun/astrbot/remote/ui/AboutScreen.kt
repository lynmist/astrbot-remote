package app.lingyun.astrbot.remote.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import app.lingyun.astrbot.remote.BuildConfig
import app.lingyun.astrbot.remote.ui.theme.AstrDivider

private const val REPO_URL = "https://github.com/lynmist/astrbot-remote"

@Composable
fun AboutScreen(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
    viewModel: AboutViewModel = hiltViewModel(),
) {
    val colors = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.setNotifyEnabled(true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
    ) {
        item {
            Text(
                text = "关于与设置",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "只影响这个 App，不会修改 AstrBot 服务器上的任何配置。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }

        item { SectionLabel("版本") }
        item { InfoRow("当前版本", "v${BuildConfig.VERSION_NAME}") }
        ui.latest?.let { item { InfoRow("最新版本", "v${it.version} · ${it.publishedAt}") } }
        item {
            ActionRow(
                label = "检查更新",
                value = if (ui.checking) "检查中…" else "检查",
                onClick = { viewModel.check() },
            )
        }
        ui.status?.let {
            item {
                Text(
                    text = it,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        item {
            LinkRow("在 GitHub 查看版本与更新说明") {
                uri.openUri("$REPO_URL/releases")
            }
        }

        item { SectionLabel("外观") }
        item {
            ThemeRow(
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
            )
        }

        item { SectionLabel("通知") }
        item {
            NotificationRow(
                enabled = ui.notifyEnabled,
                note = ui.notifyStatus,
                onCheckedChange = { checked ->
                    val needsPermission = checked &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.setNotifyEnabled(checked)
                    }
                },
            )
        }

        item { SectionLabel("其他") }
        item {
            ActionRow("开源许可", "AGPL-3.0") {
                uri.openUri("$REPO_URL/blob/main/LICENSE")
            }
        }
        item {
            ActionRow("反馈", "GitHub Issues") {
                uri.openUri("$REPO_URL/issues")
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "AstrBot 是独立项目；本 App 不是官方客户端，设置项只作用于本机 App。",
                fontSize = 10.5.sp,
                lineHeight = 16.sp,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun NotificationRow(
    enabled: Boolean,
    note: String?,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "后台通知",
                fontSize = 13.sp,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = note ?: "定时任务失败、备份完成、会话新消息；15 分钟检查一次，不常驻后台",
                fontSize = 10.5.sp,
                lineHeight = 16.sp,
                color = colors.onSurfaceVariant,
            )
        }
        Switch(checked = enabled, onCheckedChange = onCheckedChange)
    }
    RowDivider()
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun RowDivider() {
    AstrDivider()
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = value,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        RowDivider()
    }
}

@Composable
private fun ActionRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = value,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "›",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RowDivider()
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    )
}

@Composable
private fun ThemeRow(
    themeMode: String,
    onThemeModeChange: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val options = listOf(
        "system" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
    )
    Column(modifier = Modifier.padding(vertical = 10.dp)) {
        Text(
            text = "主题",
            fontSize = 13.sp,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (key, label) ->
                val selected = themeMode == key
                Box(
                    modifier = Modifier
                        .border(
                            width = 1.dp,
                            color = if (selected) colors.onBackground else colors.outline,
                            shape = RoundedCornerShape(2.dp),
                        )
                        .clickable { onThemeModeChange(key) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = if (selected) colors.onBackground else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
    RowDivider()
}
