package app.lingyun.astrbot.remote.ui.manage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ManageScreen(onOpen: (ManageEntry) -> Unit) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "MANAGE",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "管理",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "服务器上的配置，一行进一个页面。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        ManageEntry.entries.forEachIndexed { position, entry ->
            ManageRow(
                index = entry.index.toString().padStart(2, '0'),
                title = entry.title,
                subtitle = entry.subtitle,
                onClick = { onOpen(entry) },
            )
            if (position != ManageEntry.entries.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "更新与备份上传之外的 M5 页面都在这里，顺序固定，不再加层级。",
            fontSize = 10.5.sp,
            lineHeight = 16.sp,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ManageRow(
    index: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = index,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(end = 16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            text = "›",
            fontSize = 16.sp,
            color = colors.onSurfaceVariant,
        )
    }
}
