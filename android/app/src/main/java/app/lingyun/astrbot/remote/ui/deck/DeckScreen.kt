package app.lingyun.astrbot.remote.ui.deck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

@Composable
fun DeckScreen(
    onOpenConnections: () -> Unit,
    viewModel: DeckViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refresh()
            delay(4_000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Text(
            text = "OPS",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "总览",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = listOfNotNull(
                state.profileName,
                state.version?.takeIf { it.isNotBlank() }?.let { "v$it" },
            ).joinToString(" · ").ifBlank { "未连接" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(26.dp))

        when {
            state.error != null -> Text(
                text = state.error ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
            )

            state.locked -> LockedCard(onOpenConnections)

            state.stats == null -> Text(
                text = "读取中…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )

            else -> {
                val stats = state.stats!!
                RuntimeBlock(seconds = state.uptimeSeconds ?: stats.running.totalSeconds)
                Spacer(Modifier.height(26.dp))
                Metrics(stats)
                if (stats.system?.memory != null || stats.system?.disk != null) {
                    Spacer(Modifier.height(26.dp))
                    HostBlock(stats)
                }
                if (stats.dailyUsage != null) {
                    Spacer(Modifier.height(26.dp))
                    UsageBlock(stats)
                }
                Spacer(Modifier.height(26.dp))
                LatencyCard(state.latency)
            }
        }
    }
}
