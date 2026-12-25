package com.alpha10.probhatferi.clipboard

import android.content.Context
import android.util.LruCache
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.security.MessageDigest
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * Data Plane storage for PROBHAT FERI Clipboard.
 *
 * Separates heavy payloads (e.g. 4,000–5,000+ line code blocks) from the lightweight
 * Control Plane metadata kept in Preferences DataStore and RecyclerView adapters.
 *
 * - Tier 1 (Hot Memory LRU): Bounded byte-weighted cache (2 MB total, <= 64 KB per entry)
 *   for instant pasting of frequent clips without thrashing RAM.
 * - Tier 2 (Atomic Disk Spill): UTF-8 chunked files under `filesDir/clipboard_payloads/<clip_id>.txt`.
 * - Pure JVM helpers ([computeMetadata], [splitIntoSurrogateSafeChunks]) are Android-free
 *   so they run identically in JVM unit tests and runtime.
 */
class ClipboardPayloadStore(context: Context) {

    data class PayloadMetadata(
        val preview: String,
        val charCount: Int,
        val lineCount: Int,
        val byteSize: Long,
        val contentHash: String,
        val shouldSpillToDisk: Boolean
    )

    private val appContext = context.applicationContext
    private val payloadDir: File = File(appContext.filesDir, PAYLOAD_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }
    private val rwLock = ReentrantReadWriteLock()

    private val memoryCache = object : LruCache<String, String>(MAX_MEMORY_CACHE_BYTES) {
        override fun sizeOf(key: String, value: String): Int {
            // Approximate UTF-16 heap cost in bytes (clamped to Int.MAX_VALUE / 2 safely)
            val est = value.length.toLong() * 2L
            return est.coerceIn(1L, MAX_CACHEABLE_ENTRY_BYTES.toLong()).toInt()
        }
    }

    /**
     * Atomically writes a large clip payload to disk under [clipId] using 32 KB streaming chunks.
     * Must be called off the main thread.
     */
    fun putPayload(clipId: String, text: String): Boolean {
        val safeId = sanitizeClipId(clipId) ?: return false
        val targetFile = fileForSafeId(safeId)
        val tmpFile = File(payloadDir, "$safeId.tmp")

        val ok = rwLock.write {
            runCatching {
                if (!payloadDir.exists()) payloadDir.mkdirs()
                BufferedWriter(
                    OutputStreamWriter(FileOutputStream(tmpFile), Charsets.UTF_8),
                    IO_CHUNK_CHARS
                ).use { writer ->
                    var offset = 0
                    val len = text.length
                    while (offset < len) {
                        val end = minOf(offset + IO_CHUNK_CHARS, len)
                        writer.write(text, offset, end - offset)
                        offset = end
                    }
                    writer.flush()
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    // Fallback copy when rename across edge filesystems fails
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                cacheIfSmallEnough(safeId, text)
                true
            }.getOrElse {
                runCatching { if (tmpFile.exists()) tmpFile.delete() }
                false
            }
        }
        return ok
    }

    /**
     * Reads a payload in surrogate-safe chunks without allocating a single giant contiguous String
     * for very large files. Must be called off the main thread.
     */
    fun readPayloadChunks(
        clipId: String,
        chunkChars: Int = PASTE_CHUNK_CHARS,
        onChunk: (chunk: String, isFirst: Boolean, isLast: Boolean) -> Unit
    ): Boolean {
        val safeId = sanitizeClipId(clipId) ?: return false
        val safeChunkSize = chunkChars.coerceIn(1024, 32_768)

        // Fast Tier-1 cache hit
        val cached = memoryCache.get(safeId)
        if (cached != null) {
            val chunks = splitIntoSurrogateSafeChunks(cached, safeChunkSize)
            chunks.forEachIndexed { idx, part ->
                onChunk(part, idx == 0, idx == chunks.lastIndex)
            }
            return chunks.isNotEmpty()
        }

        // Tier-2 chunked streaming disk read
        return rwLock.read {
            val file = fileForSafeId(safeId)
            if (!file.exists() || !file.isFile) return@read false
            runCatching {
                BufferedReader(
                    InputStreamReader(FileInputStream(file), Charsets.UTF_8),
                    safeChunkSize
                ).use { reader ->
                    val buffer = CharArray(safeChunkSize)
                    var carryChar: Char? = null
                    var pendingChunk: String? = null
                    var emittedAny = false

                    while (true) {
                        val read = reader.read(buffer)
                        if (read <= 0) break

                        val sb = StringBuilder(read + 1)
                        carryChar?.let {
                            sb.append(it)
                            carryChar = null
                        }
                        sb.append(buffer, 0, read)

                        // Never split a UTF-16 surrogate pair or CRLF across chunk boundaries
                        if (sb.isNotEmpty()) {
                            val last = sb[sb.length - 1]
                            if (Character.isHighSurrogate(last) || last == '\r') {
                                carryChar = last
                                sb.deleteCharAt(sb.length - 1)
                            }
                        }

                        if (sb.isEmpty()) continue
                        val current = sb.toString()
                        pendingChunk?.let { prev ->
                            onChunk(prev, !emittedAny, false)
                            emittedAny = true
                        }
                        pendingChunk = current
                    }

                    carryChar?.let { tail ->
                        pendingChunk = (pendingChunk ?: "") + tail
                    }

                    pendingChunk?.let { lastChunk ->
                        onChunk(lastChunk, !emittedAny, true)
                        emittedAny = true
                    }
                    emittedAny
                }
            }.getOrDefault(false)
        }
    }

    /**
     * Reads full payload into a String (used only for small/medium fallback paths).
     * Must be called off the main thread.
     */
    fun readPayloadFull(clipId: String, maxChars: Int = MAX_FALLBACK_READ_CHARS): String? {
        val safeId = sanitizeClipId(clipId) ?: return null
        memoryCache.get(safeId)?.let { return if (it.length <= maxChars) it else it.substring(0, maxChars) }

        return rwLock.read {
            val file = fileForSafeId(safeId)
            if (!file.exists() || !file.isFile) return@read null
            runCatching {
                val sb = StringBuilder(minOf(file.length().toInt().coerceAtLeast(64), maxChars))
                BufferedReader(
                    InputStreamReader(FileInputStream(file), Charsets.UTF_8),
                    IO_CHUNK_CHARS
                ).use { reader ->
                    val buf = CharArray(IO_CHUNK_CHARS)
                    while (sb.length < maxChars) {
                        val remaining = maxChars - sb.length
                        val read = reader.read(buf, 0, minOf(buf.size, remaining))
                        if (read <= 0) break
                        sb.append(buf, 0, read)
                    }
                }
                val result = sb.toString()
                if (result.length == file.length().toInt()) {
                    cacheIfSmallEnough(safeId, result)
                }
                result
            }.getOrNull()
        }
    }

    fun exists(clipId: String): Boolean {
        val safeId = sanitizeClipId(clipId) ?: return false
        if (memoryCache.get(safeId) != null) return true
        return rwLock.read {
            fileForSafeId(safeId).exists()
        }
    }

    fun deletePayload(clipId: String) {
        val safeId = sanitizeClipId(clipId) ?: return
        memoryCache.remove(safeId)
        rwLock.write {
            runCatching {
                val file = fileForSafeId(safeId)
                if (file.exists()) file.delete()
                val tmp = File(payloadDir, "$safeId.tmp")
                if (tmp.exists()) tmp.delete()
            }
        }
    }

    fun deletePayloads(clipIds: Collection<String>) {
        if (clipIds.isEmpty()) return
        val safeIds = clipIds.mapNotNull(::sanitizeClipId)
        if (safeIds.isEmpty()) return
        safeIds.forEach { memoryCache.remove(it) }
        rwLock.write {
            safeIds.forEach { safeId ->
                runCatching {
                    val file = fileForSafeId(safeId)
                    if (file.exists()) file.delete()
                    val tmp = File(payloadDir, "$safeId.tmp")
                    if (tmp.exists()) tmp.delete()
                }
            }
        }
    }

    /**
     * Removes orphaned disk files whose clip_id is no longer tracked by the Control Plane.
     * Should be run occasionally on background maintenance (e.g., splash/prune).
     */
    fun pruneOrphans(activeExternalIds: Set<String>) {
        val safeActive = activeExternalIds.mapNotNullTo(HashSet(activeExternalIds.size * 2)) {
            sanitizeClipId(it)
        }
        rwLock.write {
            runCatching {
                val files = payloadDir.listFiles() ?: return@runCatching
                for (file in files) {
                    val name = file.name
                    if (name.endsWith(".tmp")) {
                        // Clean abandoned temp writes older than 5 minutes
                        if (System.currentTimeMillis() - file.lastModified() > 5 * 60_000L) {
                            file.delete()
                        }
                        continue
                    }
                    if (!name.endsWith(PAYLOAD_EXT)) continue
                    val id = name.removeSuffix(PAYLOAD_EXT)
                    if (id !in safeActive) {
                        memoryCache.remove(id)
                        file.delete()
                    }
                }
            }
        }
    }

    private fun cacheIfSmallEnough(safeId: String, value: String) {
        val estimatedBytes = value.length.toLong() * 2L
        if (estimatedBytes <= MAX_CACHEABLE_ENTRY_BYTES) {
            memoryCache.put(safeId, value)
        }
    }

    private fun fileForSafeId(safeId: String): File = File(payloadDir, "$safeId$PAYLOAD_EXT")

    companion object {
        private const val PAYLOAD_DIR_NAME = "clipboard_payloads"
        private const val PAYLOAD_EXT = ".txt"

        /**
         * Payloads longer than this threshold spill out of Preferences DataStore & UI Adapter
         * into the Data Plane file store.
         */
        const val INLINE_THRESHOLD_CHARS = 2_048

        /** Safe single Binder commit chunk size (keeps every IPC transaction well below 1 MB). */
        const val PASTE_CHUNK_CHARS = 16_384

        private const val IO_CHUNK_CHARS = 32_768
        private const val MAX_MEMORY_CACHE_BYTES = 2 * 1024 * 1024
        private const val MAX_CACHEABLE_ENTRY_BYTES = 64 * 1024
        private const val MAX_FALLBACK_READ_CHARS = 128 * 1024

        const val MAX_PREVIEW_LINES = 2
        const val MAX_PREVIEW_CHARS = 160

        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")

        fun sanitizeClipId(rawId: String): String? {
            return rawId.takeIf { SAFE_ID_REGEX.matches(it) }
        }

        /**
         * Single-pass metadata & SHA-256 fingerprint computation with zero regex or split() copies.
         */
        fun computeMetadata(text: String): PayloadMetadata {
            val len = text.length
            val previewSb = StringBuilder(minOf(len, MAX_PREVIEW_CHARS + 1))
            var previewLines = 1
            var previewTruncated = false
            var lineCount = if (len > 0) 1 else 0
            var byteCount = 0L

            val digest = MessageDigest.getInstance("SHA-256")
            val chunkBuf = ByteArray(4096)
            var bufPos = 0

            var i = 0
            while (i < len) {
                val c = text[i]
                // Line counting (handles \n, \r\n, \r)
                if (c == '\n') {
                    lineCount++
                } else if (c == '\r') {
                    if (i + 1 >= len || text[i + 1] != '\n') {
                        lineCount++
                    }
                }

                // Bounded 2-line preview collection
                if (!previewTruncated) {
                    if (c == '\r') {
                        // Skip raw CR in preview; LF handles line break
                    } else if (c == '\n') {
                        previewLines++
                        if (previewLines > MAX_PREVIEW_LINES) {
                            previewTruncated = true
                        } else if (previewSb.length < MAX_PREVIEW_CHARS) {
                            previewSb.append('\n')
                        } else {
                            previewTruncated = true
                        }
                    } else {
                        if (previewSb.length < MAX_PREVIEW_CHARS) {
                            previewSb.append(c)
                        } else {
                            previewTruncated = true
                        }
                    }
                }

                // Streaming UTF-8 byte count + digest update (avoids full text.toByteArray() copy)
                val code = c.code
                when {
                    code < 0x80 -> {
                        if (bufPos + 1 > chunkBuf.size) {
                            digest.update(chunkBuf, 0, bufPos)
                            bufPos = 0
                        }
                        chunkBuf[bufPos++] = code.toByte()
                        byteCount += 1L
                    }
                    code < 0x800 -> {
                        if (bufPos + 2 > chunkBuf.size) {
                            digest.update(chunkBuf, 0, bufPos)
                            bufPos = 0
                        }
                        chunkBuf[bufPos++] = (0xC0 or (code shr 6)).toByte()
                        chunkBuf[bufPos++] = (0x80 or (code and 0x3F)).toByte()
                        byteCount += 2L
                    }
                    Character.isHighSurrogate(c) && i + 1 < len && Character.isLowSurrogate(text[i + 1]) -> {
                        val cp = Character.toCodePoint(c, text[i + 1])
                        if (!previewTruncated && previewSb.length < MAX_PREVIEW_CHARS) {
                            previewSb.append(text[i + 1])
                        }
                        if (bufPos + 4 > chunkBuf.size) {
                            digest.update(chunkBuf, 0, bufPos)
                            bufPos = 0
                        }
                        chunkBuf[bufPos++] = (0xF0 or (cp shr 18)).toByte()
                        chunkBuf[bufPos++] = (0x80 or ((cp shr 12) and 0x3F)).toByte()
                        chunkBuf[bufPos++] = (0x80 or ((cp shr 6) and 0x3F)).toByte()
                        chunkBuf[bufPos++] = (0x80 or (cp and 0x3F)).toByte()
                        byteCount += 4L
                        i++
                    }
                    else -> {
                        if (bufPos + 3 > chunkBuf.size) {
                            digest.update(chunkBuf, 0, bufPos)
                            bufPos = 0
                        }
                        chunkBuf[bufPos++] = (0xE0 or (code shr 12)).toByte()
                        chunkBuf[bufPos++] = (0x80 or ((code shr 6) and 0x3F)).toByte()
                        chunkBuf[bufPos++] = (0x80 or (code and 0x3F)).toByte()
                        byteCount += 3L
                    }
                }
                i++
            }
            if (bufPos > 0) {
                digest.update(chunkBuf, 0, bufPos)
            }

            if (previewTruncated && previewSb.isNotEmpty()) {
                // Avoid ending preview on a dangling high surrogate
                if (Character.isHighSurrogate(previewSb[previewSb.length - 1])) {
                    previewSb.deleteCharAt(previewSb.length - 1)
                }
                previewSb.append('…')
            }

            val hashHex = toHex(digest.digest())
            return PayloadMetadata(
                preview = previewSb.toString(),
                charCount = len,
                lineCount = lineCount,
                byteSize = byteCount,
                contentHash = hashHex,
                shouldSpillToDisk = len > INLINE_THRESHOLD_CHARS
            )
        }

        /**
         * Splits text into chunks up to [maxChunkChars] without breaking UTF-16 surrogate pairs
         * or `\r\n` newline pairs.
         */
        fun splitIntoSurrogateSafeChunks(text: String, maxChunkChars: Int = PASTE_CHUNK_CHARS): List<String> {
            if (text.isEmpty()) return emptyList()
            val limit = maxChunkChars.coerceAtLeast(2)
            if (text.length <= limit) return listOf(text)

            val result = ArrayList<String>((text.length / limit) + 1)
            var offset = 0
            val len = text.length
            while (offset < len) {
                var end = minOf(offset + limit, len)
                if (end < len) {
                    val lastChar = text[end - 1]
                    if ((Character.isHighSurrogate(lastChar) || lastChar == '\r') && end - 1 > offset) {
                        end--
                    }
                }
                result.add(text.substring(offset, end))
                offset = end
            }
            return result
        }

        private fun toHex(bytes: ByteArray): String {
            val hexChars = "0123456789abcdef"
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = hexChars[v ushr 4]
                out[i * 2 + 1] = hexChars[v and 0x0F]
            }
            return String(out)
        }
    }
}
