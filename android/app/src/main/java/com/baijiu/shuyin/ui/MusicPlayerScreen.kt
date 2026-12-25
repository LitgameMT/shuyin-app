package com.baijiu.shuyin.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.baijiu.shuyin.data.DouyinMeta
import com.baijiu.shuyin.data.LrcParser
import com.baijiu.shuyin.data.LyricLine
import com.baijiu.shuyin.data.SupabaseRepository
import com.baijiu.shuyin.player.MusicPlayMode
import com.baijiu.shuyin.player.ShuyinMusicController
import kotlinx.coroutines.launch

private val MusicBgDeep = Color(0xFF0F1915)
private val MusicBgMid = Color(0xFF1A2F26)
private val MusicAccentSage = Color(0xFF8CC4A8)

private fun formatMusicMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerScreen(
    repo: SupabaseRepository,
    onCollapse: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by ShuyinMusicController.state.collectAsState()
    val track = state.currentTrack

    BackHandler { onCollapse() }

    if (track == null) {
        LaunchedEffect(Unit) { onCollapse() }
        return
    }

    var showLyrics by remember { mutableStateOf(false) }
    var lyricsLoading by remember { mutableStateOf(false) }
    var lyricsList by remember(track.awemeId) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsLoadedFor by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragFraction by remember { mutableFloatStateOf(0f) }

    // 切换歌曲或打开歌词页时按需拉取 LRC 歌词
    LaunchedEffect(track.awemeId, showLyrics) {
        if (showLyrics && lyricsLoadedFor != track.awemeId) {
            lyricsLoading = true
            val key = track.awemeId.ifBlank { track.rawUrl }
            repo.fetchLyrics(key)
                .onSuccess { resp ->
                    lyricsList = LrcParser.parse(resp.lyrics, resp.tlyric)
                }
                .onFailure {
                    lyricsList = emptyList()
                }
            lyricsLoadedFor = track.awemeId
            lyricsLoading = false
        }
    }

    val coverScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.87f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "apple_music_cover_scale"
    )

    val duration = state.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val currentFraction = if (isDraggingSlider) {
        sliderDragFraction
    } else {
        (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
    val displayPosMs = if (isDraggingSlider) (sliderDragFraction * duration).toLong() else state.positionMs
    val remainMs = (duration - displayPosMs).coerceAtLeast(0L)

    fun copyDirectUrl() {
        val direct = track.playUrl.ifBlank { track.musicUrl }
        if (direct.isBlank()) {
            Toast.makeText(context, "暂无可用直链", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("shuyin_music_url", direct))
        Toast.makeText(context, "已复制音乐直链", Toast.LENGTH_SHORT).show()
    }

    fun downloadTrack() {
        if (isDownloading) return
        isDownloading = true
        Toast.makeText(context, "开始下载 MP3...", Toast.LENGTH_SHORT).show()
        scope.launch {
            repo.downloadDouyinMediaToGallery(context, track)
                .onSuccess { res ->
                    Toast.makeText(context, res.summary, Toast.LENGTH_LONG).show()
                }
                .onFailure {
                    Toast.makeText(context, it.message ?: "下载失败", Toast.LENGTH_LONG).show()
                }
            isDownloading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MusicBgMid, MusicBgDeep, Color(0xFF0A120F))
                )
            )
    ) {
        // 苹果风低饱和专辑氛围背景（融于鼠音森林深绿基底）
        if (track.coverUrl.isNotBlank()) {
            val bgMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier
                    .fillMaxSize()
                    .blur(72.dp)
                    .alpha(0.32f)
            } else {
                Modifier
                    .fillMaxSize()
                    .alpha(0.16f)
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(track.coverUrl)
                    .addHeader("Referer", "https://music.163.com/")
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = bgMod
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MusicBgDeep.copy(alpha = 0.55f),
                                MusicBgDeep.copy(alpha = 0.72f),
                                Color(0xFF0A120F).copy(alpha = 0.92f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            // 顶部拖拽指示条
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.28f))
            )
            Spacer(Modifier.height(8.dp))

            // 顶栏：收起 / 来源与队列位置 / 更多菜单
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = "收起播放器",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (track.isNeteaseMusic) "网易云音乐" else "鼠音音乐",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MusicAccentSage.copy(alpha = 0.9f)
                    )
                    if (state.playlist.size > 1) {
                        Text(
                            text = "${state.currentIndex + 1} / ${state.playlist.size}",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.55f)
                        )
                    }
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            Icons.Default.MoreHoriz,
                            contentDescription = "更多操作",
                            tint = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (isDownloading) "正在下载..." else "下载 MP3 到 Music/Shuyin") },
                            onClick = {
                                showMenu = false
                                downloadTrack()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("复制音乐直链") },
                            onClick = {
                                showMenu = false
                                copyDirectUrl()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.backgroundPlayEnabled) "后台播放：已开启（点击关闭）"
                                    else "后台播放：已关闭（点击开启）"
                                )
                            },
                            onClick = {
                                showMenu = false
                                val next = !state.backgroundPlayEnabled
                                ShuyinMusicController.setBackgroundPlayEnabled(next)
                                Toast.makeText(
                                    context,
                                    if (next) "已开启音乐后台播放" else "已关闭音乐后台播放（离开应用将暂停）",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("查看播放队列 (${state.playlist.size})") },
                            onClick = {
                                showMenu = false
                                showQueueSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("停止并关闭音乐") },
                            onClick = {
                                showMenu = false
                                ShuyinMusicController.stopAndClear()
                                onCollapse()
                            }
                        )
                    }
                }
            }

            // 中央主区域：大圆角封面 或 Apple Music 风格同步歌词
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "music_cover_or_lyrics"
                ) { inLyrics ->
                    if (!inLyrics) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .aspectRatio(1f)
                                .scale(coverScale)
                                .shadow(
                                    elevation = if (state.isPlaying) 28.dp else 10.dp,
                                    shape = RoundedCornerShape(24.dp),
                                    ambientColor = Color.Black,
                                    spotColor = Color.Black
                                )
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xFF21382E)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (track.coverUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(track.coverUrl)
                                        .addHeader("Referer", "https://music.163.com/")
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = MusicAccentSage.copy(alpha = 0.7f),
                                    modifier = Modifier.size(96.dp)
                                )
                            }
                        }
                    } else {
                        LyricsPane(
                            loading = lyricsLoading,
                            lines = lyricsList,
                            positionMs = state.positionMs,
                            onSeek = { ShuyinMusicController.seekTo(it) }
                        )
                    }
                }
            }

            // 试听片段显眼标注
            if (track.isTrial) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF5A3E12).copy(alpha = 0.88f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "⚠ 当前仅获取到试听片段，非完整歌曲",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFFFD992),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            // 错误提示（如 VIP / 版权受限）
            if (!state.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF5E2B2B).copy(alpha = 0.8f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = state.errorMessage!!,
                        fontSize = 12.sp,
                        color = Color(0xFFFFD8D8),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // 歌名 / 歌手 · 专辑 + 快捷下载与复制直链按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { "未知歌曲" },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    val sub = buildString {
                        append(track.author.ifBlank { "未知歌手" })
                        val alb = track.album.ifBlank { track.publishTime }
                        if (alb.isNotBlank()) append(" · $alb")
                        if (!track.isTrial && track.bitrate >= 320000) append(" · 320K")
                    }
                    Text(
                        text = sub,
                        fontSize = 15.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { copyDirectUrl() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Link,
                            contentDescription = "复制直链",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MusicAccentSage.copy(alpha = 0.22f),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { downloadTrack() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                color = MusicAccentSage,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = "下载音乐",
                                tint = MusicAccentSage,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 苹果风纤细进度条
            Slider(
                value = currentFraction,
                onValueChange = { frac ->
                    isDraggingSlider = true
                    sliderDragFraction = frac
                },
                onValueChangeFinished = {
                    val target = (sliderDragFraction * duration).toLong()
                    ShuyinMusicController.seekTo(target)
                    isDraggingSlider = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White.copy(alpha = 0.92f),
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMusicMs(displayPosMs),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
                Text(
                    text = "-${formatMusicMs(remainMs)}",
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }

            Spacer(Modifier.height(16.dp))

            // 居中主播放控制区（上一首 / 播放暂停 / 下一首）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { ShuyinMusicController.previous() },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = "上一首",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .clickable { ShuyinMusicController.togglePlayPause() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isBuffering && !state.isPlaying) {
                            CircularProgressIndicator(
                                color = MusicBgDeep,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            Icon(
                                if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                tint = MusicBgDeep,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { ShuyinMusicController.next() },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "下一首",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // 底部轻量工具栏：歌词 / 后台播放开关 / 循环模式 / 队列
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(
                        Icons.Default.Lyrics,
                        contentDescription = "歌词",
                        tint = if (showLyrics) MusicAccentSage else Color.White.copy(alpha = 0.62f),
                        modifier = Modifier.size(23.dp)
                    )
                }

                // 后台播放一键切换胶囊（默认开启）
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (state.backgroundPlayEnabled) {
                        MusicAccentSage.copy(alpha = 0.22f)
                    } else {
                        Color.White.copy(alpha = 0.10f)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            val next = !state.backgroundPlayEnabled
                            ShuyinMusicController.setBackgroundPlayEnabled(next)
                            Toast.makeText(
                                context,
                                if (next) "已开启后台播放（通知栏可控制）" else "已关闭后台播放（切出应用将暂停）",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Headset,
                            contentDescription = null,
                            tint = if (state.backgroundPlayEnabled) MusicAccentSage else Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (state.backgroundPlayEnabled) "后台播放 开" else "后台播放 关",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (state.backgroundPlayEnabled) MusicAccentSage else Color.White.copy(alpha = 0.68f)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        ShuyinMusicController.cyclePlayMode()
                        val label = when (ShuyinMusicController.state.value.playMode) {
                            MusicPlayMode.REPEAT_ALL -> "列表循环"
                            MusicPlayMode.REPEAT_ONE -> "单曲循环"
                            MusicPlayMode.SHUFFLE -> "随机播放"
                        }
                        Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                    }) {
                        val icon = when (state.playMode) {
                            MusicPlayMode.REPEAT_ALL -> Icons.Default.Repeat
                            MusicPlayMode.REPEAT_ONE -> Icons.Default.RepeatOne
                            MusicPlayMode.SHUFFLE -> Icons.Default.Shuffle
                        }
                        Icon(
                            icon,
                            contentDescription = "播放模式",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = { showQueueSheet = true }) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "播放队列",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = Color(0xFF172620)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = "待播清单 (${state.playlist.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(state.playlist) { idx, item ->
                        val active = idx == state.currentIndex
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    ShuyinMusicController.jumpToIndex(idx)
                                    showQueueSheet = false
                                }
                                .background(if (active) MusicAccentSage.copy(alpha = 0.14f) else Color.Transparent)
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF21382E)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.coverUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(item.coverUrl)
                                            .addHeader("Referer", "https://music.163.com/")
                                            .build(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.MusicNote, null, tint = MusicAccentSage)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title.ifBlank { "未知歌曲" },
                                    fontSize = 14.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) MusicAccentSage else Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.author.ifBlank { "未知歌手" },
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.58f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (active) {
                                Icon(
                                    if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = MusicAccentSage,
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

@Composable
private fun LyricsPane(
    loading: Boolean,
    lines: List<LyricLine>,
    positionMs: Long,
    onSeek: (Long) -> Unit
) {
    if (loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MusicAccentSage)
        }
        return
    }
    if (lines.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "暂无滚动歌词\n纯音乐或暂未收录",
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 15.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val activeIdx = remember(lines, positionMs) {
        val idx = lines.indexOfLast { it.timeMs <= positionMs + 150L }
        idx.coerceAtLeast(0)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIdx) {
        runCatching {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 84.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(lines) { idx, line ->
            val isActive = idx == activeIdx
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSeek(line.timeMs) }
                    .padding(vertical = 4.dp, horizontal = 6.dp)
            ) {
                Text(
                    text = line.text,
                    fontSize = if (isActive) 22.sp else 17.sp,
                    lineHeight = if (isActive) 30.sp else 24.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.36f)
                )
                if (line.trans.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = line.trans,
                        fontSize = 13.sp,
                        color = if (isActive) MusicAccentSage.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.24f)
                    )
                }
            }
        }
    }
}

/**
 * 悬浮迷你音乐播放条（在首页或频道内后台播放时显示）
 */
@Composable
fun MusicMiniPlayerBar(
    modifier: Modifier = Modifier,
    onOpenFull: () -> Unit
) {
    val context = LocalContext.current
    val state by ShuyinMusicController.state.collectAsState()
    val track = state.currentTrack ?: return
    if (state.isExpanded) return

    val duration = state.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val progress = (state.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1A2E26).copy(alpha = 0.96f),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenFull() }
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF284237)),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(track.coverUrl)
                                .addHeader("Referer", "https://music.163.com/")
                                .build(),
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Default.MusicNote, null, tint = MusicAccentSage, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.ifBlank { "未知歌曲" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.author.ifBlank { "未知歌手" },
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { ShuyinMusicController.togglePlayPause() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(
                    onClick = { ShuyinMusicController.next() },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "下一首",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = { ShuyinMusicController.stopAndClear() },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "关闭音乐",
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                color = MusicAccentSage,
                trackColor = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }
    }
}
