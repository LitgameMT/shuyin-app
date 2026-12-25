package com.baijiu.shuyin.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

class SupabaseRepository(private val prefs: LocalPrefs) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private val fullJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    // 频道会话内存 + 磁盘双层缓存：重启 App 或切回频道均秒开不白屏
    private val roomMessagesCache = ConcurrentHashMap<String, List<ChatMessage>>()
    private val parseLastAtMs = ConcurrentHashMap<String, Long>()

    fun getCachedMessages(roomId: String): List<ChatMessage> {
        roomMessagesCache[roomId]?.let { return it }
        val fromDisk = ShuyinCacheManager.loadRoomMessagesDisk(roomId)
        if (fromDisk.isNotEmpty()) {
            roomMessagesCache[roomId] = fromDisk
        }
        return fromDisk
    }

    fun updateCachedMessages(roomId: String, list: List<ChatMessage>) {
        roomMessagesCache[roomId] = list
        ShuyinCacheManager.saveRoomMessagesDisk(roomId, list)
    }

    fun appendCachedMessage(roomId: String, msg: ChatMessage): List<ChatMessage> {
        val current = getCachedMessages(roomId)
        val idx = current.indexOfFirst { it.id == msg.id }
        val next = if (idx >= 0) {
            current.toMutableList().apply { this[idx] = msg }
        } else {
            current + msg
        }
        roomMessagesCache[roomId] = next
        ShuyinCacheManager.saveRoomMessagesDisk(roomId, next)
        return next
    }

    fun clearMemoryCaches() {
        roomMessagesCache.clear()
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun requireConfig(): Pair<String, String> {
        val url = prefs.getSupabaseUrl()
        val key = prefs.getSupabaseAnonKey()
        if (!url.startsWith("http") || key.isBlank()) {
            throw IllegalStateException("请先在右上角「设置」中填入 Supabase URL 和 Key")
        }
        return url to key
    }

    private fun baseRequest(fullUrl: String, key: String): Request.Builder {
        val builder = Request.Builder()
            .url(fullUrl)
            .header("apikey", key)
        if (key.startsWith("eyJ")) {
            builder.header("Authorization", "Bearer $key")
        }
        return builder
    }

    private fun parseFunctionRequest(baseUrl: String, key: String): Request.Builder {
        val builder = baseRequest("$baseUrl/functions/v1/parse-douyin", key)
        val gateKey = prefs.getMusicGateKey()
        if (gateKey.isNotBlank()) {
            builder.header("x-shuyin-key", gateKey)
        }
        return builder
    }

    @Serializable
    private data class RegisterPayload(
        val p_username: String,
        val p_password: String,
        val p_nickname: String
    )

    suspend fun registerUser(
        username: String,
        password: String,
        nickname: String
    ): Result<AppUser> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, key) = requireConfig()
            val payload = RegisterPayload(
                p_username = username.trim(),
                p_password = password,
                p_nickname = nickname.trim()
            )
            val req = baseRequest("$baseUrl/rest/v1/rpc/register_user", key)
                .post(json.encodeToString(payload).toRequestBody(jsonMedia))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("注册失败(${resp.code}): $body")
                val parsed = json.decodeFromString<AuthRpcResponse>(body)
                if (!parsed.ok || parsed.user == null) {
                    throw IllegalStateException(parsed.error ?: "注册失败")
                }
                prefs.setCurrentUser(parsed.user)
                parsed.user
            }
        }
    }

    @Serializable
    private data class LoginPayload(
        val p_username: String,
        val p_password: String
    )

    suspend fun loginUser(username: String, password: String): Result<AppUser> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val payload = LoginPayload(
                    p_username = username.trim(),
                    p_password = password
                )
                val req = baseRequest("$baseUrl/rest/v1/rpc/login_user", key)
                    .post(json.encodeToString(payload).toRequestBody(jsonMedia))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("登录失败(${resp.code}): $body")
                    val parsed = json.decodeFromString<AuthRpcResponse>(body)
                    if (!parsed.ok || parsed.user == null) {
                        throw IllegalStateException(parsed.error ?: "账号或密码错误")
                    }
                    prefs.setCurrentUser(parsed.user)
                    parsed.user
                }
            }
        }

    @Serializable
    private data class UpdateNickPayload(
        val p_user_id: String,
        val p_nickname: String
    )

    suspend fun updateNickname(nickname: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = prefs.getCurrentUser()
            if (user == null) {
                prefs.setNickname(nickname)
                return@runCatching
            }
            val (baseUrl, key) = requireConfig()
            val payload = UpdateNickPayload(p_user_id = user.id, p_nickname = nickname.trim())
            val req = baseRequest("$baseUrl/rest/v1/rpc/update_nickname", key)
                .post(json.encodeToString(payload).toRequestBody(jsonMedia))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("修改昵称失败(${resp.code})")
            }
            prefs.setNickname(nickname)
        }
    }

    @Serializable
    private data class GetUserRoomsPayload(val p_user_id: String)

    suspend fun syncUserRooms(): Result<List<Room>> = withContext(Dispatchers.IO) {
        runCatching {
            val user = prefs.getCurrentUser() ?: return@runCatching prefs.getSavedRooms()
            val (baseUrl, key) = requireConfig()
            val req = baseRequest("$baseUrl/rest/v1/rpc/get_user_rooms", key)
                .post(json.encodeToString(GetUserRoomsPayload(user.id)).toRequestBody(jsonMedia))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("同步频道失败(${resp.code}): $body")
                val remoteRooms = json.decodeFromString<List<Room>>(body)
                prefs.setSavedRooms(remoteRooms)
                remoteRooms
            }
        }
    }

    @Serializable
    private data class UserRoomLinkPayload(
        val user_id: String,
        val room_id: String
    )

    private fun linkUserRoomIfLoggedIn(baseUrl: String, key: String, roomId: String) {
        val user = prefs.getCurrentUser() ?: return
        val req = baseRequest("$baseUrl/rest/v1/user_rooms?on_conflict=user_id,room_id", key)
            .header("Prefer", "resolution=ignore-duplicates")
            .post(json.encodeToString(UserRoomLinkPayload(user.id, roomId)).toRequestBody(jsonMedia))
            .build()
        runCatching { httpClient.newCall(req).execute().close() }
    }

    suspend fun leaveUserRoom(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            prefs.removeRoom(roomId)
            val user = prefs.getCurrentUser() ?: return@runCatching
            val (baseUrl, key) = requireConfig()
            val req = baseRequest(
                "$baseUrl/rest/v1/user_rooms?user_id=eq.${user.id}&room_id=eq.$roomId",
                key
            ).delete().build()
            httpClient.newCall(req).execute().close()
        }
    }

    @Serializable
    private data class RenameRoomPayload(val name: String)

    suspend fun renameRoom(roomId: String, newNameRaw: String): Result<Room> =
        withContext(Dispatchers.IO) {
            runCatching {
                val newName = newNameRaw.trim()
                require(newName.isNotEmpty()) { "频道名称不能为空" }
                val (baseUrl, key) = requireConfig()
                val req = baseRequest("$baseUrl/rest/v1/rooms?id=eq.$roomId", key)
                    .header("Prefer", "return=representation")
                    .patch(json.encodeToString(RenameRoomPayload(newName)).toRequestBody(jsonMedia))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("重命名失败(${resp.code}): $body")
                    val updated = json.decodeFromString<List<Room>>(body).first()
                    prefs.saveRoom(updated)
                    updated
                }
            }
        }

    suspend fun joinRoomByCode(codeRaw: String): Result<Room> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, key) = requireConfig()
            val code = codeRaw.trim().lowercase()
            require(code.length in 2..32) { "房间暗号需为 2~32 位字符" }

            val encoded = URLEncoder.encode(code, "UTF-8")
            val req = baseRequest("$baseUrl/rest/v1/rooms?code=eq.$encoded&select=*", key)
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("查询频道失败(${resp.code}): $body")
                val list = json.decodeFromString<List<Room>>(body)
                val room = list.firstOrNull()
                    ?: throw IllegalStateException("未找到暗号为「$code」的频道，请确认暗号或先创建频道")
                linkUserRoomIfLoggedIn(baseUrl, key, room.id)
                prefs.saveRoom(room)
                room
            }
        }
    }

    @Serializable
    private data class CreateRoomPayload(
        val code: String,
        val name: String,
        val created_by: String
    )

    suspend fun createRoom(codeRaw: String, nameRaw: String): Result<Room> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, key) = requireConfig()
            val code = codeRaw.trim().lowercase()
            val name = nameRaw.trim().ifEmpty { "频道 $code" }
            require(code.length in 2..32) { "房间暗号需为 2~32 位字符" }

            val payload = CreateRoomPayload(
                code = code,
                name = name,
                created_by = prefs.getNickname().ifBlank { "匿名" }
            )
            val req = baseRequest("$baseUrl/rest/v1/rooms", key)
                .header("Prefer", "return=representation")
                .post(json.encodeToString(payload).toRequestBody(jsonMedia))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 409) {
                    throw IllegalStateException("暗号「$code」已被占用，你可以直接点「加入频道」或换一个暗号")
                }
                if (!resp.isSuccessful) throw IllegalStateException("创建频道失败(${resp.code}): $body")
                val created = json.decodeFromString<List<Room>>(body).first()
                linkUserRoomIfLoggedIn(baseUrl, key, created.id)
                prefs.saveRoom(created)
                created
            }
        }
    }

    suspend fun fetchMessages(roomId: String, limit: Int = 100): Result<List<ChatMessage>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val req = baseRequest(
                    "$baseUrl/rest/v1/messages?room_id=eq.$roomId&order=created_at.asc&limit=$limit",
                    key
                ).get().build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("拉取消息失败(${resp.code}): $body")
                    val list = json.decodeFromString<List<ChatMessage>>(body)
                    updateCachedMessages(roomId, list)
                    list
                }
            }
        }

    @Serializable
    private data class SendMessagePayload(
        val room_id: String,
        val sender_id: String,
        val sender_name: String,
        val msg_type: String,
        val content: String? = null,
        val image_url: String? = null,
        val douyin_meta: DouyinMeta? = null,
        val reply_to: ReplyMeta? = null
    )

    suspend fun sendTextMessage(
        roomId: String,
        text: String,
        replyTo: ReplyMeta? = null
    ): Result<ChatMessage> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val payload = SendMessagePayload(
                    room_id = roomId,
                    sender_id = prefs.getSenderId(),
                    sender_name = prefs.getNickname().ifBlank { "匿名" },
                    msg_type = "text",
                    content = text.trim(),
                    reply_to = replyTo
                )
                postMessage(baseUrl, key, payload)
            }
        }

    suspend fun uploadImageAndSend(
        context: Context,
        roomId: String,
        imageUri: Uri,
        replyTo: ReplyMeta? = null
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, key) = requireConfig()
            val jpegBytes = compressImageUri(context, imageUri)
            val filePath = "$roomId/${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"

            val uploadReq = baseRequest("$baseUrl/storage/v1/object/chat-images/$filePath", key)
                .header("x-upsert", "true")
                .post(jpegBytes.toRequestBody("image/jpeg".toMediaType()))
                .build()

            httpClient.newCall(uploadReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("图片上传失败(${resp.code}): $body")
            }

            val publicUrl = "$baseUrl/storage/v1/object/public/chat-images/$filePath"
            val payload = SendMessagePayload(
                room_id = roomId,
                sender_id = prefs.getSenderId(),
                sender_name = prefs.getNickname().ifBlank { "匿名" },
                msg_type = "image",
                image_url = publicUrl,
                reply_to = replyTo
            )
            postMessage(baseUrl, key, payload)
        }
    }

    @Serializable
    private data class ParseDouyinRequest(
        val action: String = "parse",
        val url: String = "",
        val aweme_id: String = ""
    )

    fun getCachedDouyinComments(urlOrText: String = "", awemeId: String = ""): CachedCommentsEntry? {
        return ShuyinCacheManager.getCachedComments(awemeId, urlOrText)
    }

    fun getCachedVideoMeta(urlOrText: String = "", awemeId: String = ""): DouyinMeta? {
        return ShuyinCacheManager.getCachedMeta(awemeId, urlOrText)?.meta
    }

    suspend fun fetchDouyinComments(
        urlOrText: String = "",
        awemeId: String = "",
        forceRefresh: Boolean = false
    ): Result<List<DouyinComment>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!forceRefresh) {
                val cached = ShuyinCacheManager.getCachedComments(awemeId, urlOrText)
                val ageMs = if (cached != null) System.currentTimeMillis() - cached.updatedAt else Long.MAX_VALUE
                // 24 小时内直接命中本地缓存，流畅优先不重复请求
                if (cached != null && ageMs < 24L * 60 * 60 * 1000) {
                    return@runCatching cached.comments
                }
            }
            val (baseUrl, key) = requireConfig()
            val payload = ParseDouyinRequest(
                action = "comments",
                url = urlOrText,
                aweme_id = awemeId
            )
            val req = baseRequest("$baseUrl/functions/v1/parse-douyin", key)
                .post(json.encodeToString(payload).toRequestBody(jsonMedia))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsed = runCatching {
                    json.decodeFromString<DouyinCommentsResponse>(body)
                }.getOrNull()
                if (!resp.isSuccessful || parsed == null || !parsed.ok) {
                    throw IllegalStateException(parsed?.error ?: "加载评论失败(${resp.code})")
                }
                ShuyinCacheManager.saveCachedComments(awemeId, urlOrText, parsed.comments)
                parsed.comments
            }
        }
    }

    suspend fun parseDouyin(urlOrText: String = "", awemeId: String = ""): Result<DouyinMeta> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val debounceKey = (urlOrText.trim() + "|" + awemeId.trim()).lowercase()
                val nowMs = System.currentTimeMillis()
                val lastMs = parseLastAtMs[debounceKey] ?: 0L
                if (debounceKey != "|" && nowMs - lastMs in 1..2000L) {
                    val cached = ShuyinCacheManager.getCachedMeta(awemeId, urlOrText)?.meta
                    if (cached != null && !cached.isExpiredSoon()) return@runCatching cached
                    throw IllegalStateException("操作太快，请 2 秒后再试")
                }
                parseLastAtMs[debounceKey] = nowMs

                val payload = ParseDouyinRequest(url = urlOrText, aweme_id = awemeId)
                val req = parseFunctionRequest(baseUrl, key)
                    .post(json.encodeToString(payload).toRequestBody(jsonMedia))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val parsed = runCatching {
                        json.decodeFromString<ParseDouyinResponse>(body)
                    }.getOrNull()

                    if (!resp.isSuccessful || parsed == null || !parsed.ok || parsed.data == null) {
                        val errMsg = parsed?.error ?: "解析服务异常(${resp.code})"
                        throw IllegalStateException(errMsg)
                    }
                    ShuyinCacheManager.saveCachedMeta(parsed.data)
                    parsed.data
                }
            }
        }

    suspend fun resolveFreshAudioMeta(meta: DouyinMeta): DouyinMeta {
        val latest = ShuyinCacheManager.getCachedMeta(meta.awemeId, meta.rawUrl)?.meta ?: meta
        if (!latest.isExpiredSoon() && latest.playUrl.isNotBlank()) return latest
        if (latest.rawUrl.isBlank() && latest.awemeId.isBlank()) return latest
        return parseDouyin(latest.rawUrl, latest.awemeId).getOrDefault(latest)
    }

    suspend fun sendDouyinMessage(
        roomId: String,
        urlOrText: String,
        note: String? = null,
        replyTo: ReplyMeta? = null
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, key) = requireConfig()
            val meta = parseDouyin(urlOrText = urlOrText).getOrThrow()
            val payload = SendMessagePayload(
                room_id = roomId,
                sender_id = prefs.getSenderId(),
                sender_name = prefs.getNickname().ifBlank { "匿名" },
                msg_type = "douyin",
                content = note?.trim()?.takeIf { it.isNotEmpty() },
                douyin_meta = meta,
                reply_to = replyTo
            )
            postMessage(baseUrl, key, payload)
        }
    }

    suspend fun fetchLatestRelease(platform: String = "android"): Result<AppRelease?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val req = baseRequest(
                    "$baseUrl/rest/v1/app_releases?platform=eq.$platform&order=version_code.desc&limit=1",
                    key
                ).get().build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("检查更新失败(${resp.code})")
                    val list = json.decodeFromString<List<AppRelease>>(body)
                    list.firstOrNull()
                }
            }
        }

    @Serializable
    private data class RoomMembersPayload(val p_room_id: String)

    suspend fun fetchRoomMembers(roomId: String): Result<List<RoomMember>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val req = baseRequest("$baseUrl/rest/v1/rpc/get_room_members", key)
                    .post(fullJson.encodeToString(RoomMembersPayload(roomId)).toRequestBody(jsonMedia))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("获取成员列表失败(${resp.code})")
                    json.decodeFromString<List<RoomMember>>(body)
                }
            }
        }

    fun getDownloadedApkIfReady(
        context: Context,
        versionName: String,
        expectedSizeBytes: Long = 0L
    ): File? {
        val dir = File(context.cacheDir, "apk_updates")
        val file = File(dir, "shuyin-v$versionName.apk")
        if (!file.exists() || !file.isFile) return null
        val len = file.length()
        val ok = if (expectedSizeBytes > 0L) len == expectedSizeBytes else len > 1_000_000L
        return if (ok) file else null
    }

    suspend fun downloadApkToCache(
        context: Context,
        apkUrl: String,
        versionName: String,
        expectedSizeBytes: Long = 0L,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            // 若该版本完整安装包已在本地，直接复用不再重复下载
            getDownloadedApkIfReady(context, versionName, expectedSizeBytes)?.let { existing ->
                onProgress(1f)
                return@runCatching existing
            }

            val dir = File(context.cacheDir, "apk_updates").apply { mkdirs() }
            val finalFile = File(dir, "shuyin-v$versionName.apk")
            // 清理其他旧版本 APK 与未完成的 .part 文件
            dir.listFiles()?.forEach { f ->
                if (f.name != finalFile.name) f.delete()
            }
            val partFile = File(dir, "shuyin-v$versionName.apk.part")
            if (partFile.exists()) partFile.delete()

            val dlClient = httpClient.newBuilder()
                .readTimeout(120, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder().url(apkUrl).get().build()
            dlClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("下载安装包失败(${resp.code})")
                val body = resp.body ?: throw IllegalStateException("安装包响应为空")
                val total = body.contentLength().takeIf { it > 0 } ?: expectedSizeBytes
                var downloaded = 0L
                body.byteStream().use { input ->
                    partFile.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (total > 0 && downloaded != total) {
                    partFile.delete()
                    throw IllegalStateException("下载被中断，请重试")
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                throw IllegalStateException("保存安装包失败")
            }
            onProgress(1f)
            finalFile
        }
    }

    data class MediaDownloadResult(
        val savedCount: Int,
        val summary: String,
        val refreshedMeta: DouyinMeta? = null
    )

    suspend fun saveImageToGallery(
        context: Context,
        imageUrl: String,
        headers: Map<String, String> = emptyMap()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ua = headers["User-Agent"]
                ?: "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 Version/17.5 Mobile/15E148 Safari/604.1"
            val referer = headers["Referer"]
                ?: if (imageUrl.contains("hdslb.com")) "https://www.bilibili.com/" else "https://www.douyin.com/"
            val req = Request.Builder()
                .url(imageUrl)
                .header("User-Agent", ua)
                .header("Referer", referer)
                .build()
            val bytes = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("下载图片失败(${resp.code})")
                resp.body?.bytes() ?: throw IllegalStateException("图片内容为空")
            }
            val fileName = "shuyin_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Shuyin")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法写入系统相册")
            runCatching {
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("无法打开相册输出流")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            }.onFailure {
                runCatching { resolver.delete(uri, null, null) }
            }.getOrThrow()
        }
    }

    suspend fun fetchLyrics(urlOrId: String): Result<NeteaseLyricsResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val payload = fullJson.encodeToString(
                    mapOf("action" to "lyrics", "aweme_id" to urlOrId, "url" to urlOrId)
                )
                val req = parseFunctionRequest(baseUrl, key)
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val parsed = runCatching {
                        json.decodeFromString<NeteaseLyricsResponse>(body)
                    }.getOrNull()
                    if (!resp.isSuccessful || parsed == null || !parsed.ok) {
                        throw IllegalStateException(parsed?.error ?: "歌词加载失败(${resp.code})")
                    }
                    parsed
                }
            }
        }

    suspend fun downloadDouyinMediaToGallery(
        context: Context,
        initialMeta: DouyinMeta
    ): Result<MediaDownloadResult> = withContext(Dispatchers.IO) {
        runCatching {
            val latestCached = ShuyinCacheManager.getCachedMeta(initialMeta.awemeId, initialMeta.rawUrl)?.meta
            var meta = latestCached ?: initialMeta
            var refreshedMeta: DouyinMeta? = null

            if (meta.isAudio) {
                if (meta.isExpiredSoon() && (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank())) {
                    val fresh = parseDouyin(meta.rawUrl, meta.awemeId).getOrNull()
                    if (fresh != null) {
                        meta = fresh
                        refreshedMeta = fresh
                    }
                }
                val attempt = runCatching {
                    val audioUrl = meta.playUrl.ifBlank { meta.musicUrl }
                    if (audioUrl.isBlank()) throw IllegalStateException("音频直链为空")
                    saveAudioToMusicDir(context, meta.copy(playUrl = audioUrl))
                }
                val fileName = attempt.getOrElse { firstErr ->
                    if (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank()) {
                        val refreshed = parseDouyin(meta.rawUrl, meta.awemeId).getOrThrow()
                        refreshedMeta = refreshed
                        if (refreshed.playUrl.isBlank()) throw firstErr
                        saveAudioToMusicDir(context, refreshed)
                    } else {
                        throw firstErr
                    }
                }
                MediaDownloadResult(
                    savedCount = 1,
                    summary = "已保存音乐到 Music/Shuyin/$fileName",
                    refreshedMeta = refreshedMeta
                )
            } else if (meta.isGallery) {
                val saveAttempt = runCatching {
                    meta.images.forEach { imgUrl ->
                        saveImageToGallery(context, imgUrl, meta.playHeaders).getOrThrow()
                    }
                    meta.images.size
                }
                val count = saveAttempt.getOrElse {
                    if (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank()) {
                        val refreshed = parseDouyin(meta.rawUrl, meta.awemeId).getOrThrow()
                        refreshedMeta = refreshed
                        refreshed.images.forEach { imgUrl ->
                            saveImageToGallery(context, imgUrl, refreshed.playHeaders).getOrThrow()
                        }
                        refreshed.images.size
                    } else {
                        throw it
                    }
                }
                MediaDownloadResult(
                    savedCount = count,
                    summary = "已保存 ${count} 张图片到相册 Pictures/Shuyin",
                    refreshedMeta = refreshedMeta
                )
            } else {
                val attempt = runCatching {
                    if (meta.playUrl.isBlank()) throw IllegalStateException("播放直链为空")
                    saveVideoUsingCacheDataSource(context, meta)
                }
                attempt.getOrElse { firstErr ->
                    if (meta.rawUrl.isNotBlank() || meta.awemeId.isNotBlank()) {
                        val refreshed = parseDouyin(meta.rawUrl, meta.awemeId).getOrThrow()
                        refreshedMeta = refreshed
                        if (refreshed.playUrl.isBlank()) throw firstErr
                        saveVideoUsingCacheDataSource(context, refreshed)
                    } else {
                        throw firstErr
                    }
                }
                MediaDownloadResult(
                    savedCount = 1,
                    summary = "已保存视频到系统相册 Movies/Shuyin",
                    refreshedMeta = refreshedMeta
                )
            }
        }
    }

    private fun saveAudioToMusicDir(context: Context, meta: DouyinMeta): String {
        val headers = meta.playHeaders.ifEmpty {
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                "Referer" to "https://music.163.com/"
            )
        }
        val safeTitle = meta.title
            .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
            .trim()
            .take(32)
            .ifBlank { "music" }
        val safeArtist = meta.author
            .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
            .trim()
            .take(20)
        val fileName = if (safeArtist.isNotBlank()) {
            "${safeTitle} - ${safeArtist}.mp3"
        } else {
            "${safeTitle}.mp3"
        }
        val reqBuilder = Request.Builder().url(meta.playUrl)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        val req = reqBuilder.build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("音乐下载失败(${resp.code})")
            }
            val ctype = resp.header("Content-Type").orEmpty().lowercase()
            if (ctype.contains("text/html") || resp.request.url.encodedPath.contains("/404")) {
                throw IllegalStateException("该歌曲为 VIP 或版权受限曲目，无法直接下载")
            }
            val body = resp.body ?: throw IllegalStateException("音频响应为空")
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.TITLE, meta.title.ifBlank { safeTitle })
                put(MediaStore.Audio.Media.ARTIST, meta.author.ifBlank { "未知歌手" })
                if (meta.album.isNotBlank()) {
                    put(MediaStore.Audio.Media.ALBUM, meta.album)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Shuyin")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建系统音乐文件")
            runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    body.byteStream().use { input ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                    }
                } ?: throw IllegalStateException("无法写入音乐文件")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, done, null, null)
                }
            }.onFailure {
                runCatching { resolver.delete(uri, null, null) }
            }.getOrThrow()
        }
        return fileName
    }

    @OptIn(UnstableApi::class)
    private fun saveVideoUsingCacheDataSource(context: Context, meta: DouyinMeta) {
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
        val safeTitle = meta.title
            .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
            .trim()
            .take(28)
            .ifBlank { "video" }
        val fileName = "shuyin_${safeTitle}_${System.currentTimeMillis()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Shuyin")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法创建系统相册视频文件")

        val dataSource = ShuyinCacheManager.createCachedDataSourceFactory(context, httpClient, headers)
            .createDataSource()
        val dataSpec = DataSpec.Builder()
            .setUri(meta.playUrl)
            .setKey(ShuyinCacheManager.stableVideoCacheKey(meta))
            .build()

        runCatching {
            dataSource.open(dataSpec)
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("无法写入相册输出流")
            out.use { stream ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = dataSource.read(buf, 0, buf.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    if (read > 0) stream.write(buf, 0, read)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        }.onFailure {
            runCatching { resolver.delete(uri, null, null) }
        }.also {
            runCatching { dataSource.close() }
        }.getOrThrow()
    }

    @Serializable
    private data class RecallPayload(
        val is_recalled: Boolean,
        val is_essence: Boolean
    )

    suspend fun recallMessage(roomId: String, messageId: String): Result<ChatMessage> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (baseUrl, key) = requireConfig()
                val req = baseRequest("$baseUrl/rest/v1/messages?id=eq.$messageId", key)
                    .header("Prefer", "return=representation")
                    .patch(fullJson.encodeToString(RecallPayload(is_recalled = true, is_essence = false)).toRequestBody(jsonMedia))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("撤回失败(${resp.code}): $body")
                    val list = json.decodeFromString<List<ChatMessage>>(body)
                    val updated = list.firstOrNull()
                        ?: getCachedMessages(roomId).firstOrNull { it.id == messageId }
                            ?.copy(isRecalled = true, isEssence = false)
                        ?: throw IllegalStateException("未找到该消息，请刷新后重试")
                    appendCachedMessage(roomId, updated)
                    updated
                }
            }
        }

    @Serializable
    private data class EssencePayload(
        val is_essence: Boolean,
        val essence_by: String
    )

    suspend fun toggleMessageEssence(
        roomId: String,
        messageId: String,
        essence: Boolean
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, key) = requireConfig()
            val nick = if (essence) prefs.getNickname().ifBlank { "匿名" } else ""
            val payload = EssencePayload(
                is_essence = essence,
                essence_by = nick
            )
            val req = baseRequest("$baseUrl/rest/v1/messages?id=eq.$messageId", key)
                .header("Prefer", "return=representation")
                .patch(fullJson.encodeToString(payload).toRequestBody(jsonMedia))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("操作精华失败(${resp.code}): $body")
                val list = json.decodeFromString<List<ChatMessage>>(body)
                val updated = list.firstOrNull()
                    ?: getCachedMessages(roomId).firstOrNull { it.id == messageId }
                        ?.copy(isEssence = essence, essenceBy = nick)
                    ?: throw IllegalStateException("未找到该消息，请刷新后重试")
                appendCachedMessage(roomId, updated)
                updated
            }
        }
    }

    private fun postMessage(
        baseUrl: String,
        key: String,
        payload: SendMessagePayload
    ): ChatMessage {
        val req = baseRequest("$baseUrl/rest/v1/messages", key)
            .header("Prefer", "return=representation")
            .post(json.encodeToString(payload).toRequestBody(jsonMedia))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("发送失败(${resp.code}): $body")
            return json.decodeFromString<List<ChatMessage>>(body).first()
        }
    }

    private fun compressImageUri(context: Context, uri: Uri): ByteArray {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取所选图片")
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: throw IllegalStateException("不支持的图片格式")

        val maxSide = 1280
        val scale = minOf(1f, maxSide.toFloat() / maxOf(original.width, original.height))
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                original,
                (original.width * scale).toInt().coerceAtLeast(1),
                (original.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            original
        }

        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (target !== original) target.recycle()
        original.recycle()
        return out.toByteArray()
    }

    fun subscribeRoomMessages(
        roomId: String,
        scope: CoroutineScope,
        onNewMessage: (ChatMessage) -> Unit
    ): () -> Unit {
        val config = runCatching { requireConfig() }.getOrNull() ?: return {}
        val (baseUrl, key) = config
        val wsUrl = baseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") +
            "/realtime/v1/websocket?apikey=$key&vsn=1.0.0"

        var heartbeatJob: Job? = null
        val topic = "realtime:public:messages:room_id=eq.$roomId"

        val ws = httpClient.newWebSocket(
            Request.Builder().url(wsUrl).build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val joinMsg = """
                        {
                          "topic": "$topic",
                          "event": "phx_join",
                          "payload": {
                            "config": {
                              "postgres_changes": [
                                {
                                  "event": "*",
                                  "schema": "public",
                                  "table": "messages",
                                  "filter": "room_id=eq.$roomId"
                                }
                              ]
                            }
                          },
                          "ref": "1"
                        }
                    """.trimIndent()
                    webSocket.send(joinMsg)

                    heartbeatJob = scope.launch(Dispatchers.IO) {
                        var ref = 2
                        while (isActive) {
                            delay(25_000)
                            val hb = """{"topic":"phoenix","event":"heartbeat","payload":{},"ref":"${ref++}"}"""
                            webSocket.send(hb)
                        }
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching {
                        val root = json.parseToJsonElement(text).jsonObject
                        val event = root["event"]?.jsonPrimitive?.content ?: return
                        if (event != "postgres_changes") return
                        val payload = root["payload"]?.jsonObject ?: return
                        val dataObj = payload["data"]?.jsonObject ?: return
                        val recordEl = dataObj["record"] ?: return
                        val msg = json.decodeFromJsonElement(ChatMessage.serializer(), recordEl)
                        onNewMessage(msg)
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    heartbeatJob?.cancel()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    heartbeatJob?.cancel()
                }
            }
        )

        return {
            heartbeatJob?.cancel()
            ws.close(1000, "leave_room")
        }
    }
}
