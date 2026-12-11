package app.lingyun.astrbot.remote.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 凭据权限不够时的整块提示：说清「缺什么」和「去哪修」。
 * 原来五个页面各复制一份，间距与字号还不一致，收敛到这里。
 */
@Composable
fun LockedCard(
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    onOpenConnections: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline.copy(alpha = 0.6f))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "LOCKED",
            style = MaterialTheme.typography.labelSmall,
            color = colors.error,
        )
        Text(text = title, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
        Text(text = hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (onOpenConnections != null) {
            TextButton(onClick = onOpenConnections) {
                Text(text = "去连接页", fontSize = 12.sp)
            }
        }
    }
}

/**
 * 列表/详情加载失败时的统一一行：原因在左，重试在右。
 * 断网、超时不用再回页眉找刷新按钮。
 */
@Composable
fun RetryRow(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry) {
                Text("重试", fontSize = 12.sp)
            }
        }
    }
}
