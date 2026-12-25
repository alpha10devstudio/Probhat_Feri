package com.alpha10.probhatferi.clipboard

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alpha10.probhatferi.data.ClipboardEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private val Context.clipboardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "probhat_feri_clipboard"
)

/**
 * Control Plane repository for PROBHAT FERI Clipboard.
 *
 * - Preferences DataStore holds ONLY lightweight metadata entries (`id`, 2-line `preview`,
 *   `charCount`, `lineCount`, `byteSize`, `contentHash`, `isExternalPayload`, `ts`, `pinned`).
 * - Large payloads (> [ClipboardPayloadStore.INLINE_THRESHOLD_CHARS]) are spilled to
 *   [ClipboardPayloadStore] (Data Plane) and never kept in DataStore or UI RecyclerView adapters.
 * - Legacy inline large entries are transparently migrated on first write with zero data loss.
 */
class ClipboardRepository(context: Context) {

    private val appContext = context.applicationContext
    private val payloadStore = ClipboardPayloadStore(appContext)

    private object Keys {
        val ENTRIES_JSON = stringPreferencesKey("clipboard_entries_json")
    }

    val entriesFlow: Flow<List<ClipboardEntry>> = appContext.clipboardDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            decodeEntries(prefs[Keys.ENTRIES_JSON])
                .sortedWith(
                    compareByDescending<ClipboardEntry> { it.isPinned }
                        .thenByDescending { it.timestampMs }
                )
        }

    suspend fun addClip(text: String, maxLimit: Int, autoDeleteHours: Int) {
        if (text.isBlank()) return
        val now = System.currentTimeMillis()
        val meta = withContext(Dispatchers.Default) {
            ClipboardPayloadStore.computeMetadata(text)
        }
        var removedExternalIds: List<String> = emptyList()

        withContext(Dispatchers.IO) {
            appContext.clipboardDataStore.edit { prefs ->
                val rawDecoded = decodeEntries(prefs[Keys.ENTRIES_JSON])
                val migrated = migrateLegacyLargeEntries(rawDecoded)
                val beforePrune = migrated
                val current = pruneExpiredEntries(migrated, autoDeleteHours, now).toMutableList()
                val prunedIds = computeRemovedExternalIds(beforePrune, current)

                val existing = current.firstOrNull { entry ->
                    if (entry.contentHash.isNotEmpty()) {
                        entry.contentHash == meta.contentHash
                    } else {
                        !entry.isExternalPayload && entry.text == text
                    }
                }
                val pinnedState = existing?.isPinned ?: false
                val targetId = existing?.id ?: UUID.randomUUID().toString()
                if (existing != null) {
                    current.removeAll { it.id == existing.id }
                }

                val spilledToDisk = if (meta.shouldSpillToDisk) {
                    val alreadyPresent = existing?.isExternalPayload == true && payloadStore.exists(targetId)
                    alreadyPresent || payloadStore.putPayload(targetId, text)
                } else {
                    if (existing?.isExternalPayload == true) {
                        payloadStore.deletePayload(targetId)
                    }
                    false
                }

                val entry = ClipboardEntry(
                    id = targetId,
                    text = if (spilledToDisk) "" else text,
                    timestampMs = now,
                    isPinned = pinnedState,
                    preview = meta.preview,
                    charCount = meta.charCount,
                    lineCount = meta.lineCount,
                    byteSize = meta.byteSize,
                    contentHash = meta.contentHash,
                    isExternalPayload = spilledToDisk
                )
                current.add(0, entry)

                // Pinned items are strictly preserved forever until unpinned; maxLimit caps Recent items.
                val pinned = current.filter { it.isPinned }
                val unpinned = current.filter { !it.isPinned }
                val result = pinned + unpinned.take(maxLimit.coerceAtLeast(1))

                val cappedIds = computeRemovedExternalIds(current, result)
                removedExternalIds = (prunedIds + cappedIds).distinct()
                prefs[Keys.ENTRIES_JSON] = encodeEntries(result)
            }
            if (removedExternalIds.isNotEmpty()) {
                payloadStore.deletePayloads(removedExternalIds)
            }
        }
    }

    suspend fun togglePin(id: String) {
        withContext(Dispatchers.IO) {
            appContext.clipboardDataStore.edit { prefs ->
                val updated = migrateLegacyLargeEntries(decodeEntries(prefs[Keys.ENTRIES_JSON]))
                    .map { entry ->
                        if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
                    }
                prefs[Keys.ENTRIES_JSON] = encodeEntries(updated)
            }
        }
    }

    /**
     * Deletes a single Recent (unpinned) clipboard item and its Data-Plane backing file.
     * Pinned items are strictly protected and cannot be deleted while pinned.
     */
    suspend fun deleteItem(id: String) {
        var removedExternalIds: List<String> = emptyList()
        withContext(Dispatchers.IO) {
            appContext.clipboardDataStore.edit { prefs ->
                val before = migrateLegacyLargeEntries(decodeEntries(prefs[Keys.ENTRIES_JSON]))
                val updated = before.filterNot { it.id == id && !it.isPinned }
                removedExternalIds = computeRemovedExternalIds(before, updated)
                prefs[Keys.ENTRIES_JSON] = encodeEntries(updated)
            }
            if (removedExternalIds.isNotEmpty()) {
                payloadStore.deletePayloads(removedExternalIds)
            }
        }
    }

    suspend fun clearUnpinned() {
        var removedExternalIds: List<String> = emptyList()
        withContext(Dispatchers.IO) {
            appContext.clipboardDataStore.edit { prefs ->
                val before = migrateLegacyLargeEntries(decodeEntries(prefs[Keys.ENTRIES_JSON]))
                val kept = before.filter { it.isPinned }
                removedExternalIds = computeRemovedExternalIds(before, kept)
                prefs[Keys.ENTRIES_JSON] = encodeEntries(kept)
            }
            if (removedExternalIds.isNotEmpty()) {
                payloadStore.deletePayloads(removedExternalIds)
            }
        }
    }

    suspend fun pruneExpiredNow(autoDeleteHours: Int) {
        var removedExternalIds: List<String> = emptyList()
        var activeExternalIds: Set<String> = emptySet()
        withContext(Dispatchers.IO) {
            appContext.clipboardDataStore.edit { prefs ->
                val raw = decodeEntries(prefs[Keys.ENTRIES_JSON])
                val migrated = migrateLegacyLargeEntries(raw)
                val cleaned = if (autoDeleteHours > 0) {
                    pruneExpiredEntries(migrated, autoDeleteHours, System.currentTimeMillis())
                } else {
                    migrated
                }
                removedExternalIds = computeRemovedExternalIds(migrated, cleaned)
                activeExternalIds = cleaned.filter { it.isExternalPayload }.mapTo(HashSet()) { it.id }
                if (cleaned != raw) {
                    prefs[Keys.ENTRIES_JSON] = encodeEntries(cleaned)
                }
            }
            if (removedExternalIds.isNotEmpty()) {
                payloadStore.deletePayloads(removedExternalIds)
            }
            payloadStore.pruneOrphans(activeExternalIds)
        }
    }

    /**
     * Streams a clipboard item's full payload in surrogate-safe chunks on [Dispatchers.IO].
     * Works identically for both inline and Data-Plane spilled entries.
     */
    suspend fun readPayloadChunks(
        entry: ClipboardEntry,
        chunkChars: Int = ClipboardPayloadStore.PASTE_CHUNK_CHARS
    ): List<String> = withContext(Dispatchers.IO) {
        if (!entry.isExternalPayload) {
            return@withContext ClipboardPayloadStore.splitIntoSurrogateSafeChunks(entry.text, chunkChars)
        }
        val chunks = ArrayList<String>(4)
        payloadStore.readPayloadChunks(entry.id, chunkChars) { chunk, _, _ ->
            chunks.add(chunk)
        }
        if (chunks.isNotEmpty()) chunks else ClipboardPayloadStore.splitIntoSurrogateSafeChunks(entry.text, chunkChars)
    }

    /**
     * Streams chunks directly to [onChunk] on [Dispatchers.IO] without buffering all chunks in a List.
     */
    suspend fun streamPayloadChunks(
        entry: ClipboardEntry,
        chunkChars: Int = ClipboardPayloadStore.PASTE_CHUNK_CHARS,
        onChunk: suspend (chunk: String, isFirst: Boolean, isLast: Boolean) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        if (!entry.isExternalPayload) {
            val parts = ClipboardPayloadStore.splitIntoSurrogateSafeChunks(entry.text, chunkChars)
            parts.forEachIndexed { idx, part ->
                onChunk(part, idx == 0, idx == parts.lastIndex)
            }
            return@withContext parts.isNotEmpty()
        }
        val collected = ArrayList<String>(4)
        val ok = payloadStore.readPayloadChunks(entry.id, chunkChars) { chunk, _, _ ->
            collected.add(chunk)
        }
        if (ok && collected.isNotEmpty()) {
            collected.forEachIndexed { idx, part ->
                onChunk(part, idx == 0, idx == collected.lastIndex)
            }
            true
        } else {
            false
        }
    }

    suspend fun resolveFallbackText(entry: ClipboardEntry): String? = withContext(Dispatchers.IO) {
        if (!entry.isExternalPayload) return@withContext entry.text.takeIf { it.isNotEmpty() }
        payloadStore.readPayloadFull(entry.id)
    }

    /**
     * One-shot transparent migration for pre-Data-Plane JSON entries whose raw text exceeds
     * [ClipboardPayloadStore.INLINE_THRESHOLD_CHARS]. Zero data is removed.
     */
    private fun migrateLegacyLargeEntries(entries: List<ClipboardEntry>): List<ClipboardEntry> {
        var changed = false
        val out = entries.map { entry ->
            if (!entry.isExternalPayload && entry.text.length > ClipboardPayloadStore.INLINE_THRESHOLD_CHARS) {
                val meta = ClipboardPayloadStore.computeMetadata(entry.text)
                if (payloadStore.putPayload(entry.id, entry.text)) {
                    changed = true
                    entry.copy(
                        text = "",
                        preview = meta.preview,
                        charCount = meta.charCount,
                        lineCount = meta.lineCount,
                        byteSize = meta.byteSize,
                        contentHash = meta.contentHash,
                        isExternalPayload = true
                    )
                } else {
                    entry
                }
            } else if (entry.preview.isEmpty() && entry.text.isNotEmpty() && entry.contentHash.isEmpty()) {
                val meta = ClipboardPayloadStore.computeMetadata(entry.text)
                changed = true
                entry.copy(
                    preview = meta.preview,
                    charCount = meta.charCount,
                    lineCount = meta.lineCount,
                    byteSize = meta.byteSize,
                    contentHash = meta.contentHash
                )
            } else {
                entry
            }
        }
        return if (changed) out else entries
    }

    private fun computeRemovedExternalIds(
        before: List<ClipboardEntry>,
        after: List<ClipboardEntry>
    ): List<String> {
        if (before.isEmpty()) return emptyList()
        val keptIds = after.mapTo(HashSet(after.size * 2)) { it.id }
        return before
            .filter { it.isExternalPayload && it.id !in keptIds }
            .map { it.id }
    }

    private fun decodeEntries(raw: String?): List<ClipboardEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.optString("id")
                    val isExternal = obj.optBoolean("ext", false)
                    val text = if (isExternal) "" else obj.optString("text")
                    val ts = obj.optLong("ts")
                    val pinned = obj.optBoolean("pinned", false)
                    val preview = obj.optString("preview", "")
                    val charCount = obj.optInt("chars", text.length)
                    val lineCount = obj.optInt("lines", 0)
                    val byteSize = obj.optLong("bytes", 0L)
                    val hash = obj.optString("hash", "")
                    val hasUsableRef = if (isExternal) {
                        id.isNotEmpty() && (preview.isNotEmpty() || charCount > 0)
                    } else {
                        id.isNotEmpty() && text.isNotEmpty()
                    }
                    if (hasUsableRef) {
                        add(
                            ClipboardEntry(
                                id = id,
                                text = text,
                                timestampMs = ts,
                                isPinned = pinned,
                                preview = preview,
                                charCount = charCount,
                                lineCount = lineCount,
                                byteSize = byteSize,
                                contentHash = hash,
                                isExternalPayload = isExternal
                            )
                        )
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
                if (item.isExternalPayload) {
                    put("ext", true)
                } else {
                    put("text", item.text)
                }
                put("ts", item.timestampMs)
                put("pinned", item.isPinned)
                if (item.preview.isNotEmpty()) put("preview", item.preview)
                if (item.charCount > 0) put("chars", item.charCount)
                if (item.lineCount > 0) put("lines", item.lineCount)
                if (item.byteSize > 0L) put("bytes", item.byteSize)
                if (item.contentHash.isNotEmpty()) put("hash", item.contentHash)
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
