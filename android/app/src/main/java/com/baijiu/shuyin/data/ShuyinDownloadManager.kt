package com.baijiu.shuyin.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class DownloadTask(
    val id: String,
    val title: String,
    val author: String = "",
    val mediaType: String = "video", // "video" | "audio" | "gallery"
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f, // 0f..1f, -1f 表示总大小未知
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val savedLocation: String = "",
    val savedUri: String = "",
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val meta: DouyinMeta? = null
) {
    val isActive: Boolean
        get() = status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING
}

object ShuyinDownloadManager {
    private const val MAX_CONCURRENT = 2
    private const val MAX_HISTORY = 80
    private const val PROGRESS_EMIT_INTERVAL_MS = 220L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(MAX_CONCURRENT)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    @Volatile
    private var historyFile: File? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val file = File(context.applicationContext.filesDir, "download_queue.json")
            historyFile = file
            val restored = runCatching {
                if (file.exists()) {
                    val raw = file.readText()
                    json.decodeFromString<List<DownloadTask>>(raw).map { t ->
                        if (t.isActive) {
                            t.copy(
                                status = DownloadStatus.CANCELLED,
                                speedBytesPerSec = 0L,
                                errorMessage = "应用重启，下载已中断，可点击重试"
                            )
                        } else t
                    }
                } else emptyList()
            }.getOrDefault(emptyList())
            _tasks.value = restored
            initialized = true
        }
    }

    private fun persistNow() {
        val file = historyFile ?: return
        val snapshot = _tasks.value.take(MAX_HISTORY)
        runCatching {
            file.writeText(json.encodeToString(snapshot))
        }
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        var changed = false
        val next = _tasks.value.map { t ->
            if (t.id == id) {
                changed = true
                transform(t).copy(updatedAt = System.currentTimeMillis())
            } else t
        }
        if (changed) {
            _tasks.value = next
        }
    }

    fun enqueue(
        context: Context,
        repo: SupabaseRepository,
        initialMeta: DouyinMeta
    ): String {
        val appCtx = context.applicationContext
        init(appCtx)
        val latestCached = ShuyinCacheManager.getCachedMeta(initialMeta.awemeId, initialMeta.rawUrl)?.meta
        val meta = latestCached ?: initialMeta
        val mediaType = when {
            meta.isAudio -> "audio"
            meta.isGallery -> "gallery"
            else -> "video"
        }
        val taskId = "dl_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val displayTitle = meta.title.ifBlank {
            when (mediaType) {
                "audio" -> "未命名音乐"
                "gallery" -> "未命名图集"
                else -> "未命名视频"
            }
        }
        val task = DownloadTask(
            id = taskId,
            title = displayTitle,
            author = meta.author,
            mediaType = mediaType,
            status = DownloadStatus.QUEUED,
            progress = 0f,
            meta = meta
        )
        _tasks.value = (listOf(task) + _tasks.value).take(MAX_HISTORY)
        persistNow()
        launchTaskJob(appCtx, repo, taskId, meta)
        return taskId
    }

    fun retry(context: Context, repo: SupabaseRepository, taskId: String) {
        val appCtx = context.applicationContext
        init(appCtx)
        val target = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val meta = target.meta ?: return
        if (target.isActive) return
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.QUEUED,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = 0L,
                speedBytesPerSec = 0L,
                errorMessage = "",
                savedUri = "",
                savedLocation = ""
            )
        }
        persistNow()
        cancelledIds.remove(taskId)
        launchTaskJob(appCtx, repo, taskId, meta)
    }

    fun cancel(taskId: String) {
        cancelledIds.add(taskId)
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.isActive) {
                it.copy(
                    status = DownloadStatus.CANCELLED,
                    speedBytesPerSec = 0L,
                    errorMessage = "已取消"
                )
            } else it
        }
        persistNow()
    }

    fun remove(taskId: String) {
        cancelledIds.add(taskId)
        activeJobs.remove(taskId)?.cancel()
        _tasks.value = _tasks.value.filterNot { it.id == taskId }
        persistNow()
    }

    fun clearCompleted() {
        _tasks.value = _tasks.value.filter { it.status != DownloadStatus.COMPLETED }
        persistNow()
    }

    private fun launchTaskJob(
        context: Context,
        repo: SupabaseRepository,
        taskId: String,
        initialMeta: DouyinMeta
    ) {
        cancelledIds.remove(taskId)
        activeJobs.remove(taskId)?.cancel()
        val job = scope.launch {
            try {
                semaphore.withPermit {
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.DOWNLOADING,
                            progress = 0f,
                            speedBytesPerSec = 0L,
                            errorMessage = ""
                        )
                    }
                    persistNow()
                    val prefs = LocalPrefs(context)
                    var meta = ShuyinCacheManager.getCachedMeta(initialMeta.awemeId, initialMeta.rawUrl)?.meta
                        ?: initialMeta

                    val outcome = when {
                        meta.isAudio -> executeAudioDownload(context, prefs, repo, taskId, meta)
                        meta.isGallery -> executeGalleryDownload(context, repo, taskId, meta)
                        else -> executeVideoDownload(context, prefs, repo, taskId, meta)
                    }

                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.COMPLETED,
                            progress = 1f,
                            downloadedBytes = outcome.bytes.coerceAtLeast(it.downloadedBytes),
                            totalBytes = outcome.bytes.coerceAtLeast(it.totalBytes),
                            speedBytesPerSec = 0L,
                            savedLocation = outcome.locationText,
                            savedUri = outcome.uriString,
                            errorMessage = "",
                            meta = outcome.refreshedMeta ?: it.meta
                        )
                    }
                    persistNow()
                }
            } catch (_: CancellationException) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.CANCELLED,
                        speedBytesPerSec = 0L,
                        errorMessage = if (it.errorMessage.isBlank()) "已取消" else it.errorMessage
                    )
                }
                persistNow()
            } catch (e: Throwable) {
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.message ?: "下载失败"
                    )
                }
                persistNow()
            } finally {
                activeJobs.remove(taskId)
                cancelledIds.remove(taskId)
            }
        }
        activeJobs[taskId] = job
    }

    private data class DownloadOutcome(
        val uriString: String,
        val locationText: String,
        val bytes: Long,
        val refreshedMeta: DouyinMeta? = null
    )

    private fun sanitizeFileName(name: String, maxLen: Int = 32, fallback: String = "shuyin"): String {
        return name
            .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
            .trim()
            .take(maxLen)
            .ifBlank { fallback }
    }

    private fun createSafDocumentUri(
        context: Context,
        treeUriStr: String,
        mimeType: String,
        displayName: String
    ): Pair<Uri, String> {
        val treeUri = Uri.parse(treeUriStr)
        val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val created = DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            mimeType,
            displayName
        ) ?: throw IllegalStateException("无法写入自定义文件夹，请重新选择目录")
        val displayDir = LocalPrefs.formatSafTreeDisplay(treeUriStr)
        return created to "$displayDir/$displayName"
    }

    private fun deleteSafDocQuietly(context: Context, uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
    }

    private fun createMediaStoreOutput(
        context: Context,
        isAudio: Boolean,
        relativePath: String,
        fileName: String,
        meta: DouyinMeta
    ): Pair<Uri, String> {
        val cleanRel = relativePath.trim().trim('/').ifBlank {
            if (isAudio) LocalPrefs.DEFAULT_AUDIO_DIR else LocalPrefs.DEFAULT_VIDEO_DIR
        }
        val resolver = context.contentResolver
        if (isAudio) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.TITLE, meta.title.ifBlank { fileName.removeSuffix(".mp3") })
                put(MediaStore.Audio.Media.ARTIST, meta.author.ifBlank { "未知歌手" })
                if (meta.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, meta.album)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, cleanRel)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建音频文件，请检查目录是否合法（需在 Music 或 Download 下）")
            return uri to "$cleanRel/$fileName"
        } else {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, cleanRel)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建视频文件，请检查目录是否合法（需在 Movies / DCIM / Download 下）")
            return uri to "$cleanRel/$fileName"
        }
    }

    private fun finalizeMediaStoreUri(context: Context, uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            runCatching { context.contentResolver.update(uri, done, null, null) }
        }
    }

    private fun emitProgress(
        taskId: String,
        downloaded: Long,
        total: Long,
        speed: Long
    ) {
        val progress = if (total > 0L) {
            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.999f)
        } else {
            -1f
        }
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = downloaded,
                totalBytes = total.coerceAtLeast(0L),
                progress = progress,
                speedBytesPerSec = speed.coerceAtLeast(0L)
            )
        }
    }

    private suspend fun executeAudioDownload(
        context: Context,
        prefs: LocalPrefs,
        repo: SupabaseRepository,
        taskId: String,
        initialMeta: DouyinMeta
    ): DownloadOutcome {
        var meta = initialMeta
        var refreshedMeta: DouyinMeta? = null
        if (meta.isExpiredSoon() && (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank())) {
            val fresh = repo.parseDouyin(meta.rawUrl, meta.awemeId).getOrNull()
            if (fresh != null) {
                meta = fresh
                refreshedMeta = fresh
            }
        }
        val firstAttempt = runCatching {
            val url = meta.playUrl.ifBlank { meta.musicUrl }
            if (url.isBlank()) throw IllegalStateException("音频直链为空")
            streamAudioWithProgress(context, prefs, repo, taskId, meta.copy(playUrl = url))
        }
        val res = firstAttempt.getOrElse { firstErr ->
            if (firstErr is CancellationException) throw firstErr
            if (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank()) {
                val refreshed = repo.parseDouyin(meta.rawUrl, meta.awemeId).getOrThrow()
                refreshedMeta = refreshed
                if (refreshed.playUrl.isBlank()) throw firstErr
                streamAudioWithProgress(context, prefs, repo, taskId, refreshed)
            } else {
                throw firstErr
            }
        }
        return res.copy(refreshedMeta = refreshedMeta)
    }

    private fun streamAudioWithProgress(
        context: Context,
        prefs: LocalPrefs,
        repo: SupabaseRepository,
        taskId: String,
        meta: DouyinMeta
    ): DownloadOutcome {
        val headers = meta.playHeaders.ifEmpty {
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                "Referer" to "https://music.163.com/"
            )
        }
        val safeTitle = sanitizeFileName(meta.title, 32, "music")
        val safeArtist = sanitizeFileName(meta.author, 20, "")
        val fileName = if (safeArtist.isNotBlank()) "${safeTitle} - ${safeArtist}.mp3" else "${safeTitle}.mp3"

        val reqBuilder = Request.Builder().url(meta.playUrl)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        val req = reqBuilder.build()

        repo.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("音乐下载失败(${resp.code})")
            val ctype = resp.header("Content-Type").orEmpty().lowercase()
            if (ctype.contains("text/html") || resp.request.url.encodedPath.contains("/404")) {
                throw IllegalStateException("该歌曲为 VIP 或版权受限曲目，无法直接下载")
            }
            val body = resp.body ?: throw IllegalStateException("音频响应为空")
            val total = body.contentLength().takeIf { it > 0L } ?: meta.fileSize.coerceAtLeast(0L)

            val useSaf = prefs.getAudioDownloadMode() == "saf" && prefs.getAudioDownloadTreeUri().isNotBlank()
            val (destUri, locText) = if (useSaf) {
                createSafDocumentUri(context, prefs.getAudioDownloadTreeUri(), "audio/mpeg", fileName)
            } else {
                createMediaStoreOutput(context, true, prefs.getAudioDownloadRelativePath(), fileName, meta)
            }

            var downloaded = 0L
            try {
                val out = context.contentResolver.openOutputStream(destUri)
                    ?: throw IllegalStateException("无法写入音频文件")
                out.use { stream ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(32 * 1024)
                        var lastEmitAt = 0L
                        var lastBytes = 0L
                        while (true) {
                            if (cancelledIds.contains(taskId)) {
                                throw CancellationException("已取消")
                            }
                            val read = input.read(buf)
                            if (read <= 0) break
                            stream.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitAt >= PROGRESS_EMIT_INTERVAL_MS) {
                                val dt = (now - lastEmitAt).coerceAtLeast(1L)
                                val speed = if (lastEmitAt == 0L) 0L else ((downloaded - lastBytes) * 1000L / dt)
                                lastEmitAt = now
                                lastBytes = downloaded
                                emitProgress(taskId, downloaded, total, speed)
                            }
                        }
                    }
                }
                if (!useSaf) finalizeMediaStoreUri(context, destUri)
                return DownloadOutcome(destUri.toString(), locText, downloaded)
            } catch (e: Throwable) {
                if (useSaf) deleteSafDocQuietly(context, destUri)
                else runCatching { context.contentResolver.delete(destUri, null, null) }
                throw e
            }
        }
    }

    private suspend fun executeVideoDownload(
        context: Context,
        prefs: LocalPrefs,
        repo: SupabaseRepository,
        taskId: String,
        initialMeta: DouyinMeta
    ): DownloadOutcome {
        var refreshedMeta: DouyinMeta? = null
        val firstAttempt = runCatching {
            if (initialMeta.playUrl.isBlank()) throw IllegalStateException("播放直链为空")
            streamVideoWithProgress(context, prefs, repo, taskId, initialMeta)
        }
        val res = firstAttempt.getOrElse { firstErr ->
            if (firstErr is CancellationException) throw firstErr
            if (initialMeta.rawUrl.isNotBlank() || initialMeta.awemeId.isNotBlank()) {
                val refreshed = repo.parseDouyin(initialMeta.rawUrl, initialMeta.awemeId).getOrThrow()
                refreshedMeta = refreshed
                if (refreshed.playUrl.isBlank()) throw firstErr
                streamVideoWithProgress(context, prefs, repo, taskId, refreshed)
            } else {
                throw firstErr
            }
        }
        return res.copy(refreshedMeta = refreshedMeta)
    }

    @OptIn(UnstableApi::class)
    private fun streamVideoWithProgress(
        context: Context,
        prefs: LocalPrefs,
        repo: SupabaseRepository,
        taskId: String,
        meta: DouyinMeta
    ): DownloadOutcome {
        val defaultReferer = if (
            meta.rawUrl.contains("bilibili", ignoreCase = true) ||
            meta.rawUrl.contains("b23.tv", ignoreCase = true) ||
            meta.playUrl.contains("bilivideo", ignoreCase = true)
        ) {
            "https://www.bilibili.com/"
        } else {
            "https://www.douyin.com/"
        }
        val headers = meta.playHeaders.ifEmpty {
            mapOf(
                "User-Agent" to "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 Version/17.5 Mobile/15E148 Safari/604.1",
                "Referer" to defaultReferer
            )
        }
        val safeTitle = sanitizeFileName(meta.title, 28, "video")
        val fileName = "shuyin_${safeTitle}_${System.currentTimeMillis()}.mp4"

        val useSaf = prefs.getVideoDownloadMode() == "saf" && prefs.getVideoDownloadTreeUri().isNotBlank()
        val (destUri, locText) = if (useSaf) {
            createSafDocumentUri(context, prefs.getVideoDownloadTreeUri(), "video/mp4", fileName)
        } else {
            createMediaStoreOutput(context, false, prefs.getVideoDownloadRelativePath(), fileName, meta)
        }

        val dataSource = ShuyinCacheManager.createCachedDataSourceFactory(context, repo.httpClient, headers)
            .createDataSource()
        val dataSpec = DataSpec.Builder()
            .setUri(meta.playUrl)
            .setKey(ShuyinCacheManager.stableVideoCacheKey(meta))
            .build()

        var downloaded = 0L
        try {
            val resolvedLen = dataSource.open(dataSpec)
            val total = if (resolvedLen > 0L && resolvedLen != C.LENGTH_UNSET.toLong()) {
                resolvedLen
            } else {
                meta.fileSize.coerceAtLeast(0L)
            }
            emitProgress(taskId, 0L, total, 0L)

            val out = context.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("无法写入视频输出流")
            out.use { stream ->
                val buf = ByteArray(32 * 1024)
                var lastEmitAt = 0L
                var lastBytes = 0L
                while (true) {
                    if (cancelledIds.contains(taskId)) {
                        throw CancellationException("已取消")
                    }
                    val read = dataSource.read(buf, 0, buf.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    if (read > 0) {
                        stream.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitAt >= PROGRESS_EMIT_INTERVAL_MS) {
                            val dt = (now - lastEmitAt).coerceAtLeast(1L)
                            val speed = if (lastEmitAt == 0L) 0L else ((downloaded - lastBytes) * 1000L / dt)
                            lastEmitAt = now
                            lastBytes = downloaded
                            emitProgress(taskId, downloaded, total, speed)
                        }
                    }
                }
            }
            if (!useSaf) finalizeMediaStoreUri(context, destUri)
            return DownloadOutcome(destUri.toString(), locText, downloaded)
        } catch (e: Throwable) {
            if (useSaf) deleteSafDocQuietly(context, destUri)
            else runCatching { context.contentResolver.delete(destUri, null, null) }
            throw e
        } finally {
            runCatching { dataSource.close() }
        }
    }

    private suspend fun executeGalleryDownload(
        context: Context,
        repo: SupabaseRepository,
        taskId: String,
        initialMeta: DouyinMeta
    ): DownloadOutcome {
        var meta = initialMeta
        var refreshedMeta: DouyinMeta? = null
        val images = meta.images
        if (images.isEmpty()) throw IllegalStateException("图集为空")
        val count = images.size
        val attempt = runCatching {
            images.forEachIndexed { idx, imgUrl ->
                if (cancelledIds.contains(taskId)) throw CancellationException("已取消")
                repo.saveImageToGallery(context, imgUrl, meta.playHeaders).getOrThrow()
                updateTask(taskId) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        progress = (idx + 1).toFloat() / count.toFloat(),
                        downloadedBytes = (idx + 1).toLong(),
                        totalBytes = count.toLong()
                    )
                }
            }
        }
        attempt.getOrElse { firstErr ->
            if (firstErr is CancellationException) throw firstErr
            if (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank()) {
                val refreshed = repo.parseDouyin(meta.rawUrl, meta.awemeId).getOrThrow()
                refreshedMeta = refreshed
                meta = refreshed
                refreshed.images.forEachIndexed { idx, imgUrl ->
                    if (cancelledIds.contains(taskId)) throw CancellationException("已取消")
                    repo.saveImageToGallery(context, imgUrl, refreshed.playHeaders).getOrThrow()
                    updateTask(taskId) {
                        it.copy(
                            status = DownloadStatus.DOWNLOADING,
                            progress = (idx + 1).toFloat() / refreshed.images.size.toFloat(),
                            downloadedBytes = (idx + 1).toLong(),
                            totalBytes = refreshed.images.size.toLong()
                        )
                    }
                }
            } else {
                throw firstErr
            }
        }
        return DownloadOutcome(
            uriString = "",
            locationText = "Pictures/Shuyin（共 ${meta.images.size} 张）",
            bytes = meta.images.size.toLong(),
            refreshedMeta = refreshedMeta
        )
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        return "${ShuyinCacheManager.formatBytes(bytesPerSec)}/s"
    }
}
