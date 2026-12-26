package com.xiaoyu.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaoyu.core.model.BackupPhase
import com.xiaoyu.core.ui.theme.XiaoyuTokens
import com.xiaoyu.core.ui.util.TimeFormat

@Composable
fun NextcloudRoute(
    viewModel: NextcloudViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showRestoreConfirm by rememberSaveable { mutableStateOf(false) }

    NextcloudScreen(
        state = state,
        onBack = onBack,
        onServerUrlChange = viewModel::onServerUrlChange,
        onUsernameChange = viewModel::onUsernameChange,
        onAppPasswordChange = viewModel::onAppPasswordChange,
        onBackupPasswordChange = viewModel::onBackupPasswordChange,
        onRemoteDirChange = viewModel::onRemoteDirChange,
        onAutoBackupChange = viewModel::onAutoBackupChange,
        onToggleAppPasswordVisibility = viewModel::toggleAppPasswordVisibility,
        onToggleBackupPasswordVisibility = viewModel::toggleBackupPasswordVisibility,
        onSaveConfig = viewModel::saveConfig,
        onBackupNow = viewModel::backupNow,
        onRestoreRequest = { showRestoreConfirm = true },
    )

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("从云端恢复？") },
            text = {
                Text(
                    "将用 Nextcloud 上的备份覆盖当前邮箱在本机的会话、消息和联系人。" +
                        "备份之后产生的新消息会丢失，确定继续吗？",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirm = false
                        viewModel.restoreNow()
                    },
                ) {
                    Text("恢复")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NextcloudScreen(
    state: NextcloudUiState,
    onBack: () -> Unit,
    onServerUrlChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onAppPasswordChange: (String) -> Unit,
    onBackupPasswordChange: (String) -> Unit,
    onRemoteDirChange: (String) -> Unit,
    onAutoBackupChange: (Boolean) -> Unit,
    onToggleAppPasswordVisibility: () -> Unit,
    onToggleBackupPasswordVisibility: () -> Unit,
    onSaveConfig: () -> Unit,
    onBackupNow: () -> Unit,
    onRestoreRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Nextcloud 备份",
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

            NextcloudStatusCard(
                state = state,
                onBackupNow = onBackupNow,
                onRestoreRequest = onRestoreRequest,
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Nextcloud 配置",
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
                value = state.serverUrl,
                onValueChange = onServerUrlChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("服务器地址") },
                placeholder = { Text("https://cloud.example.com") },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Link, contentDescription = null) },
                isError = state.serverUrlError != null,
                supportingText = {
                    Text(
                        state.serverUrlError
                            ?: "填 Nextcloud 根地址；安装在子目录时带上路径，如 https://example.com/nextcloud。",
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
                value = state.username,
                onValueChange = onUsernameChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("Nextcloud 用户名") },
                placeholder = { Text("你的 Nextcloud 登录名") },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Person, contentDescription = null) },
                isError = state.usernameError != null,
                supportingText = {
                    Text(state.usernameError ?: "注意是用户名，不是邮箱或显示昵称。")
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = state.appPassword,
                onValueChange = onAppPasswordChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("应用密码（不是登录密码）") },
                placeholder = { Text("在 Nextcloud 安全设置里生成") },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onToggleAppPasswordVisibility) {
                        Icon(
                            imageVector = if (state.appPasswordVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (state.appPasswordVisible) "隐藏应用密码" else "显示应用密码",
                        )
                    }
                },
                visualTransformation = if (state.appPasswordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                isError = state.appPasswordError != null,
                supportingText = {
                    Text(state.appPasswordError ?: "推荐在 Nextcloud 里生成专用应用密码；不要填网页登录密码。")
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next,
                ),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = state.remoteDir,
                onValueChange = onRemoteDirChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("远程目录") },
                placeholder = { Text("Xiaoyu") },
                leadingIcon = { Icon(imageVector = Icons.Rounded.CloudUpload, contentDescription = null) },
                isError = state.remoteDirError != null,
                supportingText = {
                    Text(
                        state.remoteDirError
                            ?: "会在你的 Nextcloud 里自动创建该目录，并保存 xiaoyu-<账号哈希>.xybak。",
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = state.backupPassword,
                onValueChange = onBackupPasswordChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isSaving,
                singleLine = true,
                label = { Text("备份密码（用于加密云端备份）") },
                placeholder = { Text("至少 8 位，请务必牢记") },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = onToggleBackupPasswordVisibility) {
                        Icon(
                            imageVector = if (state.backupPasswordVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (state.backupPasswordVisible) "隐藏备份密码" else "显示备份密码",
                        )
                    }
                },
                visualTransformation = if (state.backupPasswordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                isError = state.backupPasswordError != null,
                supportingText = {
                    Text(state.backupPasswordError ?: "至少 8 位；忘记后云端备份无法解密，请务必自己记住。")
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSaveConfig() }),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
            )

            Spacer(Modifier.height(12.dp))

            Surface(shape = RoundedCornerShape(14.dp), color = colors.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自动备份",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "聊天记录变化后约 3 秒自动加密上传；App 启动时也会检查备份。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = state.autoBackup,
                        onCheckedChange = onAutoBackupChange,
                        enabled = !state.isSaving,
                    )
                }
            }

            if (state.formError != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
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

            if (state.savedNotice != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    color = colors.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.savedNotice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onPrimaryContainer,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onSaveConfig,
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
                    Text("保存配置", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(24.dp))

            NextcloudGuideCard()

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun NextcloudStatusCard(
    state: NextcloudUiState,
    onBackupNow: () -> Unit,
    onRestoreRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extra = XiaoyuTokens.extraColors
    val status = state.status

    val containerColor = when (status.phase) {
        BackupPhase.SUCCESS -> colors.primaryContainer.copy(alpha = 0.55f)
        BackupPhase.ERROR -> extra.warningContainer
        else -> colors.surface
    }
    val title = when (status.phase) {
        BackupPhase.NOT_CONFIGURED -> "聊天记录目前只在本机"
        BackupPhase.IDLE -> if (state.autoBackup) "自动备份已就绪" else "自动备份已关闭"
        BackupPhase.BACKING_UP -> "正在加密备份…"
        BackupPhase.RESTORING -> "正在从云端恢复…"
        BackupPhase.SUCCESS -> status.message ?: "已加密备份到 Nextcloud"
        BackupPhase.ERROR -> "Nextcloud 备份失败"
    }
    val detail = when (status.phase) {
        BackupPhase.NOT_CONFIGURED -> "配置下方 Nextcloud 信息后，聊天记录会自动加密上传到你的云盘。"
        BackupPhase.IDLE -> status.message ?: "等待聊天记录变化后自动备份。"
        BackupPhase.BACKING_UP -> "正在导出当前邮箱账号的聊天记录并用备份密码加密。"
        BackupPhase.RESTORING -> "正在下载云端备份、解密并覆盖恢复当前账号。"
        BackupPhase.SUCCESS -> "云端备份已更新，Nextcloud 里只保存密文。"
        BackupPhase.ERROR -> status.message ?: "请检查 Nextcloud 地址、应用密码与网络后重试。"
    }
    val icon: ImageVector? = when (status.phase) {
        BackupPhase.NOT_CONFIGURED -> Icons.Rounded.CloudOff
        BackupPhase.IDLE -> Icons.Rounded.CloudUpload
        BackupPhase.SUCCESS -> Icons.Rounded.CloudDone
        BackupPhase.ERROR -> Icons.Outlined.ErrorOutline
        BackupPhase.BACKING_UP, BackupPhase.RESTORING -> null
    }
    val iconTint = when (status.phase) {
        BackupPhase.ERROR -> extra.onWarningContainer
        BackupPhase.SUCCESS -> colors.primary
        BackupPhase.NOT_CONFIGURED -> colors.onSurfaceVariant
        else -> colors.primary
    }
    val iconBackground = when (status.phase) {
        BackupPhase.ERROR -> extra.onWarningContainer.copy(alpha = 0.12f)
        BackupPhase.NOT_CONFIGURED -> colors.surfaceVariant
        else -> colors.primaryContainer
    }
    val titleColor = if (status.phase == BackupPhase.ERROR) extra.onWarningContainer else colors.onSurface
    val detailColor = if (status.phase == BackupPhase.ERROR) {
        extra.onWarningContainer.copy(alpha = 0.82f)
    } else {
        colors.onSurfaceVariant
    }
    val isBusy = status.isBusy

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
                        .clip(RoundedCornerShape(13.dp))
                        .background(iconBackground),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = iconTint,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = detailColor,
                    )
                }
            }

            val lastBackupAt = status.lastBackupAt
            val lastRestoreAt = status.lastRestoreAt
            val remotePath = status.remotePath
            if (lastBackupAt != null || lastRestoreAt != null || !remotePath.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                if (lastBackupAt != null) {
                    Text(
                        text = "最近备份：${TimeFormat.messageTime(lastBackupAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = detailColor,
                    )
                }
                if (lastRestoreAt != null) {
                    Text(
                        text = "最近恢复：${TimeFormat.messageTime(lastRestoreAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = detailColor,
                    )
                }
                if (!remotePath.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "云端文件：$remotePath",
                        style = MaterialTheme.typography.labelSmall,
                        color = detailColor,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onBackupNow,
                    enabled = state.canBackup,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (status.phase == BackupPhase.BACKING_UP) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("备份中…")
                    } else {
                        Text("立即备份")
                    }
                }
                OutlinedButton(
                    onClick = onRestoreRequest,
                    enabled = state.canRestore,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    if (status.phase == BackupPhase.RESTORING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("恢复中…")
                    } else {
                        Text("从云端恢复")
                    }
                }
            }
            if (!state.hasSavedConfig) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "保存配置后即可立即备份或从云端恢复。",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            if (isBusy) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "正在处理中，请保持网络连接，不要退出 App。",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NextcloudGuideCard() {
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
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "在 Nextcloud 里这样准备",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(12.dp))
            NextcloudGuideStep(
                number = 1,
                title = "创建应用密码",
                body = "登录 Nextcloud 网页端 → 头像 → 个人设置 → 安全 → 应用密码，新建一个（例如 Xiaoyu）。" +
                    "不要填网页登录密码；开启两步验证时必须使用应用密码。",
            )
            NextcloudGuideStep(
                number = 2,
                title = "填写服务器与用户名",
                body = "服务器地址填 Nextcloud 根地址（如 https://cloud.example.com）；安装在子目录时带上路径。" +
                    "用户名是 Nextcloud 登录名。建议使用 https://，自签名证书可能无法通过系统校验。",
            )
            NextcloudGuideStep(
                number = 3,
                title = "自动加密上传",
                body = "开启自动备份后，聊天记录变化约 3 秒会重新生成加密备份并上传到“远程目录/xiaoyu-<账号哈希>.xybak”；" +
                    "App 启动和手动点“立即备份”也会上传。",
            )
            NextcloudGuideStep(
                number = 4,
                title = "换手机时从云端恢复",
                body = "在新手机登录同一邮箱，填写同样的 Nextcloud 地址、用户名、应用密码和备份密码，保存后点“从云端恢复”。" +
                    "恢复会覆盖本机当前邮箱账号的聊天记录。",
            )
            NextcloudGuideStep(
                number = 5,
                title = "备份里有什么",
                body = "只包含当前邮箱账号的会话、消息和联系人，不包含登录密码和 SnowLuma 访问令牌；" +
                    "云端文件用 PBKDF2 + AES-256-GCM 加密，Nextcloud 里只有密文。",
            )
            Spacer(Modifier.height(4.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceVariant.copy(alpha = 0.6f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "应用密码与备份密码会经 Android Keystore 加密后保存在本机，用于自动备份；" +
                            "请务必自己记住备份密码，忘记后云端备份无法解密。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun NextcloudGuideStep(
    number: Int,
    title: String,
    body: String,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                fontWeight = FontWeight.SemiBold,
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
