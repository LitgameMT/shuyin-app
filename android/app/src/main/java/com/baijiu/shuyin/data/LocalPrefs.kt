package com.baijiu.shuyin.data

import android.content.Context
import com.baijiu.shuyin.BuildConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class LocalPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("shuyin_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun getCurrentUser(): AppUser? {
        val raw = prefs.getString("current_user", null) ?: return null
        return runCatching { json.decodeFromString<AppUser>(raw) }.getOrNull()
    }

    fun setCurrentUser(user: AppUser) {
        prefs.edit()
            .putString("current_user", json.encodeToString(user))
            .putString("sender_id", user.id)
            .putString("nickname", user.nickname)
            .apply()
    }

    fun logout() {
        prefs.edit()
            .remove("current_user")
            .remove("saved_rooms")
            .apply()
    }

    fun getSenderId(): String {
        getCurrentUser()?.id?.let { return it }
        val existing = prefs.getString("sender_id", null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("sender_id", created).apply()
        return created
    }

    fun getNickname(): String {
        return getCurrentUser()?.nickname ?: (prefs.getString("nickname", "") ?: "")
    }

    fun setNickname(name: String) {
        val trimmed = name.trim()
        val cur = getCurrentUser()
        if (cur != null) {
            setCurrentUser(cur.copy(nickname = trimmed))
        } else {
            prefs.edit().putString("nickname", trimmed).apply()
        }
    }

    fun getSupabaseUrl(): String {
        val custom = prefs.getString("supabase_url", "")?.trim().orEmpty()
        return custom.ifEmpty { BuildConfig.SUPABASE_URL }.trimEnd('/')
    }

    fun getSupabaseAnonKey(): String {
        val custom = prefs.getString("supabase_anon_key", "")?.trim().orEmpty()
        return custom.ifEmpty { BuildConfig.SUPABASE_ANON_KEY }
    }

    fun setSupabaseConfig(url: String, anonKey: String) {
        prefs.edit()
            .putString("supabase_url", url.trim().trimEnd('/'))
            .putString("supabase_anon_key", anonKey.trim())
            .apply()
    }

    fun isConfigured(): Boolean {
        return getSupabaseUrl().startsWith("http") && getSupabaseAnonKey().isNotBlank()
    }

    fun getSavedRooms(): List<Room> {
        val raw = prefs.getString("saved_rooms", null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Room>>(raw) }.getOrDefault(emptyList())
    }

    fun setSavedRooms(rooms: List<Room>) {
        prefs.edit().putString("saved_rooms", json.encodeToString(rooms)).apply()
    }

    fun saveRoom(room: Room) {
        val list = getSavedRooms().filterNot { it.id == room.id }.toMutableList()
        list.add(0, room)
        setSavedRooms(list)
    }

    fun removeRoom(roomId: String) {
        val list = getSavedRooms().filterNot { it.id == roomId }
        setSavedRooms(list)
    }

    fun getLastIgnoredClipboard(): String = prefs.getString("last_clipboard", "") ?: ""

    fun setLastIgnoredClipboard(url: String) {
        prefs.edit().putString("last_clipboard", url).apply()
    }

    fun getLastSeenVersionCode(): Int = prefs.getInt("last_seen_version_code", 0)

    fun setLastSeenVersionCode(versionCode: Int) {
        prefs.edit().putInt("last_seen_version_code", versionCode).apply()
    }

    fun getSkippedUpdateVersionCode(): Int = prefs.getInt("skipped_update_version_code", 0)

    fun setSkippedUpdateVersionCode(versionCode: Int) {
        prefs.edit().putInt("skipped_update_version_code", versionCode).apply()
    }

    fun isMusicBackgroundPlayEnabled(): Boolean = prefs.getBoolean("music_bg_play", true)

    fun setMusicBackgroundPlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("music_bg_play", enabled).apply()
    }

    fun getMusicGateKey(): String = prefs.getString("music_gate_key", "")?.trim().orEmpty()

    fun setMusicGateKey(key: String) {
        prefs.edit().putString("music_gate_key", key.trim()).apply()
    }

    // ---- 视频 / 音频下载目录设置 ----

    fun getVideoDownloadMode(): String = prefs.getString("video_dl_mode", "preset") ?: "preset"

    fun getVideoDownloadRelativePath(): String =
        prefs.getString("video_dl_rel_path", DEFAULT_VIDEO_DIR)?.trim()?.trim('/')?.ifBlank { DEFAULT_VIDEO_DIR }
            ?: DEFAULT_VIDEO_DIR

    fun getVideoDownloadTreeUri(): String = prefs.getString("video_dl_tree_uri", "")?.trim().orEmpty()

    fun setVideoDownloadPreset(relativePath: String) {
        val clean = relativePath.trim().trim('/').ifBlank { DEFAULT_VIDEO_DIR }
        prefs.edit()
            .putString("video_dl_mode", "preset")
            .putString("video_dl_rel_path", clean)
            .remove("video_dl_tree_uri")
            .apply()
    }

    fun setVideoDownloadTreeUri(uriString: String) {
        prefs.edit()
            .putString("video_dl_mode", "saf")
            .putString("video_dl_tree_uri", uriString.trim())
            .apply()
    }

    fun getVideoDownloadDisplayPath(): String {
        val tree = getVideoDownloadTreeUri()
        if (getVideoDownloadMode() == "saf" && tree.isNotBlank()) {
            return formatSafTreeDisplay(tree)
        }
        return getVideoDownloadRelativePath()
    }

    fun getAudioDownloadMode(): String = prefs.getString("audio_dl_mode", "preset") ?: "preset"

    fun getAudioDownloadRelativePath(): String =
        prefs.getString("audio_dl_rel_path", DEFAULT_AUDIO_DIR)?.trim()?.trim('/')?.ifBlank { DEFAULT_AUDIO_DIR }
            ?: DEFAULT_AUDIO_DIR

    fun getAudioDownloadTreeUri(): String = prefs.getString("audio_dl_tree_uri", "")?.trim().orEmpty()

    fun setAudioDownloadPreset(relativePath: String) {
        val clean = relativePath.trim().trim('/').ifBlank { DEFAULT_AUDIO_DIR }
        prefs.edit()
            .putString("audio_dl_mode", "preset")
            .putString("audio_dl_rel_path", clean)
            .remove("audio_dl_tree_uri")
            .apply()
    }

    fun setAudioDownloadTreeUri(uriString: String) {
        prefs.edit()
            .putString("audio_dl_mode", "saf")
            .putString("audio_dl_tree_uri", uriString.trim())
            .apply()
    }

    fun getAudioDownloadDisplayPath(): String {
        val tree = getAudioDownloadTreeUri()
        if (getAudioDownloadMode() == "saf" && tree.isNotBlank()) {
            return formatSafTreeDisplay(tree)
        }
        return getAudioDownloadRelativePath()
    }

    companion object {
        const val DEFAULT_VIDEO_DIR = "Movies/Shuyin"
        const val DEFAULT_AUDIO_DIR = "Music/Shuyin"

        fun formatSafTreeDisplay(uriString: String): String {
            return runCatching {
                val decoded = java.net.URLDecoder.decode(uriString, "UTF-8")
                val marker = "/tree/"
                val idx = decoded.indexOf(marker)
                if (idx >= 0) {
                    val docId = decoded.substring(idx + marker.length)
                    when {
                        docId.startsWith("primary:") -> "内部存储/" + docId.removePrefix("primary:")
                        docId.contains(":") -> {
                            val parts = docId.split(":", limit = 2)
                            "存储卡(${parts[0]})/" + parts[1]
                        }
                        else -> docId
                    }
                } else {
                    decoded
                }
            }.getOrDefault(uriString)
        }
    }
}
