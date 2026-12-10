package app.lingyun.astrbot.remote.ui.connections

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lingyun.astrbot.remote.core.net.AstrBaseUrl
import app.lingyun.astrbot.remote.core.profile.Profile
import java.util.UUID

@Composable
fun ConnectionEditorScreen(
    profileId: String?,
    onDone: () -> Unit,
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    var draft by remember(profileId) {
        mutableStateOf(
            if (profileId == null) Profile(
                id = UUID.randomUUID().toString(),
                name = "",
                baseUrl = "",
            ) else null,
        )
    }
    var urlError by remember(profileId) { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // 编辑已有连接时，档案是异步读出来的，拿到再铺进表单。
    LaunchedEffect(profileId, state.rows) {
        if (draft == null) {
            draft = state.rows.firstOrNull { it.profile.id == profileId }?.profile
        }
    }

    val current = draft
    if (current == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Text(
                text = "读取连接…",
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (profileId == null) "NEW CONNECTION" else "EDIT CONNECTION",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = if (profileId == null) "新建连接" else "编辑连接",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(4.dp))

        OutlinedTextField(
            value = current.name,
            onValueChange = { draft = current.copy(name = it) },
            label = { Text("名称") },
            placeholder = { Text("客厅 / 服务器") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = current.baseUrl,
            onValueChange = {
                draft = current.copy(baseUrl = it)
                urlError = null
            },
            label = { Text("地址") },
            placeholder = { Text("192.168.1.5:6185") },
            isError = urlError != null,
            supportingText = {
                Text(
                    text = urlError ?: "不带 http:// 时按 http 处理；反代子路径会保留",
                    fontSize = 10.sp,
                )
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = current.apiKey.orEmpty(),
            onValueChange = { draft = current.copy(apiKey = it.ifBlank { null }) },
            label = { Text("API Key") },
            placeholder = { Text("abk_…") },
            supportingText = { Text("数据面用它；没有管理员会话时也只能用它", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        Spacer(Modifier.height(8.dp))

        Text(
            text = "服务器证书",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = app.lingyun.astrbot.remote.core.net.PinnedTls.mask(current.certFingerprint),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onBackground,
        )
        Row {
            TextButton(
                onClick = {
                    viewModel.trustCertificate(current) { fingerprint ->
                        draft = current.copy(certFingerprint = fingerprint)
                    }
                },
                enabled = !state.busy,
            ) {
                Text("信任当前证书", fontSize = 11.sp)
            }
            if (current.certFingerprint != null) {
                TextButton(onClick = { draft = current.copy(certFingerprint = null) }) {
                    Text("清除", fontSize = 11.sp, color = colors.error)
                }
            }
        }
        Text(
            text = "只对这台服务器生效；固定的是证书指纹，不是关掉校验。保存后生效。",
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = colors.onSurfaceVariant,
        )

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.outline.copy(alpha = 0.45f))
        Spacer(Modifier.height(8.dp))

        Text(
            text = "管理员会话",
            fontSize = 10.sp,
            letterSpacing = 1.6.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = if (current.hasAdmin) {
                "已登录${current.adminUsername?.let { " · $it" } ?: ""}，系统页已解锁"
            } else {
                "更新、日志、备份、任务、知识库需要它"
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )

        OutlinedTextField(
            value = current.adminUsername.orEmpty(),
            onValueChange = { draft = current.copy(adminUsername = it.ifBlank { null }) },
            label = { Text("用户名") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = current.adminPassword.orEmpty(),
            onValueChange = { draft = current.copy(adminPassword = it.ifBlank { null }) },
            label = { Text("密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            supportingText = { Text("加密保存在本机，JWT 过期时用它静默重登", fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth(),
        )

        var totp by remember(profileId) { mutableStateOf("") }
        OutlinedTextField(
            value = totp,
            onValueChange = { totp = it },
            label = { Text("动态验证码（可选）") },
            placeholder = { Text("开启 TOTP 时填一次") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "记住此设备",
                fontSize = 12.sp,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = current.trustedDevice,
                onCheckedChange = { draft = current.copy(trustedDevice = it) },
            )
        }
        Text(
            text = "登录时带 trust_device_flag；服务端下发的设备令牌会保存，下次登录自动回送并跳过二次验证。",
            fontSize = 10.sp,
            lineHeight = 14.sp,
            color = colors.onSurfaceVariant,
        )

        TextButton(
            onClick = {
                viewModel.login(
                    profile = current,
                    username = current.adminUsername.orEmpty(),
                    password = current.adminPassword.orEmpty(),
                    code = totp,
                    trustDevice = current.trustedDevice,
                ) { updated -> draft = updated }
            },
            enabled = !state.busy && !current.adminUsername.isNullOrBlank() && !current.adminPassword.isNullOrBlank(),
        ) {
            Text(text = if (state.busy) "登录中…" else "建立管理员会话", fontSize = 12.sp)
        }

        state.message?.let { message ->
            Text(
                text = message,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(8.dp))

        TextButton(
            onClick = { viewModel.testDraft(current) },
            enabled = !state.busy && current.baseUrl.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = if (state.busy) "测试中…" else "测试连接", fontSize = 12.sp)
        }

        Button(
            onClick = {
                val normalized = runCatching { AstrBaseUrl.parse(current.baseUrl).toString() }.getOrNull()
                if (normalized == null) {
                    urlError = "地址格式不正确，例如 192.168.1.5:6185"
                } else {
                    viewModel.save(
                        current.copy(
                            name = current.name.ifBlank { normalized },
                            baseUrl = normalized,
                            apiKey = current.apiKey?.trim()?.takeIf { it.isNotEmpty() },
                        ),
                    ) { onDone() }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("保存")
        }

        if (profileId != null) {
            TextButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "删除连接", fontSize = 12.sp, color = colors.error)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除连接？") },
            text = { Text("凭据和这个连接的记录都会从本机清掉。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(current.id) { onDone() }
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}
