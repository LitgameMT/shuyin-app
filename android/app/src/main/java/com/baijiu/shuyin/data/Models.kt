package com.baijiu.shuyin.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppUser(
    val id: String,
    val username: String,
    val nickname: String
)

@Serializable
data class AuthRpcResponse(
    val ok: Boolean = false,
    val user: AppUser? = null,
    val error: String? = null
)

@Serializable
data class Room(
    val id: String,
    val code: String,
    val name: String,
    @SerialName("created_by") val createdBy: String = "",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class RoomMember(
    val id: String = "",
    val username: String = "",
    val nickname: String = "匿名"
)

@Serializable
data class DouyinMeta(
    @SerialName("aweme_id") val awemeId: String = "",
    @SerialName("raw_url") val rawUrl: String = "",
    val title: String = "无标题作品",
    val author: String = "未知作者",
    @SerialName("author_avatar") val authorAvatar: String = "",
    @SerialName("publish_time") val publishTime: String = "",
    val album: String = "",
    @SerialName("digg_count") val diggCount: Long = 0L,
    @SerialName("comment_count") val commentCount: Long = 0L,
    @SerialName("collect_count") val collectCount: Long = 0L,
    @SerialName("share_count") val shareCount: Long = 0L,
    @SerialName("cover_url") val coverUrl: String = "",
    @SerialName("media_type") val mediaType: String = "video", // "video" | "gallery" | "audio"
    @SerialName("play_url") val playUrl: String = "",
    @SerialName("backup_play_urls") val backupPlayUrls: List<String> = emptyList(),
    val images: List<String> = emptyList(),
    @SerialName("music_url") val musicUrl: String = "",
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("is_trial") val isTrial: Boolean = false,
    @SerialName("expires_at") val expiresAt: Long = 0L,
    val bitrate: Int = 0,
    @SerialName("file_size") val fileSize: Long = 0L,
    val level: String = "",
    @SerialName("host_switched") val hostSwitched: Boolean = false,
    @SerialName("play_headers") val playHeaders: Map<String, String> = emptyMap(),
    @SerialName("parsed_at") val parsedAt: String = ""
) {
    val isGallery: Boolean get() = mediaType == "gallery" && images.isNotEmpty()
    val isAudio: Boolean get() = mediaType == "audio"
    val isNeteaseMusic: Boolean
        get() = isAudio || rawUrl.contains("music.163.com", ignoreCase = true) || awemeId.startsWith("ncm_")

    fun isExpiredSoon(bufferSec: Long = 60L): Boolean {
        if (expiresAt <= 0L) return false
        val nowSec = System.currentTimeMillis() / 1000L
        return nowSec >= (expiresAt - bufferSec)
    }

    fun directMediaUrl(): String {
        if (isGallery) return images.joinToString("\n")
        return playUrl.ifBlank { backupPlayUrls.firstOrNull().orEmpty() }
    }
}

@Serializable
data class ReplyMeta(
    val id: String = "",
    @SerialName("sender_name") val senderName: String = "",
    @SerialName("msg_type") val msgType: String = "text",
    val preview: String = ""
)

@Serializable
data class ChatMessage(
    val id: String = "",
    @SerialName("room_id") val roomId: String = "",
    @SerialName("sender_id") val senderId: String = "",
    @SerialName("sender_name") val senderName: String = "",
    @SerialName("msg_type") val msgType: String = "text", // "text" | "image" | "douyin"
    val content: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("douyin_meta") val douyinMeta: DouyinMeta? = null,
    @SerialName("reply_to") val replyTo: ReplyMeta? = null,
    @SerialName("is_essence") val isEssence: Boolean = false,
    @SerialName("essence_by") val essenceBy: String = "",
    @SerialName("is_recalled") val isRecalled: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
) {
    fun toReplyMeta(): ReplyMeta {
        val text = when (msgType) {
            "douyin" -> when {
                douyinMeta?.isAudio == true -> "[音乐] " + (douyinMeta.title.take(36).ifBlank { "网易云歌曲" })
                else -> "[视频] " + (douyinMeta?.title?.take(36) ?: "抖音作品")
            }
            "image" -> "[图片]"
            else -> content.orEmpty().take(50)
        }
        return ReplyMeta(
            id = id,
            senderName = senderName.ifBlank { "匿名" },
            msgType = msgType,
            preview = text
        )
    }
}

data class PlayerEntry(
    val meta: DouyinMeta,
    val replyMeta: ReplyMeta? = null
)

data class PlayerPlaylist(
    val entries: List<PlayerEntry>,
    val initialIndex: Int = 0,
    val roomId: String? = null
)

@Serializable
data class ParseDouyinResponse(
    val ok: Boolean = false,
    val data: DouyinMeta? = null,
    val error: String? = null
)

@Serializable
data class DouyinComment(
    val cid: String = "",
    val text: String = "",
    val nickname: String = "匿名用户",
    val avatar: String = "",
    @SerialName("digg_count") val diggCount: Int = 0,
    @SerialName("ip_label") val ipLabel: String = "",
    @SerialName("reply_total") val replyTotal: Int = 0
)

@Serializable
data class DouyinCommentsResponse(
    val ok: Boolean = false,
    val comments: List<DouyinComment> = emptyList(),
    val error: String? = null
)

@Serializable
data class AppRelease(
    val id: String = "",
    val platform: String = "android",
    @SerialName("version_code") val versionCode: Int = 0,
    @SerialName("version_name") val versionName: String = "",
    val title: String = "",
    @SerialName("release_notes") val releaseNotes: List<String> = emptyList(),
    @SerialName("apk_url") val apkUrl: String = "",
    @SerialName("github_url") val githubUrl: String = "",
    @SerialName("file_size_bytes") val fileSizeBytes: Long = 0L,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class NeteaseLyricsResponse(
    val ok: Boolean = false,
    @SerialName("aweme_id") val awemeId: String = "",
    val lyrics: String = "",
    val tlyric: String = "",
    val error: String? = null
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val trans: String = ""
)

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

    private fun parseMap(raw: String): List<Pair<Long, String>> {
        if (raw.isBlank()) return emptyList()
        val out = mutableListOf<Pair<Long, String>>()
        for (rawLine in raw.lines()) {
            val matches = lineRegex.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val text = rawLine.replace(lineRegex, "").trim()
            if (text.isEmpty()) continue
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    3 -> fracRaw.toLong()
                    else -> 0L
                }
                out.add((min * 60_000L + sec * 1_000L + ms) to text)
            }
        }
        return out.sortedBy { it.first }
    }

    fun parse(raw: String, trans: String = ""): List<LyricLine> {
        val main = parseMap(raw)
        if (main.isEmpty()) return emptyList()
        val tMap = parseMap(trans).associate { (it.first / 100L) to it.second }
        return main.map { (time, text) ->
            LyricLine(timeMs = time, text = text, trans = tMap[time / 100L].orEmpty())
        }
    }
}

object DouyinLinkDetector {
    private val regex = Regex(
        """https?://[^\s"'<>]*(?:douyin\.com|iesdouyin\.com|bilibili\.com|b23\.tv|music\.163\.com|163cn\.tv)[^\s"'<>]*""",
        RegexOption.IGNORE_CASE
    )
    private val bvRegex = Regex("""\bBV[0-9A-Za-z]{10}\b""")

    fun extractUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = regex.find(text)
        if (match != null) {
            return match.value.trimEnd('，', '。', '！', '？', '、', '）', '】', '》', ')', ']')
        }
        val bv = bvRegex.find(text)
        if (bv != null) {
            return "https://www.bilibili.com/video/${bv.value}"
        }
        return null
    }

    fun containsDouyinLink(text: String?): Boolean = extractUrl(text) != null
}

object MessageTimeFormatter {
    private val timeFmt = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    private val monthDayFmt = java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")
    private val yearFmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val dividerMonthDayFmt = java.time.format.DateTimeFormatter.ofPattern("M月d日 HH:mm")
    private val dividerYearFmt = java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")
    private val fullFmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun parseToLocal(iso: String?): java.time.ZonedDateTime? {
        val raw = iso?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val zone = java.time.ZoneId.systemDefault()
        return runCatching {
            java.time.OffsetDateTime.parse(raw).atZoneSameInstant(zone)
        }.getOrElse {
            runCatching {
                java.time.Instant.parse(raw).atZone(zone)
            }.getOrNull()
        }
    }

    fun formatShort(iso: String?): String {
        val dt = parseToLocal(iso) ?: return ""
        val now = java.time.ZonedDateTime.now()
        val today = now.toLocalDate()
        return when {
            dt.toLocalDate() == today -> dt.format(timeFmt)
            dt.toLocalDate() == today.minusDays(1) -> "昨天 ${dt.format(timeFmt)}"
            dt.year == now.year -> dt.format(monthDayFmt)
            else -> dt.format(yearFmt)
        }
    }

    fun formatDivider(iso: String?): String {
        val dt = parseToLocal(iso) ?: return ""
        val now = java.time.ZonedDateTime.now()
        val today = now.toLocalDate()
        return when {
            dt.toLocalDate() == today -> dt.format(timeFmt)
            dt.toLocalDate() == today.minusDays(1) -> "昨天 ${dt.format(timeFmt)}"
            dt.year == now.year -> dt.format(dividerMonthDayFmt)
            else -> dt.format(dividerYearFmt)
        }
    }

    fun formatFull(iso: String?): String {
        val dt = parseToLocal(iso) ?: return ""
        return dt.format(fullFmt)
    }

    fun shouldShowDivider(prevIso: String?, currIso: String?): Boolean {
        val curr = parseToLocal(currIso) ?: return false
        val prev = parseToLocal(prevIso) ?: return true
        if (prev.toLocalDate() != curr.toLocalDate()) return true
        val diffSeconds = kotlin.math.abs(java.time.Duration.between(prev, curr).seconds)
        return diffSeconds >= 5 * 60L
    }
}
