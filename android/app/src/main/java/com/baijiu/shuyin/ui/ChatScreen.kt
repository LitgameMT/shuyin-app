package com.baijiu.shuyin.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.baijiu.shuyin.data.ChatMessage
import com.baijiu.shuyin.data.DouyinLinkDetector
import com.baijiu.shuyin.data.DouyinMeta
import com.baijiu.shuyin.data.MessageTimeFormatter
import com.baijiu.shuyin.data.PlayerEntry
import com.baijiu.shuyin.data.PlayerPlaylist
import com.baijiu.shuyin.data.ReplyMeta
import com.baijiu.shuyin.data.Room
import com.baijiu.shuyin.data.SupabaseRepository
import com.baijiu.shuyin.player.ShuyinMusicController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class FullscreenTextPreview(
    val senderName: String,
    val text: String,
    val createdAt: String = ""
)

private const val COVER_UA =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    room: Room,
    mySenderId: String,
    repo: SupabaseRepository,
    onRoomRenamed: (Room) -> Unit,
    onOpenPlaylist: (PlayerPlaylist) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentRoom by remember(room.id) { mutableStateOf(room) }
    LaunchedEffect(room.name) { currentRoom = room }

    // 优先秒出内存缓存，彻底消除切换页面时的白屏转圈
    val initialCached = remember(room.id) { repo.getCachedMessages(room.id) }
    var messages by remember(room.id) { mutableStateOf(initialCached) }
    var isLoading by remember(room.id) { mutableStateOf(initialCached.isEmpty()) }
    var isSending by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ReplyMeta?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var previewTextTarget by remember { mutableStateOf<FullscreenTextPreview?>(null) }
    var highlightedMsgId by remember { mutableStateOf<String?>(null) }
    var activeSubPage by remember { mutableStateOf<RoomSubPage?>(null) }
    var isSavingImage by remember { mutableStateOf(false) }

    BackHandler(enabled = activeSubPage != null) {
        activeSubPage = when (activeSubPage) {
            RoomSubPage.ESSENCE, RoomSubPage.SEARCH -> RoomSubPage.INFO
            RoomSubPage.INFO -> null
            null -> null
        }
    }

    fun appendUnique(msg: ChatMessage) {
        messages = repo.appendCachedMessage(room.id, msg)
    }

    fun refreshMessages(silent: Boolean = false) {
        scope.launch {
            if (!silent && messages.isEmpty()) isLoading = true
            repo.fetchMessages(room.id)
                .onSuccess { messages = it }
                .onFailure { snackbarHostState.showSnackbar(it.message ?: "刷新失败") }
            isLoading = false
        }
    }

    fun openVideoFromMessage(clickedMsg: ChatMessage) {
        val clickedMeta = clickedMsg.douyinMeta ?: return
        if (clickedMeta.isAudio) {
            val audioMsgs = messages.filter {
                !it.isRecalled && it.msgType == "douyin" && it.douyinMeta?.isAudio == true
            }
            if (audioMsgs.isEmpty()) return
            val idx = audioMsgs.indexOfFirst { it.id == clickedMsg.id }.coerceAtLeast(0)
            val rawTracks = audioMsgs.map { it.douyinMeta!! }
            val clickedTrack = rawTracks[idx]
            if (clickedTrack.isExpiredSoon()) {
                Toast.makeText(context, "直链已过期，正在自动刷新...", Toast.LENGTH_SHORT).show()
                scope.launch {
                    val fresh = repo.resolveFreshAudioMeta(clickedTrack)
                    val updatedList = rawTracks.toMutableList().apply { this[idx] = fresh }
                    ShuyinMusicController.playQueue(
                        context = context,
                        tracks = updatedList,
                        startIndex = idx,
                        expand = true
                    )
                }
            } else {
                ShuyinMusicController.playQueue(
                    context = context,
                    tracks = rawTracks,
                    startIndex = idx,
                    expand = true
                )
            }
            return
        }
        val videoMsgs = messages.filter {
            !it.isRecalled && it.msgType == "douyin" && it.douyinMeta != null && !it.douyinMeta.isAudio
        }
        val entries = videoMsgs.map { PlayerEntry(meta = it.douyinMeta!!, replyMeta = it.toReplyMeta()) }
        if (entries.isEmpty()) return
        val idx = videoMsgs.indexOfFirst { it.id == clickedMsg.id }.coerceAtLeast(0)
        onOpenPlaylist(PlayerPlaylist(entries = entries, initialIndex = idx, roomId = room.id))
    }

    fun locateMessageById(msgId: String) {
        val idx = messages.indexOfFirst { it.id == msgId }
        if (idx < 0) {
            Toast.makeText(context, "原文消息较早，不在当前已加载记录中", Toast.LENGTH_SHORT).show()
            return
        }
        activeSubPage = null
        scope.launch {
            listState.animateScrollToItem(idx)
            highlightedMsgId = msgId
            delay(1800)
            if (highlightedMsgId == msgId) {
                highlightedMsgId = null
            }
        }
    }

    fun handleClickReply(reply: ReplyMeta) {
        val orig = messages.firstOrNull { it.id == reply.id }
        val targetType = orig?.msgType ?: reply.msgType
        when (targetType) {
            "douyin" -> {
                if (orig?.douyinMeta != null) {
                    openVideoFromMessage(orig)
                } else {
                    Toast.makeText(context, "该引用视频较早，暂未在当前历史记录中", Toast.LENGTH_SHORT).show()
                }
            }

            "image" -> {
                val url = orig?.imageUrl
                if (!url.isNullOrBlank()) {
                    previewImageUrl = url
                } else {
                    Toast.makeText(context, "该引用图片较早，暂未在当前历史记录中", Toast.LENGTH_SHORT).show()
                }
            }

            else -> {
                val fullText = orig?.content?.takeIf { it.isNotBlank() } ?: reply.preview
                previewTextTarget = FullscreenTextPreview(
                    senderName = orig?.senderName?.ifBlank { reply.senderName } ?: reply.senderName,
                    text = fullText,
                    createdAt = orig?.createdAt.orEmpty()
                )
            }
        }
    }

    fun locateOriginalMessage(reply: ReplyMeta) {
        locateMessageById(reply.id)
    }

    fun copyToClipboard(label: String, text: String, toastMsg: String = "已复制") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
    }

    // 首次进入若无缓存显示加载，有缓存则静默后台更新
    LaunchedEffect(room.id) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
        refreshMessages(silent = messages.isNotEmpty())
    }

    DisposableEffect(room.id) {
        val unsubscribe = repo.subscribeRoomMessages(room.id, scope) { incoming ->
            scope.launch {
                appendUnique(incoming)
            }
        }
        onDispose { unsubscribe() }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val pendingReply = replyingTo
            replyingTo = null
            scope.launch {
                isSending = true
                repo.uploadImageAndSend(context, room.id, uri, replyTo = pendingReply)
                    .onSuccess { appendUnique(it) }
                    .onFailure { snackbarHostState.showSnackbar(it.message ?: "图片发送失败") }
                isSending = false
            }
        }
    }

    val hasDouyinLink = remember(inputText) { DouyinLinkDetector.containsDouyinLink(inputText) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(currentRoom.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "暗号：${currentRoom.code}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshMessages(silent = false) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                    IconButton(onClick = { activeSubPage = RoomSubPage.INFO }) {
                        Icon(Icons.Default.MoreHoriz, contentDescription = "聊天信息")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (isLoading && messages.isEmpty()) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                } else if (messages.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "这里很安静",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "发一句消息、一张图，或直接粘贴抖音分享链接试试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(messages, key = { _, it -> it.id }) { index, msg ->
                            val prevIso = messages.getOrNull(index - 1)?.createdAt
                            val showTimeDivider = remember(prevIso, msg.createdAt) {
                                MessageTimeFormatter.shouldShowDivider(prevIso, msg.createdAt)
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showTimeDivider) {
                                    val dividerLabel = remember(msg.createdAt) {
                                        MessageTimeFormatter.formatDivider(msg.createdAt)
                                    }
                                    if (dividerLabel.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                            ) {
                                                Text(
                                                    text = dividerLabel,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                MessageItemRow(
                                    message = msg,
                                    isMine = msg.senderId == mySenderId,
                                    isHighlighted = highlightedMsgId == msg.id,
                                    onClickVideo = { openVideoFromMessage(msg) },
                                    onPreviewImage = { previewImageUrl = it },
                                    onClickReply = { handleClickReply(it) },
                                    onLocateReply = { locateOriginalMessage(it) },
                                    onReply = { replyingTo = msg.toReplyMeta() },
                                    onCopy = {
                                        if (msg.msgType == "douyin") {
                                            val m = msg.douyinMeta?.let { repo.getCachedVideoMeta(it.rawUrl, it.awemeId) ?: it }
                                            val direct = m?.directMediaUrl().orEmpty()
                                            if (direct.isNotBlank()) {
                                                val toast = if (m?.isAudio == true) "已复制音乐直链" else "已复制视频直链"
                                                copyToClipboard("shuyin_direct_url", direct, toast)
                                            } else {
                                                Toast.makeText(context, "暂无可用直链，请点进播放后刷新直链", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            val txt = msg.content.orEmpty()
                                            if (txt.isNotBlank()) copyToClipboard("shuyin_msg", txt)
                                        }
                                    },
                                    onSaveImage = {
                                        val url = msg.imageUrl
                                        if (!url.isNullOrBlank()) {
                                            scope.launch {
                                                repo.saveImageToGallery(context, url)
                                                    .onSuccess { Toast.makeText(context, "图片已保存到相册", Toast.LENGTH_SHORT).show() }
                                                    .onFailure { Toast.makeText(context, it.message ?: "保存失败", Toast.LENGTH_SHORT).show() }
                                            }
                                        }
                                    },
                                    onSaveMedia = {
                                        val meta = msg.douyinMeta
                                        if (meta != null) {
                                            val startTip = if (meta.isAudio) "开始下载 MP3 到 Music/Shuyin..." else "开始下载保存到相册..."
                                            Toast.makeText(context, startTip, Toast.LENGTH_SHORT).show()
                                            scope.launch {
                                                repo.downloadDouyinMediaToGallery(context, meta)
                                                    .onSuccess { res ->
                                                        Toast.makeText(context, res.summary, Toast.LENGTH_LONG).show()
                                                    }
                                                    .onFailure {
                                                        Toast.makeText(context, it.message ?: "下载失败", Toast.LENGTH_LONG).show()
                                                    }
                                            }
                                        }
                                    },
                                    onToggleEssence = {
                                        val nextVal = !msg.isEssence
                                        scope.launch {
                                            repo.toggleMessageEssence(room.id, msg.id, nextVal)
                                                .onSuccess { updated ->
                                                    appendUnique(updated)
                                                    Toast.makeText(
                                                        context,
                                                        if (nextVal) "已设为群精华" else "已移出群精华",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                .onFailure { Toast.makeText(context, it.message ?: "操作失败", Toast.LENGTH_SHORT).show() }
                                        }
                                    },
                                    onRecall = {
                                        scope.launch {
                                            repo.recallMessage(room.id, msg.id)
                                                .onSuccess { updated ->
                                                    appendUnique(updated)
                                                    Toast.makeText(context, "已撤回消息", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure { Toast.makeText(context, it.message ?: "撤回失败", Toast.LENGTH_SHORT).show() }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 悬浮迷你音乐播放条（后台播放音乐时显示，点按展开全屏播放器）
            MusicMiniPlayerBar(
                onOpenFull = { ShuyinMusicController.expandPlayer() }
            )

            // 引用回复提示条
            if (replyingTo != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "回复 ${replyingTo!!.senderName}：${replyingTo!!.preview}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { replyingTo = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "取消引用", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            if (hasDouyinLink) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "已识别抖音 / B站 / 网易云音乐链接，发送后将自动解析为播放卡片",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // 底部极简输入栏
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = !isSending,
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(
                            Icons.Default.Image,
                            contentDescription = "发送图片",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("说点什么，或粘贴抖音 / B站链接...", fontSize = 14.sp) },
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(Modifier.width(6.dp))

                    if (isSending) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(22.dp)
                        )
                    } else {
                        IconButton(
                            enabled = inputText.isNotBlank(),
                            onClick = {
                                val textToSend = inputText.trim()
                                val pendingReply = replyingTo
                                inputText = ""
                                replyingTo = null
                                scope.launch {
                                    isSending = true
                                    val url = DouyinLinkDetector.extractUrl(textToSend)
                                    val result = if (url != null) {
                                        val note = if (textToSend.length < 40 && textToSend != url) {
                                            textToSend.replace(url, "").trim()
                                        } else {
                                            null
                                        }
                                        repo.sendDouyinMessage(room.id, url, note, replyTo = pendingReply)
                                    } else {
                                        repo.sendTextMessage(room.id, textToSend, replyTo = pendingReply)
                                    }
                                    result
                                        .onSuccess { appendUnique(it) }
                                        .onFailure {
                                            inputText = textToSend
                                            replyingTo = pendingReply
                                            snackbarHostState.showSnackbar(it.message ?: "发送失败")
                                        }
                                    isSending = false
                                }
                            }
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "发送",
                                tint = if (inputText.isNotBlank()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // 群设置 / 群精华 / 查找聊天内容 独立子页面叠加层（零破坏聊天页滚动位置）
    when (activeSubPage) {
        RoomSubPage.INFO -> RoomInfoScreen(
            room = currentRoom,
            essenceCount = messages.count { it.isEssence && !it.isRecalled },
            repo = repo,
            onRoomRenamed = { updated ->
                currentRoom = updated
                onRoomRenamed(updated)
            },
            onOpenEssence = { activeSubPage = RoomSubPage.ESSENCE },
            onOpenSearch = { activeSubPage = RoomSubPage.SEARCH },
            onBack = { activeSubPage = null }
        )

        RoomSubPage.ESSENCE -> RoomEssenceScreen(
            messages = messages,
            onOpenVideo = { openVideoFromMessage(it) },
            onPreviewImage = { previewImageUrl = it },
            onLocateMessage = { locateMessageById(it) },
            onRemoveEssence = { target ->
                scope.launch {
                    repo.toggleMessageEssence(room.id, target.id, false)
                        .onSuccess { updated ->
                            appendUnique(updated)
                            Toast.makeText(context, "已移出群精华", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { Toast.makeText(context, it.message ?: "操作失败", Toast.LENGTH_SHORT).show() }
                }
            },
            onBack = { activeSubPage = RoomSubPage.INFO }
        )

        RoomSubPage.SEARCH -> RoomSearchScreen(
            messages = messages,
            onOpenVideo = { openVideoFromMessage(it) },
            onPreviewImage = { previewImageUrl = it },
            onLocateMessage = { locateMessageById(it) },
            onBack = { activeSubPage = RoomSubPage.INFO }
        )

        null -> {}
    }

    // 全屏查看大图弹窗（单击关闭，长按保存图片到相册）
    if (previewImageUrl != null) {
        val currentUrl = previewImageUrl!!
        Dialog(
            onDismissRequest = { previewImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .combinedClickable(
                        onClick = { previewImageUrl = null },
                        onLongClick = {
                            if (!isSavingImage) {
                                isSavingImage = true
                                scope.launch {
                                    repo.saveImageToGallery(context, currentUrl)
                                        .onSuccess {
                                            Toast.makeText(context, "已保存到系统相册 Pictures/Shuyin", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "保存失败", Toast.LENGTH_SHORT).show()
                                        }
                                    isSavingImage = false
                                }
                            }
                        }
                    )
            ) {
                AsyncImage(
                    model = currentUrl,
                    contentDescription = "图片预览",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp)
                ) {
                    Text(
                        text = if (isSavingImage) "正在保存..." else "长按图片可保存到相册 · 单击关闭",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }

    // 整屏显示引用文字弹窗（单击关闭，长按复制全文）
    if (previewTextTarget != null) {
        val targetText = previewTextTarget!!
        Dialog(
            onDismissRequest = { previewTextTarget = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF6F7F4))
                    .combinedClickable(
                        onClick = { previewTextTarget = null },
                        onLongClick = { copyToClipboard("shuyin_quote_text", targetText.text) }
                    )
                    .padding(horizontal = 28.dp, vertical = 48.dp)
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = targetText.text,
                        fontSize = 24.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF1B1F1D),
                        textAlign = TextAlign.Center
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val fullTime = remember(targetText.createdAt) {
                        MessageTimeFormatter.formatFull(targetText.createdAt)
                    }
                    Text(
                        text = if (fullTime.isNotBlank()) "来自 ${targetText.senderName} · $fullTime" else "来自 ${targetText.senderName}",
                        fontSize = 13.sp,
                        color = Color(0xFF5A6660)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "长按复制文字 · 单击任意处关闭",
                        fontSize = 11.sp,
                        color = Color(0xFF8A948E)
                    )
                }
            }
        }
    }

}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageItemRow(
    message: ChatMessage,
    isMine: Boolean,
    isHighlighted: Boolean,
    onClickVideo: () -> Unit,
    onPreviewImage: (String) -> Unit,
    onClickReply: (ReplyMeta) -> Unit,
    onLocateReply: (ReplyMeta) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onSaveImage: () -> Unit,
    onSaveMedia: () -> Unit,
    onToggleEssence: () -> Unit,
    onRecall: () -> Unit
) {
    // 已撤回消息：居中淡灰提示
    if (message.isRecalled) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${message.senderName.ifBlank { "成员" }} 撤回了一条消息",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
        return
    }

    val highlightBg by animateColorAsState(
        targetValue = if (isHighlighted) Color(0xFF2D5A4C).copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(durationMillis = 360),
        label = "msg_highlight"
    )
    var showLocatePopup by remember(message.id) { mutableStateOf(false) }
    var showActionPopup by remember(message.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(highlightBg)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        val timeText = remember(message.createdAt) {
            MessageTimeFormatter.formatShort(message.createdAt)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            if (isMine && message.isEssence) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFFFFF3D1)
                ) {
                    Text(
                        text = "★ 精华",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF9C6B00),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            if (isMine && timeText.isNotBlank()) {
                Text(
                    text = timeText,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
            Text(
                text = message.senderName.ifBlank { "匿名" },
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isMine && timeText.isNotBlank()) {
                Text(
                    text = timeText,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
            if (!isMine && message.isEssence) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xFFFFF3D1)
                ) {
                    Text(
                        text = "★ 精华",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF9C6B00),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }

        // 引用块（单击直接看视频/大图/整屏文字，长按弹出白色气泡「定位到原文位置」）
        if (message.replyTo != null) {
            val reply = message.replyTo
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.90f),
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .widthIn(max = 260.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = { onClickReply(reply) },
                            onLongClick = { showLocatePopup = true }
                        )
                ) {
                    Text(
                        text = "回复 ${reply.senderName}：${reply.preview}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                if (showLocatePopup) {
                    Popup(
                        alignment = Alignment.TopCenter,
                        offset = IntOffset(0, -132),
                        onDismissRequest = { showLocatePopup = false },
                        properties = PopupProperties(focusable = true)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                shadowElevation = 8.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        showLocatePopup = false
                                        onLocateReply(reply)
                                    }
                            ) {
                                Text(
                                    text = "定位到原文位置",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF1B1F1D),
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp)
                                )
                            }
                            Canvas(modifier = Modifier.size(width = 14.dp, height = 7.dp)) {
                                val triangle = Path().apply {
                                    moveTo(0f, 0f)
                                    lineTo(size.width, 0f)
                                    lineTo(size.width / 2f, size.height)
                                    close()
                                }
                                drawPath(path = triangle, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 消息主体 + 深色悬浮操作气泡（Popconfirm，参考图二）
        Box {
            when (message.msgType) {
                "douyin" -> {
                    val meta = message.douyinMeta
                    if (meta != null) {
                        if (meta.isAudio) {
                            MusicCardBubble(
                                meta = meta,
                                note = message.content,
                                isMine = isMine,
                                onClick = onClickVideo,
                                onLongClick = { showActionPopup = true }
                            )
                        } else {
                            DouyinCardBubble(
                                meta = meta,
                                note = message.content,
                                isMine = isMine,
                                onClick = onClickVideo,
                                onLongClick = { showActionPopup = true }
                            )
                        }
                    }
                }

                "image" -> {
                    val url = message.imageUrl.orEmpty()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .widthIn(max = 240.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = { if (url.isNotBlank()) onPreviewImage(url) },
                                onLongClick = { showActionPopup = true }
                            )
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = "聊天图片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                        )
                    }
                }

                else -> {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isMine) 16.dp else 4.dp,
                            bottomEnd = if (isMine) 4.dp else 16.dp
                        ),
                        color = if (isMine) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        tonalElevation = if (isMine) 0.dp else 1.dp,
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (isMine) 16.dp else 4.dp,
                                    bottomEnd = if (isMine) 4.dp else 16.dp
                                )
                            )
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { showActionPopup = true }
                            )
                    ) {
                        Text(
                            text = message.content.orEmpty(),
                            color = if (isMine) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            if (showActionPopup) {
                Popup(
                    alignment = if (isMine) Alignment.TopEnd else Alignment.TopStart,
                    offset = IntOffset(0, -186),
                    onDismissRequest = { showActionPopup = false },
                    properties = PopupProperties(focusable = true)
                ) {
                    Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF333538),
                            shadowElevation = 10.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PopActionItem(
                                    icon = Icons.AutoMirrored.Filled.Reply,
                                    label = "回复",
                                    onClick = {
                                        showActionPopup = false
                                        onReply()
                                    }
                                )
                                if (message.msgType == "text" || message.msgType == "douyin") {
                                    PopActionItem(
                                        icon = Icons.Default.ContentCopy,
                                        label = if (message.msgType == "douyin") "复制直链" else "复制",
                                        onClick = {
                                            showActionPopup = false
                                            onCopy()
                                        }
                                    )
                                }
                                if (message.msgType == "image") {
                                    PopActionItem(
                                        icon = Icons.Default.Download,
                                        label = "保存",
                                        onClick = {
                                            showActionPopup = false
                                            onSaveImage()
                                        }
                                    )
                                }
                                if (message.msgType == "douyin") {
                                    PopActionItem(
                                        icon = Icons.Default.Download,
                                        label = "下载",
                                        onClick = {
                                            showActionPopup = false
                                            onSaveMedia()
                                        }
                                    )
                                }
                                PopActionItem(
                                    icon = if (message.isEssence) Icons.Default.Star else Icons.Default.StarBorder,
                                    label = if (message.isEssence) "取消精华" else "精华",
                                    onClick = {
                                        showActionPopup = false
                                        onToggleEssence()
                                    }
                                )
                                if (isMine) {
                                    PopActionItem(
                                        icon = Icons.AutoMirrored.Filled.Undo,
                                        label = "撤回",
                                        onClick = {
                                            showActionPopup = false
                                            onRecall()
                                        }
                                    )
                                }
                            }
                        }
                        // 气泡底部指示小三角
                        Canvas(
                            modifier = Modifier
                                .padding(horizontal = 24.dp)
                                .size(width = 14.dp, height = 7.dp)
                        ) {
                            val triangle = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width / 2f, size.height)
                                close()
                            }
                            drawPath(path = triangle, color = Color(0xFF333538))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DouyinCardBubble(
    meta: DouyinMeta,
    note: String?,
    isMine: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 1.dp,
        modifier = Modifier
            .width(256.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(Color(0xFF1F2623))
            ) {
                if (meta.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(meta.coverUrl)
                            .addHeader("User-Agent", COVER_UA)
                            .addHeader("Referer", "https://www.douyin.com/")
                            .crossfade(true)
                            .build(),
                        contentDescription = meta.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (meta.isGallery) Icons.Default.Collections else Icons.Default.PlayArrow,
                            contentDescription = "播放",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    val badge = if (meta.isGallery) {
                        "图文 · ${meta.images.size}张"
                    } else if (meta.durationMs > 0) {
                        formatDuration(meta.durationMs)
                    } else {
                        "视频"
                    }
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = meta.title.ifBlank { "抖音分享作品" },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (meta.authorAvatar.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(meta.authorAvatar)
                                .addHeader("User-Agent", COVER_UA)
                                .addHeader("Referer", "https://www.douyin.com/")
                                .crossfade(true)
                                .build(),
                            contentDescription = meta.author,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = "@${meta.author}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!note.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isMine) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "留言：$note",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MusicCardBubble(
    meta: DouyinMeta,
    note: String?,
    isMine: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val durText = remember(meta.durationMs) {
        if (meta.durationMs <= 0L) "" else {
            val s = meta.durationMs / 1000L
            "%d:%02d".format(s / 60L, s % 60L)
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF172721),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        modifier = Modifier
            .widthIn(min = 240.dp, max = 290.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF233A31)),
                    contentAlignment = Alignment.Center
                ) {
                    if (meta.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(meta.coverUrl)
                                .addHeader("Referer", "https://music.163.com/")
                                .crossfade(true)
                                .build(),
                            contentDescription = meta.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = "播放音乐",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.title.ifBlank { "未知歌曲" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    val sub = buildString {
                        append(meta.author.ifBlank { "未知歌手" })
                        val alb = meta.album.ifBlank { meta.publishTime }
                        if (alb.isNotBlank()) append(" · $alb")
                    }
                    Text(
                        text = sub,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF8CC4A8).copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "网易云音乐",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF9AD4B7),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        if (meta.isTrial) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFFB74D).copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = "试听片段",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFFFCC80),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        } else if (meta.bitrate >= 320000) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "320K",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (durText.isNotBlank()) {
                            Text(
                                text = durText,
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.52f)
                            )
                        }
                    }
                }
            }
            if (!note.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isMine) {
                        Color(0xFF2B493E)
                    } else {
                        Color.White.copy(alpha = 0.08f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "留言：$note",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
