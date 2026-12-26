package com.xiaoyu.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubble
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaoyu.core.model.BackupPhase
import com.xiaoyu.core.model.ConnectionState
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.Contact
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.NextcloudBackupStatus
import com.xiaoyu.core.ui.components.Avatar
import com.xiaoyu.core.ui.components.EmptyState
import com.xiaoyu.core.ui.components.StatusDot
import com.xiaoyu.core.ui.theme.XiaoyuTokens
import com.xiaoyu.core.ui.util.TimeFormat

private enum class HomeTab { MESSAGES, PROFILE }

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onOpenChat: (String) -> Unit,
    onOpenConnection: () -> Unit,
    onOpenNextcloud: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onOpenChat = onOpenChat,
        onOpenConnection = onOpenConnection,
        onOpenNextcloud = onOpenNextcloud,
        onRefresh = viewModel::refresh,
        onReconnect = viewModel::reconnect,
        onLogout = viewModel::logout,
        onStartChat = viewModel::startChat,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenChat: (String) -> Unit,
    onOpenConnection: () -> Unit,
    onOpenNextcloud: () -> Unit,
    onRefresh: () -> Unit,
    onReconnect: () -> Unit,
    onLogout: () -> Unit,
    onStartChat: (Contact, (String) -> Unit) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableStateOf(HomeTab.MESSAGES) }
    var showNewChat by rememberSaveable { mutableStateOf(false) }
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (tab == HomeTab.MESSAGES) "小鱼" else "我",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (tab == HomeTab.MESSAGES) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = state.connection.isConnected && !state.isSyncing,
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "同步会话",
                                    tint = if (state.connection.isConnected) colors.onBackground else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                            }
                        }
                        IconButton(onClick = { showNewChat = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "发起聊天",
                                tint = colors.onBackground,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    scrolledContainerColor = colors.background,
                ),
            )
        },
        bottomBar = {
            HomeBottomBar(
                tab = tab,
                unread = state.totalUnread,
                onTabSelected = { tab = it },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (tab) {
                HomeTab.MESSAGES -> MessagesTab(
                    state = state,
                    onOpenChat = onOpenChat,
                    onOpenConnection = onOpenConnection,
                    onReconnect = onReconnect,
                    onRefresh = onRefresh,
                    onStartChat = { showNewChat = true },
                )

                HomeTab.PROFILE -> ProfileTab(
                    state = state,
                    onOpenConnection = onOpenConnection,
                    onOpenNextcloud = onOpenNextcloud,
                    onRefresh = onRefresh,
                    onLogoutRequest = { showLogoutDialog = true },
                )
            }
        }
    }

    if (showNewChat) {
        NewChatSheet(
            state = state,
            onDismiss = { showNewChat = false },
            onSelect = { contact ->
                onStartChat(contact) { conversationId ->
                    showNewChat = false
                    onOpenChat(conversationId)
                }
            },
            onOpenConnection = {
                showNewChat = false
                onOpenConnection()
            },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("退出登录？") },
            text = {
                Text(
                    "聊天记录会保留在本机。下次用 ${state.account?.email.orEmpty()} 登录后可继续查看。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                ) {
                    Text("退出登录", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun HomeBottomBar(
    tab: HomeTab,
    unread: Int,
    onTabSelected: (HomeTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(
        containerColor = colors.surface,
        tonalElevation = 0.dp,
    ) {
        NavigationBarItem(
            selected = tab == HomeTab.MESSAGES,
            onClick = { onTabSelected(HomeTab.MESSAGES) },
            icon = {
                BadgedBox(
                    badge = {
                        if (unread > 0) {
                            Badge(containerColor = colors.error, contentColor = colors.onError) {
                                Text(TimeFormat.unreadLabel(unread))
                            }
                        }
                    },
                ) {
                    Icon(
                        imageVector = if (tab == HomeTab.MESSAGES) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubble,
                        contentDescription = "消息",
                    )
                }
            },
            label = { Text("消息") },
            colors = navItemColors(),
        )
        NavigationBarItem(
            selected = tab == HomeTab.PROFILE,
            onClick = { onTabSelected(HomeTab.PROFILE) },
            icon = {
                Icon(
                    imageVector = if (tab == HomeTab.PROFILE) Icons.Rounded.Person else Icons.Outlined.Person,
                    contentDescription = "我",
                )
            },
            label = { Text("我") },
            colors = navItemColors(),
        )
    }
}

@Composable
private fun navItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.primary,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun MessagesTab(
    state: HomeUiState,
    onOpenChat: (String) -> Unit,
    onOpenConnection: () -> Unit,
    onReconnect: () -> Unit,
    onRefresh: () -> Unit,
    onStartChat: () -> Unit,
) {
    val extra = XiaoyuTokens.extraColors
    Column(modifier = Modifier.fillMaxSize()) {
        ConnectionBanner(
            state = state,
            onOpenConnection = onOpenConnection,
            onReconnect = onReconnect,
            onRefresh = onRefresh,
        )

        if (state.conversations.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when (state.connection.state) {
                    ConnectionState.CONNECTED -> EmptyState(
                        icon = Icons.Outlined.ChatBubble,
                        title = "还没有对话",
                        message = "收到新消息，或点右上角的 + 发起聊天。\n消息会实时出现在这里。",
                        actionLabel = if (state.contacts.isNotEmpty()) "发起聊天" else null,
                        onAction = if (state.contacts.isNotEmpty()) onStartChat else null,
                    )

                    ConnectionState.CONNECTING -> EmptyState(
                        icon = Icons.Outlined.ChatBubble,
                        title = "正在连接 SnowLuma",
                        message = "连接成功后会自动同步好友、群聊和最近的聊天记录。",
                    )

                    else -> EmptyState(
                        icon = Icons.Outlined.ChatBubble,
                        title = "连接后，聊天会出现在这里",
                        message = "小鱼不登录 QQ，只通过 SnowLuma 的 OneBot 接口收发消息。",
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = state.conversations,
                    key = { _, conversation -> conversation.id },
                ) { index, conversation ->
                    ConversationRow(
                        conversation = conversation,
                        onClick = { onOpenChat(conversation.id) },
                    )
                    if (index < state.conversations.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 80.dp),
                            thickness = 0.7.dp,
                            color = extra.divider,
                        )
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ConnectionBanner(
    state: HomeUiState,
    onOpenConnection: () -> Unit,
    onReconnect: () -> Unit,
    onRefresh: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extra = XiaoyuTokens.extraColors
    val status = state.connection

    when (status.state) {
        ConnectionState.CONNECTED -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(color = extra.online, size = 7.dp)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = buildString {
                        append("已连接 · ")
                        append(status.bot?.nickname ?: "SnowLuma")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                when {
                    state.isSyncing -> Text(
                        text = "同步中…",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )

                    state.lastSyncError != null -> Text(
                        text = "同步失败 · 点此重试",
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.warning,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
        }

        ConnectionState.NOT_CONFIGURED -> BannerCard(
            icon = Icons.Rounded.Link,
            iconTint = colors.primary,
            iconBackground = colors.primaryContainer,
            title = "连接 SnowLuma，开始聊天",
            message = "填入电脑上 SnowLuma 的 WebSocket 地址与访问令牌，不需要登录 QQ。",
            background = colors.surface,
        ) {
            Button(
                onClick = onOpenConnection,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text("去连接")
            }
        }

        ConnectionState.DISCONNECTED -> BannerCard(
            icon = Icons.Rounded.Link,
            iconTint = colors.onSurfaceVariant,
            iconBackground = colors.surfaceVariant,
            title = "SnowLuma 已断开",
            message = "重新连接后，就能继续收发消息。",
            background = colors.surface,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenConnection) { Text("连接设置") }
                Button(
                    onClick = onReconnect,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("重新连接")
                }
            }
        }

        ConnectionState.CONNECTING -> BannerCard(
            icon = null,
            iconTint = colors.primary,
            iconBackground = colors.primaryContainer,
            title = "正在连接 SnowLuma…",
            message = "正在校验 OneBot WebSocket 服务。",
            background = colors.surfaceVariant.copy(alpha = 0.7f),
            leading = {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
            },
        ) {
            TextButton(onClick = onOpenConnection) { Text("连接设置") }
        }

        ConnectionState.RECONNECTING -> BannerCard(
            icon = Icons.Rounded.WifiOff,
            iconTint = extra.onWarningContainer,
            iconBackground = extra.warningContainer,
            title = "连接中断，正在自动重连",
            message = status.message ?: "请检查 SnowLuma 是否在线，以及手机与电脑是否在同一网络。",
            background = extra.warningContainer,
            titleColor = extra.onWarningContainer,
            messageColor = extra.onWarningContainer.copy(alpha = 0.82f),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenConnection) {
                    Text("连接设置", color = extra.onWarningContainer)
                }
                TextButton(onClick = onReconnect) {
                    Text("立即重试", color = extra.onWarningContainer, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun BannerCard(
    icon: ImageVector?,
    iconTint: Color,
    iconBackground: Color,
    title: String,
    message: String,
    background: Color,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    messageColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leading: (@Composable () -> Unit)? = null,
    action: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        color = background,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                if (leading != null) {
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(iconBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        leading()
                    }
                } else if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(iconBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp),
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
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = messageColor,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                action()
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            title = conversation.title,
            seed = conversation.id,
            isGroup = conversation.type == ConversationType.GROUP,
            size = 50.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = conversation.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = TimeFormat.conversationTime(conversation.lastMessageTime),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = conversation.lastMessage.ifBlank { "还没有消息" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (conversation.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                            .clip(CircleShape)
                            .background(colors.error)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = TimeFormat.unreadLabel(conversation.unreadCount),
                            color = colors.onError,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTab(
    state: HomeUiState,
    onOpenConnection: () -> Unit,
    onOpenNextcloud: () -> Unit,
    onRefresh: () -> Unit,
    onLogoutRequest: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val email = state.account?.email.orEmpty()
    val localName = email.substringBefore("@").ifBlank { "小鱼用户" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(title = localName, seed = email, size = 60.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = localName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.primaryContainer,
                    ) {
                        Text(
                            text = "本机邮箱账号",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("连接")

        Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenConnection)
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SnowLuma 连接",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = connectionSummary(state.connection),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                    )
                }

                if (state.connection.isConnected) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        thickness = 0.7.dp,
                        color = XiaoyuTokens.extraColors.divider,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when {
                                state.isSyncing -> "正在同步会话与历史消息…"
                                state.lastSyncError != null -> state.lastSyncError.orEmpty()
                                else -> "同步会话与历史消息"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.lastSyncError != null) XiaoyuTokens.extraColors.warning else colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRefresh, enabled = !state.isSyncing) {
                            Text(if (state.lastSyncError != null) "重试" else "同步")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("云备份")

        Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNextcloud)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nextcloud 备份",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = nextcloudSummary(state.backupStatus),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.backupStatus.phase == BackupPhase.ERROR) {
                            XiaoyuTokens.extraColors.warning
                        } else {
                            colors.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionLabel("关于")

        Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "小鱼 1.1.0",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "只做聊天，所以更轻。没有动态、钱包、游戏、小程序和推荐流；聊天记录默认只留在这台设备上，也可以加密备份到你自己的 Nextcloud。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        OutlinedButton(
            onClick = onLogoutRequest,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
            border = BorderStroke(1.dp, colors.error.copy(alpha = 0.35f)),
        ) {
            Text("退出登录", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

private fun connectionSummary(status: ConnectionStatus): String = when (status.state) {
    ConnectionState.NOT_CONFIGURED -> "尚未配置 · 点此填写地址与令牌"
    ConnectionState.DISCONNECTED -> status.message ?: "已断开 · 点此重新连接"
    ConnectionState.CONNECTING -> "正在连接…"
    ConnectionState.CONNECTED -> buildString {
        append("已连接")
        status.bot?.let { bot ->
            append(" · ")
            append(bot.nickname)
            append("（")
            append(bot.userId)
            append("）")
        }
    }

    ConnectionState.RECONNECTING -> status.message ?: "连接中断，正在重连…"
}

private fun nextcloudSummary(status: NextcloudBackupStatus): String = when (status.phase) {
    BackupPhase.NOT_CONFIGURED -> "未配置 · 点此开启加密自动备份"
    BackupPhase.IDLE -> status.message ?: "已配置 · 等待自动备份"
    BackupPhase.BACKING_UP -> "正在加密备份到 Nextcloud…"
    BackupPhase.RESTORING -> "正在从 Nextcloud 恢复…"
    BackupPhase.SUCCESS -> status.message ?: "已加密备份到 Nextcloud"
    BackupPhase.ERROR -> status.message ?: "备份失败 · 点按查看"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatSheet(
    state: HomeUiState,
    onDismiss: () -> Unit,
    onSelect: (Contact) -> Unit,
    onOpenConnection: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val keyword = query.trim()
    val filtered = remember(state.contacts, keyword) {
        if (keyword.isEmpty()) {
            state.contacts
        } else {
            state.contacts.filter { contact ->
                contact.title.contains(keyword, ignoreCase = true) ||
                    contact.targetId.toString().contains(keyword) ||
                    contact.subtitle.contains(keyword, ignoreCase = true)
            }
        }
    }
    val groups = filtered.filter { it.type == ConversationType.GROUP }
    val friends = filtered.filter { it.type == ConversationType.PRIVATE }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(horizontal = 20.dp),
        ) {
            Text(
                text = "发起聊天",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "选择一位好友或一个群聊，开始对话。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("搜索好友、群聊或号码") },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.outlineVariant,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    cursorColor = colors.primary,
                ),
            )
            Spacer(Modifier.height(10.dp))

            when {
                state.contacts.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            icon = Icons.Outlined.Group,
                            title = "还没有好友或群聊",
                            message = if (state.connection.isConnected) {
                                "SnowLuma 同步完成后，好友和群聊会出现在这里。"
                            } else {
                                "先连接 SnowLuma，小鱼会自动同步你的好友和群聊。"
                            },
                            actionLabel = if (state.connection.isConnected) null else "去连接",
                            onAction = if (state.connection.isConnected) null else onOpenConnection,
                        )
                    }
                }

                filtered.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "没有找到「$keyword」",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        if (groups.isNotEmpty()) {
                            item(key = "header-groups") {
                                SheetSectionHeader("群聊 · ${groups.size}")
                            }
                            items(groups, key = { "group-${it.targetId}" }) { contact ->
                                ContactRow(
                                    contact = contact,
                                    enabled = !state.startingChat,
                                    onClick = { onSelect(contact) },
                                )
                            }
                        }
                        if (friends.isNotEmpty()) {
                            item(key = "header-friends") {
                                SheetSectionHeader("好友 · ${friends.size}")
                            }
                            items(friends, key = { "friend-${it.targetId}" }) { contact ->
                                ContactRow(
                                    contact = contact,
                                    enabled = !state.startingChat,
                                    onClick = { onSelect(contact) },
                                )
                            }
                        }
                        item(key = "sheet-bottom-space") {
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
    )
}

@Composable
private fun ContactRow(
    contact: Contact,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            title = contact.title,
            seed = "${contact.type.name}:${contact.targetId}",
            isGroup = contact.type == ConversationType.GROUP,
            size = 42.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = contact.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (contact.subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = contact.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (contact.type == ConversationType.GROUP) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = colors.surfaceVariant,
            ) {
                Text(
                    text = "群",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}
