package com.xiaoyu.feature.chat

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubble
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.Image as ImageIcon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xiaoyu.core.model.ChatMessage
import com.xiaoyu.core.model.ConnectionStatus
import com.xiaoyu.core.model.Conversation
import com.xiaoyu.core.model.ConversationType
import com.xiaoyu.core.model.MessageKind
import com.xiaoyu.core.model.MessageStatus
import com.xiaoyu.core.ui.components.Avatar
import com.xiaoyu.core.ui.components.EmptyState
import com.xiaoyu.core.ui.theme.XiaoyuTokens
import com.xiaoyu.core.ui.util.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun ChatRoute(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenConnection: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.sendImage(uri.toString())
    }
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.sendFile(uri.toString())
    }

    // 离开聊天页（返回或去连接页）就取消“正在阅读”标记，这样期间到达的消息仍会累计未读。
    DisposableEffect(viewModel) {
        viewModel.onScreenEntered()
        onDispose { viewModel.onScreenLeft() }
    }

    LaunchedEffect(state.openMedia?.id) {
        val request = state.openMedia ?: return@LaunchedEffect
        val opened = openLocalMedia(context, request)
        viewModel.onOpenMediaHandled()
        if (!opened) viewModel.onOpenMediaFailed("没有可打开此文件的应用")
    }

    ChatScreen(
        state = state,
        onBack = onBack,
        onOpenConnection = onOpenConnection,
        onInputChange = viewModel::onInputChange,
        onSend = viewModel::send,
        onRetry = viewModel::retry,
        onLoadOlder = viewModel::loadOlder,
        onNoticeShown = viewModel::dismissNotice,
        onPickImage = {
            imagePicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onPickFile = { filePicker.launch(arrayOf("*/*")) },
        onDownloadMedia = { message -> viewModel.downloadMedia(message, openAfter = false) },
        onFileClick = viewModel::onFileClick,
    )
}

private fun openLocalMedia(context: Context, request: OpenMediaRequest): Boolean {
    val file = File(request.localPath)
    if (!file.isFile) return false
    val mime = request.mimeType
        ?.takeIf { it.isNotBlank() && it != "image/*" }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
        ?: "*/*"
    return try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("media", uri)
        }
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatUiState,
    onBack: () -> Unit,
    onOpenConnection: () -> Unit,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onRetry: (Long) -> Unit,
    onLoadOlder: () -> Unit,
    onNoticeShown: () -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onDownloadMedia: (ChatMessage) -> Unit,
    onFileClick: (ChatMessage) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extra = XiaoyuTokens.extraColors
    val snackbarHostState = remember { SnackbarHostState() }
    var showAttachSheet by remember { mutableStateOf(false) }
    var previewImagePath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = notice, withDismissAction = true)
        onNoticeShown()
    }

    Scaffold(
        containerColor = extra.chatBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ChatTopBar(
                conversation = state.conversation,
                onBack = onBack,
            )
        },
        bottomBar = {
            ChatInputBar(
                input = state.input,
                connected = state.connection.isConnected,
                canSend = state.canSend,
                isImportingMedia = state.isImportingMedia,
                onInputChange = onInputChange,
                onSend = onSend,
                onOpenConnection = onOpenConnection,
                onAttach = { showAttachSheet = true },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val bubbleMaxWidth = maxWidth * 0.72f
            when {
                state.isLoadingHistory && state.messages.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "正在同步聊天记录…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                state.messages.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Outlined.ChatBubble,
                        title = "还没有消息",
                        message = if (state.connection.isConnected) {
                            "发一条消息，或从下方发送图片和文件。"
                        } else {
                            "连接 SnowLuma 后就可以收发消息了。"
                        },
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    MessageList(
                        state = state,
                        bubbleMaxWidth = bubbleMaxWidth,
                        onRetry = onRetry,
                        onLoadOlder = onLoadOlder,
                        onDownloadMedia = onDownloadMedia,
                        onFileClick = onFileClick,
                        onPreviewImage = { path -> previewImagePath = path },
                    )
                }
            }
        }
    }

    if (showAttachSheet) {
        AttachmentSheet(
            onDismiss = { showAttachSheet = false },
            onPickImage = {
                showAttachSheet = false
                onPickImage()
            },
            onPickFile = {
                showAttachSheet = false
                onPickFile()
            },
        )
    }

    previewImagePath?.let { path ->
        ImagePreviewDialog(
            path = path,
            onDismiss = { previewImagePath = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    conversation: Conversation?,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    TopAppBar(
        title = {
            Column {
                Text(
                    text = conversation?.title ?: "聊天",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (conversation != null) {
                    Text(
                        text = when (conversation.type) {
                            ConversationType.GROUP -> "群聊"
                            ConversationType.PRIVATE -> "私聊"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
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
            containerColor = colors.surface,
            scrolledContainerColor = colors.surface,
        ),
    )
}

@Composable
private fun MessageList(
    state: ChatUiState,
    bubbleMaxWidth: Dp,
    onRetry: (Long) -> Unit,
    onLoadOlder: () -> Unit,
    onDownloadMedia: (ChatMessage) -> Unit,
    onFileClick: (ChatMessage) -> Unit,
    onPreviewImage: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val messages = state.messages
    val reversed = remember(messages) { messages.asReversed() }
    val newestKey = messages.lastOrNull()?.localId

    LaunchedEffect(newestKey) {
        if (newestKey != null && reversed.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        reverseLayout = true,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(
            items = reversed,
            key = { _, message -> message.localId },
        ) { reverseIndex, message ->
            val chronologicalIndex = messages.lastIndex - reverseIndex
            val previous = messages.getOrNull(chronologicalIndex - 1)
            val showSeparator = TimeFormat.shouldShowSeparator(previous?.timestamp, message.timestamp)
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showSeparator) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceVariant.copy(alpha = 0.85f),
                        ) {
                            Text(
                                text = TimeFormat.messageTime(message.timestamp),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                MessageBubble(
                    message = message,
                    bubbleMaxWidth = bubbleMaxWidth,
                    connected = state.connection.isConnected,
                    downloading = message.localId in state.downloadingMediaIds,
                    downloadFailed = message.localId in state.failedMediaIds,
                    onRetry = { onRetry(message.localId) },
                    onDownloadMedia = { onDownloadMedia(message) },
                    onFileClick = { onFileClick(message) },
                    onPreviewImage = onPreviewImage,
                )
            }
        }

        if (state.hasMoreHistory) {
            item(key = "load-older") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isLoadingOlder) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = colors.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "正在加载更早消息…",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    } else {
                        TextButton(onClick = onLoadOlder) {
                            Text(
                                text = "加载更早消息",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    bubbleMaxWidth: Dp,
    connected: Boolean,
    downloading: Boolean,
    downloadFailed: Boolean,
    onRetry: () -> Unit,
    onDownloadMedia: () -> Unit,
    onFileClick: () -> Unit,
    onPreviewImage: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val avatarSeed = if (message.isSelf) {
        "self:${message.accountId}"
    } else {
        "${message.conversationId}:${message.senderId}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (message.isSelf) {
            Spacer(Modifier.weight(1f))

            when (message.status) {
                MessageStatus.FAILED -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onRetry),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Error,
                            contentDescription = "发送失败，点按重试",
                            tint = colors.error,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                MessageStatus.SENDING -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .size(30.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(14.dp)
                                .semantics { contentDescription = "发送中" },
                            strokeWidth = 1.8.dp,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                else -> Unit
            }

            MessageContent(
                message = message,
                isSelf = true,
                maxWidth = bubbleMaxWidth,
                connected = connected,
                downloading = downloading,
                downloadFailed = downloadFailed,
                onDownloadMedia = onDownloadMedia,
                onFileClick = onFileClick,
                onPreviewImage = onPreviewImage,
            )
            Spacer(Modifier.width(8.dp))
            Avatar(title = "我", seed = avatarSeed, size = 38.dp)
        } else {
            Avatar(title = message.senderName, seed = avatarSeed, size = 38.dp)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f, fill = false)) {
                if (message.isGroup) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                    )
                }
                MessageContent(
                    message = message,
                    isSelf = false,
                    maxWidth = bubbleMaxWidth,
                    connected = connected,
                    downloading = downloading,
                    downloadFailed = downloadFailed,
                    onDownloadMedia = onDownloadMedia,
                    onFileClick = onFileClick,
                    onPreviewImage = onPreviewImage,
                )
            }
            Spacer(Modifier.width(24.dp))
        }
    }
}

@Composable
private fun MessageContent(
    message: ChatMessage,
    isSelf: Boolean,
    maxWidth: Dp,
    connected: Boolean,
    downloading: Boolean,
    downloadFailed: Boolean,
    onDownloadMedia: () -> Unit,
    onFileClick: () -> Unit,
    onPreviewImage: (String) -> Unit,
) {
    when (message.kind) {
        MessageKind.IMAGE -> ImageBubble(
            message = message,
            isSelf = isSelf,
            maxWidth = maxWidth,
            connected = connected,
            downloading = downloading,
            downloadFailed = downloadFailed,
            onDownloadMedia = onDownloadMedia,
            onPreviewImage = onPreviewImage,
        )

        MessageKind.FILE -> FileBubble(
            message = message,
            isSelf = isSelf,
            maxWidth = maxWidth,
            downloading = downloading,
            downloadFailed = downloadFailed,
            onFileClick = onFileClick,
        )

        else -> Bubble(
            text = message.text,
            isSelf = isSelf,
            maxWidth = maxWidth,
        )
    }
}

@Composable
private fun ImageBubble(
    message: ChatMessage,
    isSelf: Boolean,
    maxWidth: Dp,
    connected: Boolean,
    downloading: Boolean,
    downloadFailed: Boolean,
    onDownloadMedia: () -> Unit,
    onPreviewImage: (String) -> Unit,
) {
    val extra = XiaoyuTokens.extraColors
    val background = if (isSelf) extra.bubbleSelf else extra.bubbleOther
    val contentColor = if (isSelf) extra.onBubbleSelf else extra.onBubbleOther
    val shape = if (isSelf) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    }
    val existingFile = rememberExistingFile(message.media?.localPath)
    val bitmap by rememberBitmap(existingFile?.absolutePath)
    val media = message.media
    val hasRemoteUrl = !media?.remoteUrl.isNullOrBlank()
    val canResolve = hasRemoteUrl || !media?.fileId.isNullOrBlank() || !media?.serverFile.isNullOrBlank()

    // 收到图片后自动下载一次；失败后不自动重试，等用户点按。
    LaunchedEffect(
        message.localId,
        existingFile?.absolutePath,
        downloading,
        downloadFailed,
        connected,
        hasRemoteUrl,
        canResolve,
    ) {
        if (existingFile == null && !downloading && !downloadFailed &&
            (hasRemoteUrl || (connected && canResolve))
        ) {
            onDownloadMedia()
        }
    }

    if (existingFile != null && bitmap != null) {
        val decoded = bitmap!!
        val ratio = decoded.width.toFloat() / decoded.height.coerceAtLeast(1)
        val maxWidthValue = minOf(maxWidth, 220.dp).value
        var displayWidth = maxWidthValue
        var displayHeight = maxWidthValue / ratio
        if (displayHeight > 280f) {
            displayHeight = 280f
            displayWidth = 280f * ratio
        }
        Image(
            bitmap = decoded.asImageBitmap(),
            contentDescription = "图片消息",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(displayWidth.dp, displayHeight.dp)
                .clip(shape)
                .background(background)
                .clickable { onPreviewImage(existingFile.absolutePath) },
        )
    } else {
        val placeholder = when {
            downloading -> "正在加载图片…"
            downloadFailed -> "图片加载失败，点按重试"
            existingFile != null && bitmap == null -> "图片无法显示"
            !canResolve -> "图片不可用"
            !connected && !hasRemoteUrl -> "连接后加载图片"
            else -> "准备加载图片…"
        }
        Surface(
            modifier = Modifier
                .width(200.dp)
                .height(120.dp)
                .clip(shape)
                .clickable(enabled = !downloading && canResolve) { onDownloadMedia() }
                .semantics { contentDescription = "图片消息" },
            shape = shape,
            color = background,
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (downloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = contentColor,
                    )
                    Spacer(Modifier.height(8.dp))
                } else if (downloadFailed || (existingFile != null && bitmap == null)) {
                    Icon(
                        imageVector = Icons.Rounded.BrokenImage,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                )
            }
        }
    }
}

@Composable
private fun FileBubble(
    message: ChatMessage,
    isSelf: Boolean,
    maxWidth: Dp,
    downloading: Boolean,
    downloadFailed: Boolean,
    onFileClick: () -> Unit,
) {
    val extra = XiaoyuTokens.extraColors
    val colors = MaterialTheme.colorScheme
    val background = if (isSelf) extra.bubbleSelf else extra.bubbleOther
    val contentColor = if (isSelf) extra.onBubbleSelf else extra.onBubbleOther
    val shape = if (isSelf) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    }
    val existingFile = rememberExistingFile(message.media?.localPath)
    val media = message.media
    val hasSource = !media?.remoteUrl.isNullOrBlank() ||
        !media?.fileId.isNullOrBlank() ||
        !media?.serverFile.isNullOrBlank()
    val fileName = media?.fileName?.takeIf { it.isNotBlank() } ?: "文件"
    val sizeText = media?.sizeBytes?.takeIf { it > 0L }?.let(::formatFileSize)
    val subtitle = when {
        downloading -> "下载中…"
        downloadFailed -> "下载失败，点按重试"
        existingFile != null -> listOfNotNull(sizeText, "点击打开").joinToString(" · ")
        !hasSource -> listOfNotNull(sizeText, "文件不可用").joinToString(" · ")
        else -> listOfNotNull(sizeText, "点击下载").joinToString(" · ")
    }

    Surface(
        modifier = Modifier
            .widthIn(min = 190.dp, max = maxWidth)
            .clip(shape)
            .clickable(enabled = !downloading && (existingFile != null || hasSource), onClick = onFileClick),
        shape = shape,
        color = background,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = if (isSelf) contentColor else colors.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (downloading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(16.dp)
                        .semantics { contentDescription = "文件下载中" },
                    strokeWidth = 2.dp,
                    color = contentColor,
                )
            } else {
                Icon(
                    imageVector = if (existingFile != null) Icons.Rounded.OpenInNew else Icons.Rounded.Download,
                    contentDescription = if (existingFile != null) "打开文件" else "下载文件",
                    tint = contentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun Bubble(
    text: String,
    isSelf: Boolean,
    maxWidth: Dp,
) {
    val extra = XiaoyuTokens.extraColors
    val background = if (isSelf) extra.bubbleSelf else extra.bubbleOther
    val contentColor = if (isSelf) extra.onBubbleSelf else extra.onBubbleOther
    val shape = if (isSelf) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
    }
    Surface(
        modifier = Modifier.widthIn(max = maxWidth),
        shape = shape,
        color = background,
    ) {
        SelectionContainer {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                color = contentColor,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachmentSheet(
    onDismiss: () -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = "发送图片或文件",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            AttachmentOption(
                icon = Icons.Rounded.ImageIcon,
                title = "图片",
                subtitle = "从相册选择，聊天中直接预览",
                onClick = onPickImage,
            )
            AttachmentOption(
                icon = Icons.Rounded.InsertDriveFile,
                title = "文件",
                subtitle = "文档、压缩包等，单个不超过 100 MB",
                onClick = onPickFile,
            )
        }
    }
}

@Composable
private fun AttachmentOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ImagePreviewDialog(
    path: String,
    onDismiss: () -> Unit,
) {
    val bitmap by rememberBitmap(path)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "图片预览",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                )
            } else {
                CircularProgressIndicator(color = Color.White)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .navigationBarsPadding()
                    .padding(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭预览",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ChatInputBar(
    input: String,
    connected: Boolean,
    canSend: Boolean,
    isImportingMedia: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onOpenConnection: () -> Unit,
    onAttach: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val extra = XiaoyuTokens.extraColors

    Surface(
        color = colors.surface,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            if (!connected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(extra.warningContainer)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = extra.onWarningContainer,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "SnowLuma 未连接，暂时无法发送",
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.onWarningContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "去连接",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = extra.onWarningContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenConnection)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                IconButton(
                    onClick = onAttach,
                    enabled = connected && !isImportingMedia,
                    modifier = Modifier.size(42.dp),
                ) {
                    if (isImportingMedia) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .semantics { contentDescription = "正在准备文件" },
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "发送图片或文件",
                            tint = if (connected) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.4f),
                        )
                    }
                }
                Spacer(Modifier.width(2.dp))
                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(extra.inputBackground)
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (input.isEmpty()) {
                                Text(
                                    text = "发消息…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier.height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceVariant,
                        disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.55f),
                    ),
                ) {
                    Text("发送", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun rememberExistingFile(path: String?): File? =
    remember(path) { path?.let { File(it).takeIf(File::isFile) } }

@Composable
private fun rememberBitmap(path: String?): androidx.compose.runtime.State<Bitmap?> =
    produceState<Bitmap?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeBitmap(path) }
        }
    }

private fun decodeBitmap(path: String, maxDimension: Int = 1280): Bitmap? {
    val file = File(path)
    if (!file.isFile) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val decoded = runCatching {
            val source = ImageDecoder.createSource(file)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val maxSide = maxOf(width, height)
                if (maxSide > maxDimension && maxSide > 0) {
                    val scale = maxDimension.toFloat() / maxSide
                    decoder.setTargetSize(
                        maxOf(1, (width * scale).toInt()),
                        maxOf(1, (height * scale).toInt()),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
        if (decoded != null) return decoded
    }
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide > 0 && maxSide / sample > maxDimension * 2) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB")
    var value = bytes / 1024.0
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index += 1
    }
    return if (value >= 100.0) {
        String.format(Locale.US, "%.0f %s", value, units[index])
    } else {
        String.format(Locale.US, "%.1f %s", value, units[index])
    }
}
