package com.alpha10.probhatferi.layout.shadhin

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Thread-safe, crash-safe persistent store for স্বাধীন বাংলা custom layouts.
 * Stores layouts in a dedicated internal JSON file so existing DataStore settings,
 * Original layout, and নবপল্লব Beta layout are never disturbed.
 */
object ShadhinBanglaRepository {

    private const val TAG = "ShadhinBanglaRepo"
    private const val FILE_NAME = "shadhin_bangla_layouts.json"
    private const val TEMP_FILE_NAME = "shadhin_bangla_layouts.json.tmp"

    private val lock = Any()

    @Volatile
    private var loaded = false

    @Volatile
    private var storageFile: File? = null

    @Volatile
    private var cachedLayouts: List<CustomBanglaLayout> = emptyList()

    private val _layoutsFlow = MutableStateFlow<List<CustomBanglaLayout>>(emptyList())
    val layoutsFlow: StateFlow<List<CustomBanglaLayout>> = _layoutsFlow.asStateFlow()

    fun ensureLoaded(context: Context) {
        if (loaded && storageFile != null) return
        synchronized(lock) {
            if (loaded && storageFile != null) return
            val file = File(context.applicationContext.filesDir, FILE_NAME)
            storageFile = file
            val decoded = if (file.exists()) {
                runCatching {
                    ShadhinBanglaCodec.decodeList(file.readText(Charsets.UTF_8))
                }.onFailure { err ->
                    Log.w(TAG, "Failed to read স্বাধীন বাংলা layouts; starting fresh", err)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            cachedLayouts = decoded
            _layoutsFlow.value = decoded
            loaded = true
        }
    }

    fun getAll(): List<CustomBanglaLayout> = cachedLayouts

    fun getById(id: String?): CustomBanglaLayout? {
        if (id.isNullOrBlank()) return null
        return cachedLayouts.firstOrNull { it.id == id }
    }

    fun createNewDraft(): CustomBanglaLayout {
        val nextName = ShadhinBanglaNaming.nextAutoName(cachedLayouts.map { it.name })
        return ShadhinBanglaDefaults.createStarterLayout(
            id = ShadhinBanglaDefaults.generateId(),
            name = nextName
        )
    }

    fun saveLayout(context: Context, layout: CustomBanglaLayout): CustomBanglaLayout {
        ensureLoaded(context)
        val cleanName = layout.name.trim().ifEmpty {
            ShadhinBanglaNaming.nextAutoName(
                cachedLayouts.filterNot { it.id == layout.id }.map { it.name }
            )
        }
        val toSave = layout.copy(name = cleanName, updatedAtMs = System.currentTimeMillis())
        synchronized(lock) {
            val next = cachedLayouts.toMutableList()
            val existingIdx = next.indexOfFirst { it.id == toSave.id }
            if (existingIdx >= 0) {
                next[existingIdx] = toSave
            } else {
                next.add(toSave)
            }
            persistLocked(next)
        }
        return toSave
    }

    fun renameLayout(context: Context, id: String, newName: String): Boolean {
        ensureLoaded(context)
        val cleaned = newName.trim()
        if (cleaned.isEmpty()) return false
        synchronized(lock) {
            val idx = cachedLayouts.indexOfFirst { it.id == id }
            if (idx < 0) return false
            val next = cachedLayouts.toMutableList()
            next[idx] = next[idx].copy(name = cleaned, updatedAtMs = System.currentTimeMillis())
            persistLocked(next)
            return true
        }
    }

    fun deleteLayout(context: Context, id: String): Boolean {
        ensureLoaded(context)
        synchronized(lock) {
            val next = cachedLayouts.filterNot { it.id == id }
            if (next.size == cachedLayouts.size) return false
            persistLocked(next)
            return true
        }
    }

    private fun persistLocked(next: List<CustomBanglaLayout>) {
        cachedLayouts = next
        _layoutsFlow.value = next
        val target = storageFile ?: return
        runCatching {
            val parent = target.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val temp = File(parent, TEMP_FILE_NAME)
            temp.writeText(ShadhinBanglaCodec.encodeList(next), Charsets.UTF_8)
            if (target.exists() && !temp.renameTo(target)) {
                target.writeText(ShadhinBanglaCodec.encodeList(next), Charsets.UTF_8)
                temp.delete()
            } else if (!target.exists()) {
                temp.renameTo(target)
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to persist স্বাধীন বাংলা layouts", err)
        }
    }

    internal fun setLayoutsForTest(layouts: List<CustomBanglaLayout>) {
        synchronized(lock) {
            cachedLayouts = layouts
            _layoutsFlow.value = layouts
            loaded = true
        }
    }

    internal fun resetForTest() {
        synchronized(lock) {
            cachedLayouts = emptyList()
            _layoutsFlow.value = emptyList()
            storageFile = null
            loaded = false
        }
    }
}
