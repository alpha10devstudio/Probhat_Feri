package com.alpha10.probhatferi.clipboard

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alpha10.probhatferi.data.ClipboardEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private val Context.clipboardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "probhat_feri_clipboard"
)

class ClipboardRepository(private val context: Context) {

    private object Keys {
        val ENTRIES_JSON = stringPreferencesKey("clipboard_entries_json")
    }

    val entriesFlow: Flow<List<ClipboardEntry>> = context.clipboardDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            decodeEntries(prefs[Keys.ENTRIES_JSON])
                .sortedWith(compareByDescending<ClipboardEntry> { it.isPinned }.thenByDescending { it.timestampMs })
        }

    suspend fun addClip(text: String, maxLimit: Int, autoDeleteHours: Int) {
        if (text.isBlank()) return
        val now = System.currentTimeMillis()
        context.clipboardDataStore.edit { prefs ->
            val current = pruneExpiredEntries(decodeEntries(prefs[Keys.ENTRIES_JSON]), autoDeleteHours, now)
                .toMutableList()

            val existing = current.firstOrNull { it.text == text }
            val pinnedState = existing?.isPinned ?: false
            current.removeAll { it.text == text }
            current.add(
                0,
                ClipboardEntry(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    text = text,
                    timestampMs = now,
                    isPinned = pinnedState
                )
            )

            // Pinned items are strictly preserved forever until unpinned; maxLimit caps Recent items.
            val pinned = current.filter { it.isPinned }
            val unpinned = current.filter { !it.isPinned }
            val result = pinned + unpinned.take(maxLimit.coerceAtLeast(1))
            prefs[Keys.ENTRIES_JSON] = encodeEntries(result)
        }
    }

    suspend fun togglePin(id: String) {
        context.clipboardDataStore.edit { prefs ->
            val updated = decodeEntries(prefs[Keys.ENTRIES_JSON]).map { entry ->
                if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
            }
            prefs[Keys.ENTRIES_JSON] = encodeEntries(updated)
        }
    }

    /**
     * Deletes a single Recent (unpinned) clipboard item.
     * Pinned items are strictly protected and cannot be deleted while pinned.
     */
    suspend fun deleteItem(id: String) {
        context.clipboardDataStore.edit { prefs ->
            val updated = decodeEntries(prefs[Keys.ENTRIES_JSON])
                .filterNot { it.id == id && !it.isPinned }
            prefs[Keys.ENTRIES_JSON] = encodeEntries(updated)
        }
    }

    suspend fun clearUnpinned() {
        context.clipboardDataStore.edit { prefs ->
            val kept = decodeEntries(prefs[Keys.ENTRIES_JSON]).filter { it.isPinned }
            prefs[Keys.ENTRIES_JSON] = encodeEntries(kept)
        }
    }

    suspend fun pruneExpiredNow(autoDeleteHours: Int) {
        if (autoDeleteHours <= 0) return
        val now = System.currentTimeMillis()
        context.clipboardDataStore.edit { prefs ->
            val cleaned = pruneExpiredEntries(decodeEntries(prefs[Keys.ENTRIES_JSON]), autoDeleteHours, now)
            prefs[Keys.ENTRIES_JSON] = encodeEntries(cleaned)
        }
    }

    private fun decodeEntries(raw: String?): List<ClipboardEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id")
                    val text = obj.optString("text")
                    val ts = obj.optLong("ts")
                    val pinned = obj.optBoolean("pinned", false)
                    if (id.isNotEmpty() && text.isNotEmpty()) {
                        add(ClipboardEntry(id, text, ts, pinned))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeEntries(items: List<ClipboardEntry>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("ts", item.timestampMs)
                put("pinned", item.isPinned)
            })
        }
        return arr.toString()
    }

    companion object {
        fun pruneExpiredEntries(
            items: List<ClipboardEntry>,
            autoDeleteHours: Int,
            nowMs: Long
        ): List<ClipboardEntry> {
            if (autoDeleteHours <= 0) return items
            val maxAgeMs = autoDeleteHours.toLong() * 3600_000L
            return items.filter { it.isPinned || (nowMs - it.timestampMs) <= maxAgeMs }
        }
    }
}
