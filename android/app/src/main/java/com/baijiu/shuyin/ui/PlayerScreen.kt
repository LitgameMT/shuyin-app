package com.baijiu.shuyin.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.baijiu.shuyin.data.SupabaseRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFAULT_MOBILE_UA =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

@Composable
fun PlayerScreen(
    initialMeta: DouyinMeta,
    repo: SupabaseRepository,
    onBack: () -> Unit
) {
    var meta by remember(initialMeta) { mutableStateOf(initialMeta) }
    var showComments by remember { mutableStateOf(false) }

    if (meta.isGallery) {
        GalleryPlayerScreen(
            meta = meta,
            repo = repo,
            onOpenComments = { showComments = true },
            onBack = onBack
        )
    } else {
        VideoPlayerScreen(
            meta = meta,
            repo = repo,
            onMetaRefreshed = { meta = it },
            onOpenComments = { showComments = true },
            onBack = onBack
        )
    }

    if (showComments) {
        CommentsBottomSheet(
            meta = meta,
            repo = repo,
            onDismiss = { showComments = false }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerScreen(
    meta: DouyinMeta,
    repo: SupabaseRepository,
    onMetaRefreshed: (DouyinMeta) -> Unit,
    onOpenComments: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(meta.durationMs.coerceAtLeast(1L)) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var speedIndex by remember { mutableStateOf(1) } // 默认 1.0x
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasTriedRefresh by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }

    // 退出页面时恢复竖屏
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val exoPlayer = remember(meta.playUrl) {
        val headers = meta.playHeaders.ifEmpty {
            mapOf(
                "User-Agent" to DEFAULT_MOBILE_UA,
                "Referer" to "https://www.iesdouyin.com/"
            )
        }
        val dataSourceFactory = OkHttpDataSource.Factory(repo.httpClient)
            .setDefaultRequestProperties(headers)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
                if (meta.playUrl.isNotBlank()) {
                    setMediaItem(MediaItem.fromUri(meta.playUrl))
                    prepare()
                }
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
                // 历史视频直链过期时，静默刷新一次云端直链
                if (!hasTriedRefresh && (meta.awemeId.isNotBlank() || meta.rawUrl.isNotBlank())) {
                    hasTriedRefresh = true
                    isBuffering = true
                    scope.launch {
                        val refreshed = repo.parseDouyin(
                            urlOrText = meta.rawUrl,
                            awemeId = meta.awemeId
                        )
                        refreshed.onSuccess { newMeta ->
                            onMetaRefreshed(newMeta)
                        }.onFailure { err ->
                            isBuffering = false
                            errorMessage = err.message ?: "视频加载失败，请点击重试"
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

    // 定时同步播放进度
    LaunchedEffect(exoPlayer) {
        while (true) {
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

    // 控制层自动隐藏
    LaunchedEffect(showControls, isPlaying) {
        if (showControls && isPlaying) {
            delay(3500)
            showControls = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(exoPlayer) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = {
                        if (exoPlayer.isPlaying) {
                            exoPlayer.pause()
                        } else {
                            exoPlayer.play()
                        }
                        showControls = true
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
            update = { view ->
                view.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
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

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 顶部返回与横竖屏切换
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "@${meta.author}",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = meta.title,
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // 评论区按钮
                    IconButton(onClick = onOpenComments) {
                        Icon(
                            Icons.Default.ChatBubbleOutline,
                            contentDescription = "查看评论",
                            tint = Color.White
                        )
                    }
                    // 倍速切换
                    TextButton(
                        onClick = {
                            speedIndex = (speedIndex + 1) % speeds.size
                            exoPlayer.playbackParameters = PlaybackParameters(speeds[speedIndex])
                        }
                    ) {
                        Text(
                            text = "${speeds[speedIndex]}x",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    // 横竖屏切换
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
                            contentDescription = "旋转屏幕",
                            tint = Color.White
                        )
                    }
                }

                // 居中播放/暂停图标（暂停时常显）
                if (!isPlaying && !isBuffering && errorMessage == null) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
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

                // 底部进度条与暂停键
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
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
                            text = formatDuration(currentPosition),
                            color = Color.White,
                            fontSize = 12.sp
                        )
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
                                activeTrackColor = Color(0xFF79C2A6),
                                inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        )
                        Text(
                            text = formatDuration(duration),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun GalleryPlayerScreen(
    meta: DouyinMeta,
    repo: SupabaseRepository,
    onOpenComments: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { meta.images.size.coerceAtLeast(1) })
    var isMuted by remember { mutableStateOf(false) }

    // 图文作品 BGM 播放器
    val bgmPlayer = remember(meta.musicUrl) {
        if (meta.musicUrl.isBlank()) {
            null
        } else {
            val headers = meta.playHeaders.ifEmpty {
                mapOf("User-Agent" to DEFAULT_MOBILE_UA)
            }
            val dataSourceFactory = OkHttpDataSource.Factory(repo.httpClient)
                .setDefaultRequestProperties(headers)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    playWhenReady = true
                    setMediaItem(MediaItem.fromUri(meta.musicUrl))
                    prepare()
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
                    .crossfade(true)
                    .build(),
                contentDescription = "图集第 ${page + 1} 张",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 顶部返回 + 页码 + 音乐静音开关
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
                Text(
                    text = "${pagerState.currentPage + 1} / ${meta.images.size}",
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenComments) {
                    Icon(
                        Icons.Default.ChatBubbleOutline,
                        contentDescription = "查看评论",
                        tint = Color.White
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
                }
            }
        }

        // 底部标题与作者
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "@${meta.author}",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = meta.title,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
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
                .fillMaxHeight(0.68f)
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
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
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
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无评论", color = Color(0xFF5A6660), fontSize = 14.sp)
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(comments, key = { it.cid.ifBlank { it.text + it.nickname } }) { c ->
                            Column(modifier = Modifier.fillMaxWidth()) {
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
