package app.lingyun.astrbot.remote.ui.theme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 分割线只有两种用途，别在页面里散落 alpha 字面量。 */
object AstrLine {
    /** 页眉与列表行之间的主分割线。 */
    const val STRONG = 0.45f

    /** 卡片内部、区块之间的弱分割线。 */
    const val FAINT = 0.3f
}

@Composable
fun AstrDivider(
    alpha: Float = AstrLine.STRONG,
    modifier: Modifier = Modifier,
) {
    HorizontalDivider(
        modifier = modifier.fillMaxWidth(),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = alpha),
    )
}
