package com.baijiu.shuyin.data

import android.content.Context
import com.baijiu.shuyin.BuildConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class LocalPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("shuyin_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun getSenderId(): String {
        val existing = prefs.getString("sender_id", null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("sender_id", created).apply()
        return created
    }

    fun getNickname(): String = prefs.getString("nickname", "") ?: ""

    fun setNickname(name: String) {
        prefs.edit().putString("nickname", name.trim()).apply()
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

    fun saveRoom(room: Room) {
        val list = getSavedRooms().filterNot { it.id == room.id }.toMutableList()
        list.add(0, room)
        prefs.edit().putString("saved_rooms", json.encodeToString(list)).apply()
    }

    fun removeRoom(roomId: String) {
        val list = getSavedRooms().filterNot { it.id == roomId }
        prefs.edit().putString("saved_rooms", json.encodeToString(list)).apply()
    }

    fun getLastIgnoredClipboard(): String = prefs.getString("last_clipboard", "") ?: ""

    fun setLastIgnoredClipboard(url: String) {
        prefs.edit().putString("last_clipboard", url).apply()
    }
}
