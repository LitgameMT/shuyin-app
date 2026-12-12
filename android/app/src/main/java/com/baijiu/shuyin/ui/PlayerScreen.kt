package com.baijiu.shuyin.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.baijiu.shuyin.data.DouyinComment
import com.baijiu.shuyin.data.DouyinMeta
import com.baijiu.shuyin.data.PlayerEntry
import com.baijiu.shuyin.data.PlayerPlaylist
import com.baijiu.shuyin.data.ReplyMeta
import com.baijiu.shuyin.data.ShuyinCacheManager
import com.baijiu.shuyin.data.SupabaseRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

private const val DEFAULT_MOBILE_UA =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

@Composable
fun PlayerScreen(
    playlist: PlayerPlaylist,
    repo: SupabaseRepository,
    onBack: () -> Unit
) {
    val entries = remember(playlist) {
        mutableStateListOf<PlayerEntry>().apply {
            playlist.entries.forEach { e ->
                val cachedMeta = repo.getCachedVideoMeta(e.meta.rawUrl, e.meta.awemeId)
                add(if (cachedMeta != null) e.copy(meta = cachedMeta) else e)
            }
        }
    }
    if (entries.isEmpty()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeInit = playlist.initialIndex.coerceIn(0, entries.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInit) { entries.size }

    // 播放器全局偏好开关（后台播放默认关闭）
    var clearMode by remember { mutableStateOf(false) }
    var autoPlayNext by remember { mutableStateOf(false) }
    var backgroundPlay by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    var commentsTarget by remember { mutableStateOf<DouyinMeta?>(null) }
    var menuTargetPage by remember { mutableStateOf<Int?>(null) }
    var replyTargetEntry by remember { mutableStateOf<PlayerEntry?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val entry = entries[page]
            val currentMeta = entry.meta
            val isActive = pagerState.settledPage == page
            val indexBadge = if (entries.size > 1) "${page + 1} / ${entries.size}" else ""

            if (currentMeta.isGallery) {
                GalleryPlayerPage(
                    meta = currentMeta,
                    isActive = isActive,
                    backgroundPlay = backgroundPlay,
                    indexBadge = indexBadge,
                    canReply = playlist.roomId != null && entry.replyMeta != null,
                    repo = repo,
                    onOpenComments = { commentsTarget = currentMeta },
                    onOpenReply = { replyTargetEntry = entry },
                    onBack = onBack
                )
            } else {
                VideoPlayerPage(
                    meta = currentMeta,
                    isActive = isActive,
                    clearMode = clearMode,
                    autoPlayNext = autoPlayNext,
                    backgroundPlay = backgroundPlay,
                    playbackSpeed = playbackSpeed,
                    indexBadge = indexBadge,
                    canReply = playlist.roomId != null && entry.replyMeta != null,
                    repo = repo,
                    onSetClearMode = { clearMode = it },
                    onSetSpeed = { playbackSpeed = it },
                    onOpenMenu = { menuTargetPage = page },
                    onAutoAdvance = {
                        if (page + 1 < entries.size) {
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        }
                    },
                    onMetaRefreshed = { refreshed ->
                        entries[page] = entries[page].copy(meta = refreshed)
                    },
                    onOpenComments = { commentsTarget = currentMeta },
                    onOpenReply = { replyTargetEntry = entry },
                    onBack = onBack
                )
            }
        }

        // 长按上半屏弹出的深色菜单抽屉（参考图二、图三）
        if (menuTargetPage != null) {
            val targetIdx = menuTargetPage!!
            val targetMeta = entries.getOrNull(targetIdx)?.meta
            if (targetMeta != null) {
                PlayerMenuBottomSheet(
                    currentSpeed = playbackSpeed,
                    clearMode = clearMode,
                    autoPlayNext = autoPlayNext,
                    backgroundPlay = backgroundPlay,
                    isGallery = targetMeta.isGallery,
                    onSelectSpeed = { playbackSpeed = it },
                    onToggleClearMode = {
                        clearMode = it
                        menuTargetPage = null
                    },
                    onToggleAutoPlayNext = { autoPlayNext = it },
                    onToggleBackgroundPlay = { backgroundPlay = it },
                    onSaveMedia = {
                        menuTargetPage = null
                        Toast.makeText(context, "开始下载保存到相册...", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            repo.downloadDouyinMediaToGallery(context, targetMeta)
                                .onSuccess { res ->
                                    if (res.refreshedMeta != null) {
                                        entries[targetIdx] = entries[targetIdx].copy(meta = res.refreshedMeta)
                                    }
                                    Toast.makeText(context, res.summary, Toast.LENGTH_LONG).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "下载失败", Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    onRefreshUrl = {
                        menuTargetPage = null
                        scope.launch {
                            repo.parseDouyin(urlOrText = targetMeta.rawUrl, awemeId = targetMeta.awemeId)
                                .onSuccess { refreshed ->
                                    entries[targetIdx] = entries[targetIdx].copy(meta = refreshed)
                                    Toast.makeText(context, "已刷新最新直链与数据", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "刷新失败", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    onCopyLink = {
                        val direct = targetMeta.directMediaUrl()
                        if (direct.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("video_direct_url", direct))
                            Toast.makeText(context, "已复制视频直链", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "暂无可用直链，请先点击刷新直链", Toast.LENGTH_SHORT).show()
                        }
                        menuTargetPage = null
                    },
                    onDismiss = { menuTargetPage = null }
                )
            }
        }

        // 评论区抽屉
        if (commentsTarget != null) {
            CommentsBottomSheet(
                meta = commentsTarget!!,
                repo = repo,
                onDismiss = { commentsTarget = null }
            )
        }

        // 视频底部直接锐评输入弹窗（参考图六）
        if (replyTargetEntry != null && playlist.roomId != null) {
            val targetReply = replyTargetEntry!!.replyMeta
            QuickReplyInputDialog(
                replyMeta = targetReply,
                onSend = { text ->
                    val roomId = playlist.roomId
                    replyTargetEntry = null
                    scope.launch {
                        repo.sendTextMessage(roomId, text, replyTo = targetReply)
                            .onSuccess { msg ->
                                repo.appendCachedMessage(roomId, msg)
                                Toast.makeText(context, "锐评已发送到频道", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure {
                                Toast.makeText(context, it.message ?: "发送失败", Toast.LENGTH_SHORT).show()
                            }
                    }
                },
                onDismiss = { replyTargetEntry = null }
            )
        }
    }
}

@Composable
private fun DouyinAvatar(
    url: String,
    name: String,
    size: Dp
) {
    val context = LocalContext.current
    val referer = if (url.contains("hdslb.com")) "https://www.bilibili.com/" else "https://www.douyin.com/"
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF2D5A4C))
    ) {
        Text(
            text = name.take(1).ifBlank { "鼠" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.4f).sp
        )
        if (url.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(url)
                    .addHeader("User-Agent", DEFAULT_MOBILE_UA)
                    .addHeader("Referer", referer)
                    .crossfade(true)
                    .build(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerPage(
    meta: DouyinMeta,
    isActive: Boolean,
    clearMode: Boolean,
    autoPlayNext: Boolean,
    backgroundPlay: Boolean,
    playbackSpeed: Float,
    indexBadge: String,
    canReply: Boolean,
    repo: SupabaseRepository,
    onSetClearMode: (Boolean) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onOpenMenu: () -> Unit,
    onAutoAdvance: () -> Unit,
    onMetaRefreshed: (DouyinMeta) -> Unit,
    onOpenComments: () -> Unit,
    onOpenReply: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var showOverlay by remember { mutableStateOf(true) }
    var expandDesc by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(isActive) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(meta.durationMs.coerceAtLeast(1L)) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasTriedRefresh by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }

    // 长按下半屏临时 2x 倍速 + 下滑锁定状态（参考图一）
    var isHolding2x by remember { mutableStateOf(false) }
    var willLock2x by remember { mutableStateOf(false) }

    val speedCycle = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val exoPlayer = remember(meta.playUrl) {
        val headers = meta.playHeaders.ifEmpty {
            mapOf(
                "User-Agent" to DEFAULT_MOBILE_UA,
                "Referer" to "https://www.douyin.com/"
            )
        }
        val dataSourceFactory = ShuyinCacheManager.createCachedDataSourceFactory(
            context = context,
            httpClient = repo.httpClient,
            headers = headers
        )

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                repeatMode = if (autoPlayNext) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                playWhenReady = isActive
                if (meta.playUrl.isNotBlank()) {
                    val mediaItem = MediaItem.Builder()
                        .setUri(meta.playUrl)
                        .setCustomCacheKey(ShuyinCacheManager.stableVideoCacheKey(meta))
                        .build()
                    setMediaItem(mediaItem)
                    prepare()
                }
            }
    }

    // 播放时若本地无评论缓存，后台静默预加载评论，点评论区直接秒出
    LaunchedEffect(isActive, meta.awemeId, meta.rawUrl) {
        if (isActive && repo.getCachedDouyinComments(meta.rawUrl, meta.awemeId) == null) {
            runCatching { repo.fetchDouyinComments(urlOrText = meta.rawUrl, awemeId = meta.awemeId) }
        }
    }

    // 同步自动连播模式
    LaunchedEffect(autoPlayNext, exoPlayer) {
        exoPlayer.repeatMode = if (autoPlayNext) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
    }

    // 同步倍速（长按临时 2x 优先）
    LaunchedEffect(playbackSpeed, isHolding2x, exoPlayer) {
        val effective = if (isHolding2x) 2.0f else playbackSpeed
        exoPlayer.playbackParameters = PlaybackParameters(effective)
    }

    // 后台播放生命周期控制（默认关闭：切后台自动暂停）
    DisposableEffect(lifecycleOwner, exoPlayer, backgroundPlay, isActive) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !backgroundPlay) {
                exoPlayer.pause()
            } else if (event == Lifecycle.Event.ON_START && isActive && !backgroundPlay) {
                // 回到前台保持原暂停/播放状态不强行打扰，或若原本在播可由用户点击恢复
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isActive, exoPlayer) {
        if (isActive) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }

    DisposableEffect(exoPlayer, autoPlayNext) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                    if (exoPlayer.duration > 0) duration = exoPlayer.duration
                } else if (playbackState == Player.STATE_ENDED && autoPlayNext && isActive) {
                    onAutoAdvance()
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!hasTriedRefresh && (meta.awemeId.isNotBlank() || meta.rawUrl.isNotBlank())) {
                    hasTriedRefresh = true
                    isBuffering = true
                    scope.launch {
                        repo.parseDouyin(urlOrText = meta.rawUrl, awemeId = meta.awemeId)
                            .onSuccess { onMetaRefreshed(it) }
                            .onFailure {
                                isBuffering = false
                                errorMessage = it.message ?: "视频加载失败，请点击重试"
                            }
                    }
                } else {
                    isBuffering = false
                    errorMessage = "视频播放失败(${error.errorCodeName})，可尝试刷新直链"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isActive) {
        while (isActive) {
            if (!isDraggingSlider) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it > 0 } ?: duration
                currentPosition = pos
                duration = dur
                sliderPosition = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            }
            delay(300)
        }
    }

    var lastTapTime by remember { mutableLongStateOf(0L) }
    val lockSlideThresholdPx = with(density) { 56.dp.toPx() }
    val moveSlopPx = with(density) { 18.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 统一手势层：双指外滑清屏/内滑退出、上半屏长按菜单、下半屏长按2倍速+下滑锁定、单击/双击
            .pointerInput(exoPlayer, clearMode) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    val downPos = firstDown.position
                    val isBottomHalf = downPos.y >= size.height * 0.5f

                    var longPressTriggered = false
                    var multiTouchZoom = 1f
                    var isMultiTouch = false
                    var movedTooMuch = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }

                        // 双指外张进入清屏 / 双指内捏退出清屏
                        if (pressed.size >= 2) {
                            isMultiTouch = true
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                multiTouchZoom *= zoom
                                event.changes.forEach { it.consume() }
                                if (!clearMode && multiTouchZoom > 1.16f) {
                                    onSetClearMode(true)
                                    Toast.makeText(context, "已进入清屏播放（双指内滑退出）", Toast.LENGTH_SHORT).show()
                                    break
                                } else if (clearMode && multiTouchZoom < 0.85f) {
                                    onSetClearMode(false)
                                    Toast.makeText(context, "已退出清屏播放", Toast.LENGTH_SHORT).show()
                                    break
                                }
                            }
                            continue
                        }

                        if (pressed.isEmpty()) {
                            // 手指全部抬起
                            if (longPressTriggered && isHolding2x) {
                                if (willLock2x) {
                                    onSetSpeed(2.0f)
                                    Toast.makeText(context, "已锁定 2 倍速", Toast.LENGTH_SHORT).show()
                                }
                                isHolding2x = false
                                willLock2x = false
                            } else if (!isMultiTouch && !longPressTriggered && !movedTooMuch) {
                                // 单击 / 双击判断
                                val now = System.currentTimeMillis()
                                if (now - lastTapTime < 280L) {
                                    lastTapTime = 0L
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                } else {
                                    lastTapTime = now
                                    if (!clearMode) showOverlay = !showOverlay
                                }
                            }
                            break
                        }

                        val cur = pressed.first()
                        val dx = cur.position.x - downPos.x
                        val dy = cur.position.y - downPos.y
                        val dist = hypot(dx, dy)

                        if (!longPressTriggered) {
                            if (dist > moveSlopPx) {
                                // 提前发生明显滑动，放行给 VerticalPager 上下切视频
                                movedTooMuch = true
                                break
                            }
                            if (System.currentTimeMillis() - downTime >= 320L) {
                                longPressTriggered = true
                                if (isBottomHalf) {
                                    isHolding2x = true
                                    willLock2x = false
                                    cur.consume()
                                } else {
                                    // 长按上半屏弹出深色菜单
                                    cur.consume()
                                    onOpenMenu()
                                    break
                                }
                            }
                        } else if (isHolding2x) {
                            // 下半屏长按中：向下滑超过阈值锁定 2 倍速
                            cur.consume()
                            willLock2x = dy > lockSlideThresholdPx
                        }
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = { view -> view.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
        }

        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(errorMessage ?: "", color = Color.White, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = {
                        errorMessage = null
                        isBuffering = true
                        scope.launch {
                            repo.parseDouyin(urlOrText = meta.rawUrl, awemeId = meta.awemeId)
                                .onSuccess { onMetaRefreshed(it) }
                                .onFailure {
                                    isBuffering = false
                                    errorMessage = it.message ?: "刷新失败"
                                }
                        }
                    }
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                    Text(" 重新解析播放", color = Color.White)
                }
            }
        }

        if (!isPlaying && !isBuffering && errorMessage == null && !isHolding2x) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.48f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(64.dp)
            ) {
                IconButton(onClick = { exoPlayer.play() }) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "播放",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }

        // ====== 模式 A：长按下半屏 2 倍速提示条（参考图一） ======
        if (isHolding2x) {
            Surface(
                color = Color.Black.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 18.dp)
                ) {
                    Icon(
                        Icons.Default.KeyboardDoubleArrowDown,
                        contentDescription = null,
                        tint = if (willLock2x) Color(0xFF79C2A6) else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (willLock2x) "松手锁定 2 倍速" else "2 倍速播放中 · 下滑松手锁定 2 倍速",
                        color = if (willLock2x) Color(0xFF79C2A6) else Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        // ====== 模式 B：清屏播放界面（严格参考图四） ======
        else if (clearMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                // 横屏全屏观看小胶囊
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier.clickable {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            }
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.ScreenRotation,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isLandscape) "恢复竖屏" else "全屏观看",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // 贴底细进度条
                Slider(
                    value = sliderPosition,
                    onValueChange = {
                        isDraggingSlider = true
                        sliderPosition = it
                        currentPosition = (it * duration).toLong()
                    },
                    onValueChangeFinished = {
                        exoPlayer.seekTo((sliderPosition * duration).toLong())
                        isDraggingSlider = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                        .padding(horizontal = 8.dp)
                )

                // 图四风格清屏底栏：退出清屏 × | 后退5秒 | 暂停/播放 | 前进5秒 | 倍速
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.86f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .size(44.dp)
                            .clickable { onSetClearMode(false) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Close, contentDescription = "退出清屏", tint = Color.White)
                        }
                    }
                    IconButton(onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 5000).coerceAtLeast(0)) }) {
                        Icon(
                            Icons.Default.Replay5,
                            contentDescription = "后退5秒",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "播放/暂停",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = { exoPlayer.seekTo((exoPlayer.currentPosition + 5000).coerceAtMost(duration)) }) {
                        Icon(
                            Icons.Default.Forward5,
                            contentDescription = "前进5秒",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .height(44.dp)
                            .clickable {
                                val nextIdx = (speedCycle.indexOf(playbackSpeed).let { if (it == -1) 1 else it } + 1) % speedCycle.size
                                onSetSpeed(speedCycle[nextIdx])
                            }
                            .padding(horizontal = 14.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${playbackSpeed}x",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        // ====== 模式 C：正常 B 站沉浸播放界面 + 底部锐评输入条（参考图五） ======
        else {
            AnimatedVisibility(
                visible = showOverlay,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 顶部返回 + 视频序号 + 菜单按钮
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))
                            )
                            .statusBarsPadding()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                tint = Color.White
                            )
                        }
                        if (indexBadge.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.45f)
                            ) {
                                Text(
                                    text = "上下滑切换 · $indexBadge",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(onClick = onOpenMenu) {
                            Icon(Icons.Default.MoreVert, contentDescription = "播放菜单", tint = Color.White)
                        }
                    }

                    // 底部渐变区
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Black.copy(alpha = 0.88f)
                                    )
                                )
                            )
                            .navigationBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 10.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            // 左下：作者圆形头像 + 昵称 + 发布时间 + 可展开简介
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    DouyinAvatar(url = meta.authorAvatar, name = meta.author, size = 40.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = meta.author.ifBlank { "未知作者" },
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (meta.publishTime.isNotBlank()) {
                                            Text(
                                                text = meta.publishTime.take(10),
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandDesc = !expandDesc }
                                ) {
                                    Text(
                                        text = meta.title.ifBlank { "无标题作品" },
                                        color = Color.White.copy(alpha = 0.94f),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        maxLines = if (expandDesc) 12 else 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (meta.title.length > 34) {
                                        Text(
                                            text = if (expandDesc) "收起 ∧" else "展开完整简介 ∨",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(top = 3.dp)
                                        )
                                    }
                                }
                            }

                            // 右侧竖排统计与评论交互列
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(15.dp),
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                BiliActionIcon(
                                    icon = Icons.Default.ThumbUp,
                                    label = formatCount(meta.diggCount),
                                    onClick = {
                                        Toast.makeText(context, "原视频点赞：${meta.diggCount}", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                BiliActionIcon(
                                    icon = Icons.Default.ChatBubble,
                                    label = if (meta.commentCount > 0) formatCount(meta.commentCount) else "评论",
                                    onClick = onOpenComments
                                )
                                BiliActionIcon(
                                    icon = Icons.Default.Star,
                                    label = formatCount(meta.collectCount),
                                    onClick = {
                                        Toast.makeText(context, "原视频收藏：${meta.collectCount}", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                BiliActionIcon(
                                    icon = Icons.Default.Share,
                                    label = if (meta.shareCount > 0) formatCount(meta.shareCount) else "直链",
                                    onClick = {
                                        val direct = meta.directMediaUrl()
                                        if (direct.isNotBlank()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("video_direct_url", direct))
                                            Toast.makeText(context, "已复制视频直链", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "暂无可用直链，请先在菜单刷新直链", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        }

                        // 细进度条
                        Slider(
                            value = sliderPosition,
                            onValueChange = {
                                isDraggingSlider = true
                                sliderPosition = it
                                currentPosition = (it * duration).toLong()
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo((sliderPosition * duration).toLong())
                                isDraggingSlider = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .padding(horizontal = 10.dp)
                        )

                        // 最底行：左「在此处对视频锐评」输入框（参考图五），右倍速 + 旋转
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canReply) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable(onClick = onOpenReply)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = "在此处对视频锐评",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "${formatDuration(currentPosition)} / ${formatDuration(duration)}",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    val nextIdx = (speedCycle.indexOf(playbackSpeed).let { if (it == -1) 1 else it } + 1) % speedCycle.size
                                    onSetSpeed(speedCycle[nextIdx])
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(
                                onClick = {
                                    isLandscape = !isLandscape
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Default.ScreenRotation,
                                    contentDescription = "旋转全屏",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerMenuBottomSheet(
    currentSpeed: Float,
    clearMode: Boolean,
    autoPlayNext: Boolean,
    backgroundPlay: Boolean,
    isGallery: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onToggleClearMode: (Boolean) -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onToggleBackgroundPlay: (Boolean) -> Unit,
    onSaveMedia: () -> Unit,
    onRefreshUrl: () -> Unit,
    onCopyLink: () -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1D1B),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 倍速选择排（参考图二）
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("倍速", fontSize = 14.sp, color = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        speeds.forEach { spd ->
                            val selected = currentSpeed == spd
                            Text(
                                text = "${spd}",
                                color = if (selected) Color(0xFF79C2A6) else Color.White.copy(alpha = 0.65f),
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSelectSpeed(spd) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // 开关组（参考图二、图三：清屏播放、自动连播、后台播放）
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.06f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    MenuSwitchRow(
                        icon = Icons.Default.Fullscreen,
                        title = "清屏播放",
                        subtitle = "也可双指外滑开启 / 双指内滑退出",
                        checked = clearMode,
                        onCheckedChange = onToggleClearMode
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    MenuSwitchRow(
                        icon = Icons.Default.PlaylistPlay,
                        title = "自动连播",
                        subtitle = "当前视频播完自动切到频道下一条",
                        checked = autoPlayNext,
                        onCheckedChange = onToggleAutoPlayNext
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    MenuSwitchRow(
                        icon = Icons.Default.Headphones,
                        title = "后台播放",
                        subtitle = "默认关闭；开启后切后台继续播放音频",
                        checked = backgroundPlay,
                        onCheckedChange = onToggleBackgroundPlay
                    )
                }
            }

            // 快捷动作
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF2D5A4C),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onSaveMedia)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isGallery) "保存图集" else "下载视频", fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onRefreshUrl)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("刷新直链", fontSize = 12.5.sp, color = Color.White)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onCopyLink)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制直链", fontSize = 12.5.sp, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = Color.White.copy(alpha = 0.55f))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF2D5A4C)
            )
        )
    }
}

@Composable
private fun QuickReplyInputDialog(
    replyMeta: ReplyMeta?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80)
        focusRequester.requestFocus()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss)
                .imePadding()
        ) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clickable(enabled = false) {}
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (replyMeta != null) {
                        Text(
                            text = "锐评回复：${replyMeta.preview}",
                            fontSize = 11.sp,
                            color = Color(0xFF5A6660),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text("在此处对视频锐评", fontSize = 14.sp, color = Color(0xFF8A948F)) },
                            maxLines = 3,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color(0xFFF3F5F3),
                                unfocusedContainerColor = Color(0xFFF3F5F3),
                                focusedBorderColor = Color(0xFF2D5A4C),
                                unfocusedBorderColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = if (text.isNotBlank()) Color(0xFF2D5A4C) else Color(0xFFC8D0CA),
                            modifier = Modifier
                                .size(40.dp)
                                .clickable(enabled = text.isNotBlank()) { onSend(text.trim()) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "发送锐评",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BiliActionIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = 0.94f),
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun GalleryPlayerPage(
    meta: DouyinMeta,
    isActive: Boolean,
    backgroundPlay: Boolean,
    indexBadge: String,
    canReply: Boolean,
    repo: SupabaseRepository,
    onOpenComments: () -> Unit,
    onOpenReply: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { meta.images.size.coerceAtLeast(1) })
    var isMuted by remember { mutableStateOf(false) }
    var expandDesc by remember { mutableStateOf(false) }

    val bgmPlayer = remember(meta.musicUrl) {
        if (meta.musicUrl.isBlank()) {
            null
        } else {
            val headers = meta.playHeaders.ifEmpty { mapOf("User-Agent" to DEFAULT_MOBILE_UA) }
            val dataSourceFactory = ShuyinCacheManager.createCachedDataSourceFactory(
                context = context,
                httpClient = repo.httpClient,
                headers = headers
            )
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    playWhenReady = isActive
                    val mediaItem = MediaItem.Builder()
                        .setUri(meta.musicUrl)
                        .setCustomCacheKey("bgm_" + ShuyinCacheManager.stableVideoCacheKey(meta))
                        .build()
                    setMediaItem(mediaItem)
                    prepare()
                }
        }
    }

    DisposableEffect(lifecycleOwner, bgmPlayer, backgroundPlay) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !backgroundPlay) {
                bgmPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(isActive, bgmPlayer) {
        bgmPlayer?.let {
            if (isActive) {
                it.playWhenReady = true
                it.play()
            } else {
                it.playWhenReady = false
                it.pause()
            }
        }
    }

    DisposableEffect(bgmPlayer) {
        onDispose { bgmPlayer?.release() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val imgUrl = meta.images.getOrNull(page).orEmpty()
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imgUrl)
                    .addHeader("User-Agent", DEFAULT_MOBILE_UA)
                    .addHeader("Referer", "https://www.douyin.com/")
                    .crossfade(true)
                    .build(),
                contentDescription = "图集第 ${page + 1} 张",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                val txt = if (indexBadge.isNotBlank()) {
                    "图 ${pagerState.currentPage + 1}/${meta.images.size} · 作品 $indexBadge"
                } else {
                    "${pagerState.currentPage + 1} / ${meta.images.size}"
                }
                Text(
                    text = txt,
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            if (bgmPlayer != null) {
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        bgmPlayer.volume = if (isMuted) 0f else 1f
                    }
                ) {
                    Icon(
                        if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "背景音乐开关",
                        tint = Color.White
                    )
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                )
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 10.dp, bottom = 10.dp, top = 20.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                        .clickable { expandDesc = !expandDesc }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DouyinAvatar(url = meta.authorAvatar, name = meta.author, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = meta.author.ifBlank { "未知作者" },
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (meta.publishTime.isNotBlank()) {
                                Text(
                                    text = meta.publishTime.take(10),
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = meta.title.ifBlank { "图文作品" },
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 14.sp,
                        maxLines = if (expandDesc) 12 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    BiliActionIcon(Icons.Default.ThumbUp, formatCount(meta.diggCount)) {}
                    BiliActionIcon(
                        Icons.Default.ChatBubble,
                        if (meta.commentCount > 0) formatCount(meta.commentCount) else "评论",
                        onOpenComments
                    )
                    BiliActionIcon(Icons.Default.Star, formatCount(meta.collectCount)) {}
                    BiliActionIcon(Icons.Default.Download, "保存") {
                        Toast.makeText(context, "开始保存图集到相册...", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            repo.downloadDouyinMediaToGallery(context, meta)
                                .onSuccess { res ->
                                    Toast.makeText(context, res.summary, Toast.LENGTH_LONG).show()
                                }
                                .onFailure {
                                    Toast.makeText(context, it.message ?: "保存失败", Toast.LENGTH_LONG).show()
                                }
                        }
                    }
                }
            }

            if (canReply) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenReply)
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = "在此处对视频锐评",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

fun formatCount(count: Long): String {
    if (count <= 0L) return "-"
    return if (count >= 10_000L) {
        String.format("%.1f万", count / 10_000.0)
    } else {
        count.toString()
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsBottomSheet(
    meta: DouyinMeta,
    repo: SupabaseRepository,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val cachedEntry = remember(meta.awemeId, meta.rawUrl) {
        repo.getCachedDouyinComments(meta.rawUrl, meta.awemeId)
    }
    var comments by remember(meta.awemeId, meta.rawUrl) {
        mutableStateOf<List<DouyinComment>>(cachedEntry?.comments.orEmpty())
    }
    var isLoading by remember(meta.awemeId, meta.rawUrl) {
        mutableStateOf(cachedEntry == null)
    }
    var isRefreshing by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    fun loadComments(force: Boolean) {
        scope.launch {
            if (force) {
                isRefreshing = true
            } else if (comments.isEmpty()) {
                isLoading = true
            }
            errMsg = null
            repo.fetchDouyinComments(
                urlOrText = meta.rawUrl,
                awemeId = meta.awemeId,
                forceRefresh = force
            )
                .onSuccess { comments = it }
                .onFailure {
                    if (comments.isEmpty()) errMsg = it.message ?: "加载评论失败"
                }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(meta.awemeId, meta.rawUrl) {
        if (cachedEntry == null) {
            loadComments(force = false)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFFF6F7F4)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "精选评论" + if (!isLoading && errMsg == null) " (${comments.size})" else "",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1B1F1D)
                )
                IconButton(
                    enabled = !isRefreshing && !isLoading,
                    onClick = { loadComments(force = true) }
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "刷新评论",
                            tint = Color(0xFF2D5A4C)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFDCE2DC))

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                errMsg != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(errMsg ?: "", color = Color(0xFFC84B4B), fontSize = 13.sp)
                    }
                }

                comments.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无评论", color = Color(0xFF5A6660), fontSize = 14.sp)
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(comments, key = { it.cid.ifBlank { it.text + it.nickname } }) { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                DouyinAvatar(url = c.avatar, name = c.nickname, size = 32.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = c.nickname,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF2D5A4C)
                                        )
                                        Text(
                                            text = "赞 ${c.diggCount}",
                                            fontSize = 12.sp,
                                            color = Color(0xFF5A6660)
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = c.text,
                                        fontSize = 14.sp,
                                        color = Color(0xFF1B1F1D),
                                        lineHeight = 20.sp
                                    )
                                    if (c.ipLabel.isNotBlank() || c.replyTotal > 0) {
                                        Spacer(Modifier.height(4.dp))
                                        val metaLine = buildString {
                                            if (c.ipLabel.isNotBlank()) append("IP：${c.ipLabel}")
                                            if (c.replyTotal > 0) {
                                                if (isNotEmpty()) append(" · ")
                                                append("${c.replyTotal} 条回复")
                                            }
                                        }
                                        Text(
                                            text = metaLine,
                                            fontSize = 11.sp,
                                            color = Color(0xFF7A857F)
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    HorizontalDivider(color = Color(0xFFE5EAE5))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
