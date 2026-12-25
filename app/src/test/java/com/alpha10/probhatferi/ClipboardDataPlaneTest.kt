package com.alpha10.probhatferi

import com.alpha10.probhatferi.clipboard.ClipboardPayloadStore
import com.alpha10.probhatferi.data.ClipboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardDataPlaneTest {

    @Test
    fun largeCodeBlockSpillsAndProducesBoundedTwoLinePreview() {
        val code = buildString {
            for (line in 1..5000) {
                append("fun computeLine$line(x: Int): Int = x * $line // sample comment\n")
            }
        }
        val meta = ClipboardPayloadStore.computeMetadata(code)

        assertTrue(meta.shouldSpillToDisk)
        assertEquals(code.length, meta.charCount)
        assertEquals(5001, meta.lineCount)
        assertTrue(meta.byteSize >= code.length.toLong())
        assertTrue(meta.preview.length <= ClipboardPayloadStore.MAX_PREVIEW_CHARS + 1)
        assertTrue(meta.preview.endsWith("…"))
        assertTrue(meta.preview.count { it == '\n' } <= 1)

        val controlEntry = ClipboardEntry(
            id = "clip_large_1",
            text = "",
            timestampMs = 1_000L,
            isPinned = false,
            preview = meta.preview,
            charCount = meta.charCount,
            lineCount = meta.lineCount,
            byteSize = meta.byteSize,
            contentHash = meta.contentHash,
            isExternalPayload = true
        )
        assertEquals("", controlEntry.text)
        assertTrue(controlEntry.metadataBadge!!.contains("5001 লাইন"))
        assertTrue(controlEntry.deleteSnippet.length <= 49)
    }

    @Test
    fun shortInlineClipDoesNotSpillOrShowMetadataBadge() {
        val shortText = "প্রভাতফেরী কিবোর্ড"
        val meta = ClipboardPayloadStore.computeMetadata(shortText)

        assertFalse(meta.shouldSpillToDisk)
        assertEquals(1, meta.lineCount)
        assertEquals(shortText, meta.preview)
        assertTrue(meta.byteSize > shortText.length) // UTF-8 multi-byte Bangla

        val entry = ClipboardEntry(
            id = "clip_short_1",
            text = shortText,
            timestampMs = 2_000L,
            isPinned = false,
            preview = meta.preview,
            charCount = meta.charCount,
            lineCount = meta.lineCount,
            byteSize = meta.byteSize,
            contentHash = meta.contentHash,
            isExternalPayload = false
        )
        assertNull(entry.metadataBadge)
    }

    @Test
    fun sha256HashDeduplicatesIdenticalLargePayloads() {
        val payloadA = "const data = [1, 2, 3];\n".repeat(400)
        val payloadB = "const data = [1, 2, 3];\n".repeat(400)
        val payloadC = "const data = [1, 2, 4];\n".repeat(400)

        val metaA = ClipboardPayloadStore.computeMetadata(payloadA)
        val metaB = ClipboardPayloadStore.computeMetadata(payloadB)
        val metaC = ClipboardPayloadStore.computeMetadata(payloadC)

        assertEquals(metaA.contentHash, metaB.contentHash)
        assertNotEquals(metaA.contentHash, metaC.contentHash)
    }

    @Test
    fun chunkSplitterNeverBreaksEmojiSurrogatePairsOrCrLf() {
        val text = "A".repeat(15) + "\uD83D\uDE00" + "\r\n" + "B".repeat(20)
        val chunks = ClipboardPayloadStore.splitIntoSurrogateSafeChunks(text, maxChunkChars = 16)

        assertEquals(text, chunks.joinToString(""))
        for (chunk in chunks) {
            assertFalse("Chunk must not end on high surrogate", Character.isHighSurrogate(chunk.last()))
            assertFalse("Chunk must not start on low surrogate", Character.isLowSurrogate(chunk.first()))
            assertFalse("Chunk must not end on bare CR before LF", chunk.endsWith("\r"))
        }
    }

    @Test
    fun clipIdSanitizerBlocksPathTraversal() {
        assertEquals("abc_123-XYZ", ClipboardPayloadStore.sanitizeClipId("abc_123-XYZ"))
        assertNull(ClipboardPayloadStore.sanitizeClipId("../secret"))
        assertNull(ClipboardPayloadStore.sanitizeClipId("a/b"))
        assertNull(ClipboardPayloadStore.sanitizeClipId(""))
    }
}
