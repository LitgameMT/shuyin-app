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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import com.baijiu.shuyin.data.PlayerPlaylist
import com.baijiu.shuyin.data.SupabaseRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_MOBILE_UA =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

@Composable
fun PlayerScreen(
    playlist: PlayerPlaylist,
    repo: SupabaseRepository,
    onBack: () -> Unit
) {
    val items = remember(playlist) {
        mutableStateListOf<DouyinMeta>().apply { addAll(playlist.items) }
    }
    if (items.isEmpty()) return

    val safeInit = playlist.initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInit) { items.size }
    var commentsTarget by remember { mutableStateOf<DouyinMeta?>(null) }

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
            val currentMeta = items[page]
            val isActive = pagerState.settledPage == page
            val indexBadge = if (items.size > 1) "${page + 1} / ${items.size}" else ""

            if (currentMeta.isGallery) {
                GalleryPlayerPage(
                    meta = currentMeta,
                    isActive = isActive,
                    indexBadge = indexBadge,
                    repo = repo,
                    onOpenComments = { commentsTarget = currentMeta },
                    onBack = onBack
                )
            } else {
                VideoPlayerPage(
                    meta = currentMeta,
                    isActive = isActive,
                    indexBadge = indexBadge,
                    repo = repo,
                    onMetaRefreshed = { refreshed -> items[page] = refreshed },
                    onOpenComments = { commentsTarget = currentMeta },
                    onBack = onBack
                )
            }
        }

        if (commentsTarget != null) {
            CommentsBottomSheet(
                meta = commentsTarget!!,
                repo = repo,
                onDismiss = { commentsTarget = null }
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
                    .addHeader("Referer", "https://www.douyin.com/")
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
    indexBadge: String,
    repo: SupabaseRepository,
    onMetaRefreshed: (DouyinMeta) -> Unit,
    onOpenComments: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var showOverlay by remember { mutableStateOf(true) }
    var expandDesc by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(isActive) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(meta.durationMs.coerceAtLeast(1L)) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var speedIndex by remember { mutableIntStateOf(1) }
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasTriedRefresh by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }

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
        val dataSourceFactory = OkHttpDataSource.Factory(repo.httpClient)
            .setDefaultRequestProperties(headers)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = isActive
                if (meta.playUrl.isNotBlank()) {
                    setMediaItem(MediaItem.fromUri(meta.playUrl))
                    prepare()
                }
            }
    }

    // 上下滑动切换时，仅当前页播放，非当前页立即暂停防止串音
    LaunchedEffect(isActive, exoPlayer) {
        if (isActive) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    errorMessage = null
                    if (exoPlayer.duration > 0) duration = exoPlayer.duration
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(exoPlayer) {
                detectTapGestures(
                    onTap = { showOverlay = !showOverlay },
                    onDoubleTap = {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    }
                )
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

        if (!isPlaying && !isBuffering && errorMessage == null) {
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

        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 顶部返回 + 频道视频序号 + 刷新直链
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
                    IconButton(
                        onClick = {
                            isBuffering = true
                            scope.launch {
                                repo.parseDouyin(urlOrText = meta.rawUrl, awemeId = meta.awemeId)
                                    .onSuccess {
                                        onMetaRefreshed(it)
                                        Toast.makeText(context, "已刷新最新直链与统计", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure {
                                        isBuffering = false
                                        Toast.makeText(context, it.message ?: "刷新失败", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新直链", tint = Color.White)
                    }
                }

                // 底部渐变 + B 站风格排布
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Black.copy(alpha = 0.84f)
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
                                DouyinAvatar(
                                    url = meta.authorAvatar,
                                    name = meta.author,
                                    size = 40.dp
                                )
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
                            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                                label = if (meta.shareCount > 0) formatCount(meta.shareCount) else "复制",
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("douyin_url", meta.rawUrl))
                                    Toast.makeText(context, "已复制原视频链接", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }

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
                            .height(26.dp)
                            .padding(horizontal = 10.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "播放/暂停",
                                tint = Color.White
                            )
                        }
                        Text(
                            text = "${formatDuration(currentPosition)} / ${formatDuration(duration)}",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                speedIndex = (speedIndex + 1) % speeds.size
                                exoPlayer.playbackParameters = PlaybackParameters(speeds[speedIndex])
                            }
                        ) {
                            Text(
                                text = "${speeds[speedIndex]}x",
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
                            }
                        ) {
                            Icon(
                                Icons.Default.ScreenRotation,
                                contentDescription = "旋转全屏",
                                tint = Color.White
                            )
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
    indexBadge: String,
    repo: SupabaseRepository,
    onOpenComments: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { meta.images.size.coerceAtLeast(1) })
    var isMuted by remember { mutableStateOf(false) }
    var expandDesc by remember { mutableStateOf(false) }

    val bgmPlayer = remember(meta.musicUrl) {
        if (meta.musicUrl.isBlank()) {
            null
        } else {
            val headers = meta.playHeaders.ifEmpty { mapOf("User-Agent" to DEFAULT_MOBILE_UA) }
            val dataSourceFactory = OkHttpDataSource.Factory(repo.httpClient)
                .setDefaultRequestProperties(headers)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    playWhenReady = isActive
                    setMediaItem(MediaItem.fromUri(meta.musicUrl))
                    prepare()
                }
        }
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

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))
                )
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 10.dp, bottom = 14.dp, top = 20.dp),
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
    var comments by remember { mutableStateOf<List<DouyinComment>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(meta.awemeId, meta.rawUrl) {
        isLoading = true
        errMsg = null
        repo.fetchDouyinComments(urlOrText = meta.rawUrl, awemeId = meta.awemeId)
            .onSuccess { comments = it }
            .onFailure { errMsg = it.message ?: "加载评论失败" }
        isLoading = false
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
            Text(
                text = "精选评论" + if (!isLoading && errMsg == null) " (${comments.size})" else "",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1B1F1D),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
            )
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
