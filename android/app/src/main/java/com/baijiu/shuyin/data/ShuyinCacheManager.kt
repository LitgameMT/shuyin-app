package com.baijiu.shuyin.data

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import coil.Coil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class CacheStats(
    val videoBytes: Long = 0L,
    val imageBytes: Long = 0L,
    val dataBytes: Long = 0L
) {
    val totalBytes: Long get() = videoBytes + imageBytes + dataBytes
}

@Serializable
data class CachedCommentsEntry(
    val comments: List<DouyinComment> = emptyList(),
    val updatedAt: Long = 0L
)

@Serializable
data class CachedMetaEntry(
    val meta: DouyinMeta,
    val updatedAt: Long = 0L
)

object ShuyinCacheManager {
    private const val VIDEO_CACHE_MAX_BYTES = 512L * 1024 * 1024 // 512 MB 视频流磁盘缓存

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var simpleCache: SimpleCache? = null

    private val memoryCommentsCache = ConcurrentHashMap<String, CachedCommentsEntry>()
    private val memoryMetaCache = ConcurrentHashMap<String, CachedMetaEntry>()

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun requireContext(): Context {
        return appContext ?: throw IllegalStateException("ShuyinCacheManager 尚未初始化")
    }

    fun videoCacheDir(context: Context): File = File(context.cacheDir, "video_cache").apply { mkdirs() }
    fun imageCacheDir(context: Context): File = File(context.cacheDir, "image_cache").apply { mkdirs() }
    fun dataCacheDir(context: Context): File = File(context.cacheDir, "data_cache").apply { mkdirs() }

    @OptIn(UnstableApi::class)
    @Synchronized
    fun getVideoSimpleCache(context: Context): SimpleCache {
        simpleCache?.let { return it }
        val appCtx = context.applicationContext
        val dir = videoCacheDir(appCtx)
        val evictor = LeastRecentlyUsedCacheEvictor(VIDEO_CACHE_MAX_BYTES)
        val dbProvider = StandaloneDatabaseProvider(appCtx)
        return SimpleCache(dir, evictor, dbProvider).also { simpleCache = it }
    }

    @OptIn(UnstableApi::class)
    fun createCachedDataSourceFactory(
        context: Context,
        httpClient: OkHttpClient,
        headers: Map<String, String>
    ): DataSource.Factory {
        val upstream = OkHttpDataSource.Factory(httpClient)
            .setDefaultRequestProperties(headers)
        return CacheDataSource.Factory()
            .setCache(getVideoSimpleCache(context))
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun stableVideoCacheKey(meta: DouyinMeta): String {
        val base = meta.awemeId.trim().ifBlank { meta.rawUrl.trim().ifBlank { meta.playUrl } }
        return "vid_" + md5(base)
    }

    @OptIn(UnstableApi::class)
    fun isVideoCachedLocally(context: Context, meta: DouyinMeta): Boolean {
        return runCatching {
            val cache = getVideoSimpleCache(context)
            val key = stableVideoCacheKey(meta)
            cache.getCachedBytes(key, 0, Long.MAX_VALUE) > 0L
        }.getOrDefault(false)
    }

    // ====== 频道消息磁盘缓存 ======
    fun loadRoomMessagesDisk(roomId: String): List<ChatMessage> {
        val ctx = appContext ?: return emptyList()
        val file = File(dataCacheDir(ctx), "room_${md5(roomId)}.json")
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ChatMessage>>(file.readText())
        }.getOrDefault(emptyList())
    }

    fun saveRoomMessagesDisk(roomId: String, messages: List<ChatMessage>) {
        val ctx = appContext ?: return
        runCatching {
            val file = File(dataCacheDir(ctx), "room_${md5(roomId)}.json")
            file.writeText(json.encodeToString(messages))
        }
    }

    // ====== 评论区内存 + 磁盘缓存 ======
    private fun commentKey(awemeId: String, rawUrl: String): String {
        return md5(awemeId.trim().ifBlank { rawUrl.trim() })
    }

    fun getCachedComments(awemeId: String, rawUrl: String): CachedCommentsEntry? {
        val key = commentKey(awemeId, rawUrl)
        memoryCommentsCache[key]?.let { return it }
        val ctx = appContext ?: return null
        val file = File(dataCacheDir(ctx), "comments_$key.json")
        if (!file.exists()) return null
        return runCatching {
            val parsed = json.decodeFromString<CachedCommentsEntry>(file.readText())
            memoryCommentsCache[key] = parsed
            parsed
        }.getOrNull()
    }

    fun saveCachedComments(awemeId: String, rawUrl: String, comments: List<DouyinComment>) {
        val key = commentKey(awemeId, rawUrl)
        val entry = CachedCommentsEntry(comments = comments, updatedAt = System.currentTimeMillis())
        memoryCommentsCache[key] = entry
        val ctx = appContext ?: return
        runCatching {
            val file = File(dataCacheDir(ctx), "comments_$key.json")
            file.writeText(json.encodeToString(entry))
        }
    }

    // ====== 视频元数据（点赞/互动/最新直链）内存 + 磁盘缓存 ======
    private fun metaKey(awemeId: String, rawUrl: String): String {
        return md5(awemeId.trim().ifBlank { rawUrl.trim() })
    }

    fun getCachedMeta(awemeId: String, rawUrl: String): CachedMetaEntry? {
        val key = metaKey(awemeId, rawUrl)
        if (key.isBlank()) return null
        memoryMetaCache[key]?.let { return it }
        val ctx = appContext ?: return null
        val file = File(dataCacheDir(ctx), "meta_$key.json")
        if (!file.exists()) return null
        return runCatching {
            val parsed = json.decodeFromString<CachedMetaEntry>(file.readText())
            memoryMetaCache[key] = parsed
            parsed
        }.getOrNull()
    }

    fun saveCachedMeta(meta: DouyinMeta) {
        if (meta.awemeId.isBlank() && meta.rawUrl.isBlank()) return
        val key = metaKey(meta.awemeId, meta.rawUrl)
        val entry = CachedMetaEntry(meta = meta, updatedAt = System.currentTimeMillis())
        memoryMetaCache[key] = entry
        val ctx = appContext ?: return
        runCatching {
            val file = File(dataCacheDir(ctx), "meta_$key.json")
            file.writeText(json.encodeToString(entry))
        }
    }

    // ====== 缓存大小统计与清理 ======
    suspend fun computeStats(context: Context): CacheStats = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val videoSize = dirSize(videoCacheDir(appCtx))
        val imageSize = dirSize(imageCacheDir(appCtx))
        val dataSize = dirSize(dataCacheDir(appCtx))
        CacheStats(videoBytes = videoSize, imageBytes = imageSize, dataBytes = dataSize)
    }

    @OptIn(UnstableApi::class)
    suspend fun clearVideoCache(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        runCatching {
            val cache = getVideoSimpleCache(appCtx)
            cache.keys.toList().forEach { key ->
                runCatching { cache.removeResource(key) }
            }
        }
    }

    suspend fun clearImageCache(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        runCatching {
            val loader = Coil.imageLoader(appCtx)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        runCatching {
            imageCacheDir(appCtx).listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    suspend fun clearDataCache(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        memoryCommentsCache.clear()
        memoryMetaCache.clear()
        runCatching {
            dataCacheDir(appCtx).listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    suspend fun clearAll(context: Context) {
        clearVideoCache(context)
        clearImageCache(context)
        clearDataCache(context)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.2f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
