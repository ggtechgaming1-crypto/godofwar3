package com.gow3.nexus.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Minimal `param.sfo` reader (pure JVM, no Android dependency).
 *
 * Mirrors the probe used by the native runtime so the launcher can show the real
 * game title and derive the save directory name from the disc itself. Any parse
 * failure returns null — callers then fall back to a shape check of the folder.
 *
 * Binary layout (all integers little-endian):
 *
 * ```
 * header     20 bytes : magic "\0PSF" | version | keyTableOff | dataTableOff | count
 * index      16 bytes : keyOffset(2) | dataFmt(2) | dataLen(4) | dataMaxLen(4) | dataOffset(4)
 * keyTable            : NUL-terminated keys
 * dataTable           : values, aligned to 4 bytes
 * ```
 *
 * The 4-byte `dataMaxLen` field sits **between** `dataLen` and `dataOffset` — it
 * is the classic mistake when reading this format, so it is called out here.
 */
internal object GameSfo {

    private const val MAGIC = 0x46535000 // "\0PSF" as a little-endian int
    private const val HEADER_BYTES = 20
    private const val INDEX_ENTRY_BYTES = 16
    private const val MAX_SFO_BYTES = 4 * 1024 * 1024

    /** param.sfo data format ids. */
    private const val FORMAT_UTF8_SPECIAL = 0x0204
    private const val FORMAT_INT32 = 0x0404

    private data class RawEntry(
        val keyOffset: Int,
        val format: Int,
        val length: Int,
        val dataOffset: Int,
    )

    data class Entry(val key: String, val value: String)

    data class Parsed(
        val title: String?,
        val titleId: String?,
        val entries: List<Entry>,
    ) {
        /** Folder name reused for save data, matching the runtime's expectation. */
        val saveDirectoryName: String? get() = titleId?.takeIf { it.isNotBlank() }
    }

    fun read(file: File): Parsed? {
        if (!file.isFile || !file.canRead()) return null
        if (file.length() > MAX_SFO_BYTES || file.length() < HEADER_BYTES) return null
        return runCatching { parse(file.readBytes()) }.getOrNull()
    }

    /** Looks for a `param.sfo` inside the usual dump layouts. */
    fun findIn(gameDir: File): File? = listOf(
        File(gameDir, "PS3_GAME/PARAM.SFO"),
        File(gameDir, "PARAM.SFO"),
        File(gameDir, "PS3_GAME/USRDIR/PARAM.SFO"),
    ).firstOrNull { it.isFile }

    fun readFrom(gameDir: File): Parsed? = findIn(gameDir)?.let(::read)

    // ------------------------------------------------------------------ parse

    private fun parse(bytes: ByteArray): Parsed? {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.int != MAGIC) return null
        buffer.int // version
        val keyTableStart = buffer.int
        val dataTableStart = buffer.int
        val entryCount = buffer.int

        if (entryCount <= 0 || entryCount > 512) return null
        if (keyTableStart !in 0 until bytes.size) return null
        if (dataTableStart !in 0 until bytes.size) return null
        if (HEADER_BYTES + entryCount * INDEX_ENTRY_BYTES > bytes.size) return null

        val raws = ArrayList<RawEntry>(entryCount)
        repeat(entryCount) { index ->
            val base = HEADER_BYTES + index * INDEX_ENTRY_BYTES
            val entry = ByteBuffer.wrap(bytes, base, INDEX_ENTRY_BYTES)
                .order(ByteOrder.LITTLE_ENDIAN)
            val keyOffset = entry.short.toInt() and 0xFFFF
            val format = entry.short.toInt() and 0xFFFF
            val length = entry.int
            entry.int // dataMaxLen — reserved for padding, not needed for reading
            val dataOffset = entry.int
            if (length in 0..MAX_SFO_BYTES) {
                raws += RawEntry(keyOffset, format, length, dataOffset)
            }
        }

        val entries = ArrayList<Entry>(raws.size)
        raws.forEach { raw ->
            val key = readCString(bytes, keyTableStart + raw.keyOffset) ?: return@forEach
            val dataStart = dataTableStart + raw.dataOffset
            val value = when (raw.format) {
                FORMAT_INT32 -> readInt32(bytes, dataStart)?.toString()
                else -> readCString(bytes, dataStart)
            } ?: return@forEach
            entries += Entry(key, value)
        }

        if (entries.isEmpty()) return null
        val byKey = entries.associate { it.key to it.value }
        return Parsed(
            title = byKey["TITLE"] ?: byKey["TITLE_XX"],
            titleId = byKey["TITLE_ID"] ?: byKey["TITLE_ID_XX"],
            entries = entries,
        )
    }

    private fun readCString(bytes: ByteArray, start: Int): String? {
        if (start < 0 || start !in bytes.indices) return null
        var end = start
        while (end < bytes.size && bytes[end] != 0.toByte()) end++
        if (end <= start) return ""
        return String(bytes, start, end - start, StandardCharsets.UTF_8).trim()
    }

    private fun readInt32(bytes: ByteArray, start: Int): Int? {
        if (start < 0 || start + 4 > bytes.size) return null
        return ByteBuffer.wrap(bytes, start, 4).order(ByteOrder.LITTLE_ENDIAN).int
    }

    // ----------------------------------------------------------- test helpers

    /**
     * Builds a spec-shaped param.sfo. Used by unit tests and by tooling that
     * needs a synthetic disc layout; kept in main so the format writer and reader
     * can never drift apart.
     */
    @Suppress("unused")
    internal fun buildForTest(vararg entries: Pair<String, String>): ByteArray {
        val keyTable = StringBuilder()
        val dataTable = java.io.ByteArrayOutputStream()
        val offsets = ArrayList<Pair<Int, Int>>(entries.size)

        entries.forEach { (key, value) ->
            val keyOffset = keyTable.length
            keyTable.append(key).append('\u0000')

            val dataOffset = dataTable.size()
            dataTable.write(value.toByteArray(StandardCharsets.UTF_8))
            dataTable.write(0)

            offsets += keyOffset to dataOffset
        }

        val keyTableStart = HEADER_BYTES + INDEX_ENTRY_BYTES * entries.size
        val keyTableBytes = keyTable.toString().toByteArray(StandardCharsets.UTF_8)
        val dataTableBytes = dataTable.toByteArray()
        val dataTableStart = keyTableStart + keyTableBytes.size

        val buffer = ByteBuffer
            .allocate(dataTableStart + dataTableBytes.size)
            .order(ByteOrder.LITTLE_ENDIAN)

        buffer.putInt(MAGIC)
        buffer.putInt(0x00000101)
        buffer.putInt(keyTableStart)
        buffer.putInt(dataTableStart)
        buffer.putInt(entries.size)

        offsets.forEach { (keyOffset, dataOffset) ->
            buffer.putShort(keyOffset.toShort())
            buffer.putShort(FORMAT_UTF8_SPECIAL.toShort())
            buffer.putInt(0) // dataLen (unused for strings)
            buffer.putInt(0) // dataMaxLen
            buffer.putInt(dataOffset)
        }

        buffer.put(keyTableBytes)
        buffer.put(dataTableBytes)
        return buffer.array()
    }
}
