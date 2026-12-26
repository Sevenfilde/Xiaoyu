package com.xiaoyu.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaoyu.core.model.ConnectionState
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.ui.theme.XiaoyuTokens

@Composable
fun ConnectionRoute(
    viewModel: ConnectionViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ConnectionScreen(
        state = state,
        onBack = onBack,
        onWsUrlChange = viewModel::onWsUrlChange,
        onAccessTokenChange = viewModel::onAccessTokenChange,
        onToggleTokenVisibility = viewModel::toggleTokenVisibility,
        onSaveAndConnect = viewModel::saveAndConnect,
        onDisconnect = viewModel::disconnect,
        onSyncNow = viewModel::syncNow,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionScreen(
    state: ConnectionUiState,
    onBack: () -> Unit,
    onWsUrlChange: (String) -> Unit,
    onAccessTokenChange: (String) -> Unit,
    onToggleTokenVisibility: () -> Unit,
    onSaveAndConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "SnowLuma 连接",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    scrolledContainerColor = colors.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))

            ConnectionStatusCard(
                status = state.status,
                isSyncing = state.isSyncing,
                lastSyncError = state.lastSyncError,
                onSyncNow = onSyncNow,
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = "连接配置",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )

            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outlineVariant,
                errorBorderColor = colors.error,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                errorContainerColor = colors.surface,
                cursorColor = colors.primary,
            )

            OutlinedTextField(
                value = state.wsUrl,
                onValueChange = onWsUrlChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("WebSocket 地址") },
                placeholder = { Text("ws://192.168.1.10:3001/") },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Link, contentDescription = null)
                },
                isError = state.urlError != null,
                supportingText = {
                    Text(
                        state.urlError
                            ?: "填电脑的局域网 IP 和 SnowLuma 的 OneBot WebSocket 端口。",
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = state.accessToken,
                onValueChange = onAccessTokenChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("访问令牌（可选）") },
                placeholder = { Text("对应 SnowLuma 的 accessToken") },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
                },
                trailingIcon = {
                    IconButton(onClick = onToggleTokenVisibility) {
                        Icon(
                            imageVector = if (state.tokenVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (state.tokenVisible) "隐藏令牌" else "显示令牌",
                        )
                    }
                },
                visualTransformation = if (state.tokenVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                supportingText = {
                    Text("服务端设置了访问令牌就原样填入；未设置则留空。")
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSaveAndConnect() }),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            if (state.formError != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = colors.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.formError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onErrorContainer,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = onSaveAndConnect,
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("正在保存…")
                } else {
                    Text(
                        text = primaryButtonLabel(state.status.state),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (state.status.state == ConnectionState.CONNECTED ||
                state.status.state == ConnectionState.CONNECTING ||
                state.status.state == ConnectionState.RECONNECTING
            ) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("断开连接", color = colors.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(24.dp))

            SetupGuideCard()

            Spacer(Modifier.height(28.dp))
        }
    }
}

private fun primaryButtonLabel(state: ConnectionState): String = when (state) {
    ConnectionState.CONNECTED -> "保存并重新连接"
    ConnectionState.RECONNECTING -> "立即重试"
    ConnectionState.CONNECTING -> "重新连接"
    ConnectionState.DISCONNECTED, ConnectionState.NOT_CONFIGURED -> "保存并连接"
}

@Composable
private fun ConnectionStatusCard(
    status: ConnectionStatus,
    isSyncing: Boolean,
    lastSyncError: String?,
    onSyncNow: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extra = XiaoyuTokens.extraColors

    val containerColor = when (status.state) {
        ConnectionState.CONNECTED -> colors.primaryContainer.copy(alpha = 0.55f)
        ConnectionState.CONNECTING -> colors.surfaceVariant.copy(alpha = 0.75f)
        ConnectionState.RECONNECTING -> extra.warningContainer
        ConnectionState.DISCONNECTED, ConnectionState.NOT_CONFIGURED -> colors.surface
    }
    val title = when (status.state) {
        ConnectionState.CONNECTED -> "已连接"
        ConnectionState.CONNECTING -> "正在连接…"
        ConnectionState.RECONNECTING -> "连接中断，正在自动重连"
        ConnectionState.DISCONNECTED -> "已断开"
        ConnectionState.NOT_CONFIGURED -> "尚未配置"
    }
    val detail = when (status.state) {
        ConnectionState.CONNECTED -> status.bot?.let { "机器人：${it.nickname}（${it.userId}）" } ?: "SnowLuma 已连接"
        ConnectionState.CONNECTING -> "正在校验 OneBot WebSocket 服务，请稍候。"
        ConnectionState.RECONNECTING -> status.message ?: "正在重试连接，请检查地址、令牌和网络。"
        ConnectionState.DISCONNECTED -> status.message ?: "连接已断开。可以重新连接或修改下方配置。"
        ConnectionState.NOT_CONFIGURED -> "填写下方地址，保存后会自动连接。"
    }
    val icon: ImageVector? = when (status.state) {
        ConnectionState.CONNECTED -> Icons.Rounded.CheckCircle
        ConnectionState.RECONNECTING -> Icons.Rounded.WifiOff
        ConnectionState.DISCONNECTED, ConnectionState.NOT_CONFIGURED -> Icons.Rounded.Link
        ConnectionState.CONNECTING -> null
    }
    val iconTint = when (status.state) {
        ConnectionState.CONNECTED -> colors.primary
        ConnectionState.RECONNECTING -> extra.onWarningContainer
        else -> colors.onSurfaceVariant
    }
    val titleColor = when (status.state) {
        ConnectionState.RECONNECTING -> extra.onWarningContainer
        else -> colors.onSurface
    }
    val detailColor = when (status.state) {
        ConnectionState.RECONNECTING -> extra.onWarningContainer.copy(alpha = 0.82f)
        else -> colors.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(colors.surface.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon == null) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = detailColor,
                    )
                }
            }

            if (status.state == ConnectionState.CONNECTED) {
                if (isSyncing) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "正在同步好友、群聊与最近的聊天记录…",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else if (lastSyncError != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "同步失败：$lastSyncError",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.warning,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onSyncNow) {
                            Text("重试", color = extra.warning, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupGuideCard() {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "在 SnowLuma 里这样设置",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
            }
            Spacer(Modifier.height(14.dp))

            GuideStep(
                number = 1,
                title = "新建正向 WebSocket 服务端",
                body = "打开 SnowLuma 面板 → OneBot 网络配置 → 新建 wsServers 条目。",
            )
            GuideStep(
                number = 2,
                title = "启用并选择 Universal",
                body = "启用该条目；主机填 0.0.0.0（允许手机访问），端口填 3001，角色选 Universal，消息格式选 array。",
            )
            GuideStep(
                number = 3,
                title = "访问令牌保持一致",
                body = "如果设置了 accessToken，把它原样填到上面的「访问令牌」。管理面板密码不是访问令牌。",
            )
            GuideStep(
                number = 4,
                title = "手机与电脑在同一网络",
                body = "地址里的 IP 换成电脑的局域网 IP（如 192.168.1.10）；连不上时检查电脑防火墙是否放行端口。",
                isLast = true,
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(15.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "小鱼只通过 OneBot 协议收发消息，不需要也不会保存你的 QQ 密码。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GuideStep(
    number: Int,
    title: String,
    body: String,
    isLast: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimaryContainer,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(52.dp)
                        .background(colors.outlineVariant),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
