package com.baijiu.shuyin.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.baijiu.shuyin.data.DouyinMeta
import com.baijiu.shuyin.data.LocalPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MusicPlayMode {
    REPEAT_ALL,
    REPEAT_ONE,
    SHUFFLE
}

data class MusicPlayerUiState(
    val playlist: List<DouyinMeta> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playMode: MusicPlayMode = MusicPlayMode.REPEAT_ALL,
    val backgroundPlayEnabled: Boolean = true,
    val isExpanded: Boolean = false,
    val errorMessage: String? = null
) {
    val currentTrack: DouyinMeta? get() = playlist.getOrNull(currentIndex)
}

object ShuyinMusicController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var connecting = false
    private var pendingAction: (() -> Unit)? = null
    private var tickerJob: Job? = null
    private var appContext: Context? = null

    private val _state = MutableStateFlow(MusicPlayerUiState())
    val state: StateFlow<MusicPlayerUiState> = _state.asStateFlow()

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        val prefs = LocalPrefs(app)
        _state.update { it.copy(backgroundPlayEnabled = prefs.isMusicBackgroundPlayEnabled()) }
        ensureConnected(app)
    }

    private fun ensureConnected(context: Context, onReady: (() -> Unit)? = null) {
        if (controller != null) {
            onReady?.invoke()
            return
        }
        if (onReady != null) {
            pendingAction = onReady
        }
        if (connecting) return
        connecting = true

        val token = SessionToken(context, ComponentName(context, ShuyinMusicService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            connecting = false
            val mc = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = mc
            mc.addListener(playerListener)
            applyPlayModeToPlayer(mc, _state.value.playMode)
            syncFromPlayer(mc)
            val action = pendingAction
            pendingAction = null
            action?.invoke()
        }, ContextCompat.getMainExecutor(context))
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            controller?.let { syncFromPlayer(it) }
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            controller?.let { syncFromPlayer(it) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            controller?.let { syncFromPlayer(it) }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "音频播放失败（可能为 VIP/版权受限或网络异常）"
                )
            }
        }
    }

    private fun syncFromPlayer(mc: MediaController) {
        val idx = mc.currentMediaItemIndex.coerceAtLeast(0)
        val track = _state.value.playlist.getOrNull(idx)
        val rawDur = mc.duration
        val dur = if (rawDur > 0 && rawDur != androidx.media3.common.C.TIME_UNSET) {
            rawDur
        } else {
            track?.durationMs ?: 0L
        }
        _state.update {
            it.copy(
                currentIndex = if (it.playlist.isEmpty()) 0 else idx.coerceIn(0, it.playlist.lastIndex),
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = dur.coerceAtLeast(0L)
            )
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    val dur = mc.duration
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = if (dur > 0 && dur != androidx.media3.common.C.TIME_UNSET) dur else it.durationMs
                        )
                    }
                }
                delay(250)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun toMediaItem(meta: DouyinMeta): MediaItem {
        val streamUrl = meta.playUrl.ifBlank { meta.musicUrl }
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(meta.title.ifBlank { "未知歌曲" })
            .setArtist(meta.author.ifBlank { "未知歌手" })
            .setAlbumTitle(meta.album.ifBlank { meta.publishTime })
        if (meta.coverUrl.isNotBlank()) {
            metaBuilder.setArtworkUri(Uri.parse(meta.coverUrl))
        }
        return MediaItem.Builder()
            .setMediaId(meta.awemeId.ifBlank { streamUrl })
            .setUri(streamUrl)
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    private fun applyPlayModeToPlayer(mc: MediaController, mode: MusicPlayMode) {
        when (mode) {
            MusicPlayMode.REPEAT_ALL -> {
                mc.shuffleModeEnabled = false
                mc.repeatMode = Player.REPEAT_MODE_ALL
            }
            MusicPlayMode.REPEAT_ONE -> {
                mc.shuffleModeEnabled = false
                mc.repeatMode = Player.REPEAT_MODE_ONE
            }
            MusicPlayMode.SHUFFLE -> {
                mc.shuffleModeEnabled = true
                mc.repeatMode = Player.REPEAT_MODE_ALL
            }
        }
    }

    fun playQueue(context: Context, tracks: List<DouyinMeta>, startIndex: Int, expand: Boolean = true) {
        val audioTracks = tracks.filter { it.playUrl.isNotBlank() || it.musicUrl.isNotBlank() }
        if (audioTracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, audioTracks.lastIndex)
        appContext = context.applicationContext

        _state.update {
            it.copy(
                playlist = audioTracks,
                currentIndex = safeIdx,
                isExpanded = expand,
                errorMessage = null,
                durationMs = audioTracks[safeIdx].durationMs
            )
        }

        ensureConnected(context.applicationContext) {
            val mc = controller ?: return@ensureConnected
            val mediaItems = audioTracks.map(::toMediaItem)
            mc.setMediaItems(mediaItems, safeIdx, 0L)
            applyPlayModeToPlayer(mc, _state.value.playMode)
            mc.prepare()
            mc.play()
            syncFromPlayer(mc)
            startTicker()
        }
    }

    fun expandPlayer() {
        if (_state.value.currentTrack != null) {
            _state.update { it.copy(isExpanded = true) }
        }
    }

    fun collapsePlayer() {
        _state.update { it.copy(isExpanded = false) }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        _state.update { it.copy(errorMessage = null) }
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
                mc.prepare()
            }
            mc.play()
        }
        syncFromPlayer(mc)
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        mc.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun next() {
        val mc = controller ?: return
        _state.update { it.copy(errorMessage = null) }
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (mc.mediaItemCount > 0) {
            mc.seekToDefaultPosition(0)
        }
        mc.play()
    }

    fun previous() {
        val mc = controller ?: return
        _state.update { it.copy(errorMessage = null) }
        if (mc.currentPosition > 3_000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else if (mc.mediaItemCount > 0) {
            mc.seekToDefaultPosition(mc.mediaItemCount - 1)
        }
        mc.play()
    }

    fun jumpToIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            _state.update { it.copy(errorMessage = null) }
            mc.seekToDefaultPosition(index)
            mc.play()
        }
    }

    fun cyclePlayMode() {
        val next = when (_state.value.playMode) {
            MusicPlayMode.REPEAT_ALL -> MusicPlayMode.REPEAT_ONE
            MusicPlayMode.REPEAT_ONE -> MusicPlayMode.SHUFFLE
            MusicPlayMode.SHUFFLE -> MusicPlayMode.REPEAT_ALL
        }
        _state.update { it.copy(playMode = next) }
        controller?.let { applyPlayModeToPlayer(it, next) }
    }

    fun setBackgroundPlayEnabled(enabled: Boolean) {
        appContext?.let { LocalPrefs(it).setMusicBackgroundPlayEnabled(enabled) }
        _state.update { it.copy(backgroundPlayEnabled = enabled) }
    }

    fun onAppMovedToBackground() {
        if (!_state.value.backgroundPlayEnabled) {
            controller?.pause()
        }
    }

    fun stopAndClear() {
        stopTicker()
        controller?.stop()
        controller?.clearMediaItems()
        _state.update {
            it.copy(
                playlist = emptyList(),
                currentIndex = 0,
                isPlaying = false,
                isBuffering = false,
                positionMs = 0L,
                durationMs = 0L,
                isExpanded = false,
                errorMessage = null
            )
        }
    }
}
