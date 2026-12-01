package com.gow3.nexus.data

import java.io.File

/**
 * Reader/writer for `gow3.ini` — the single persistence channel shared by this
 * launcher, the native runtime (`Gow3Settings::Load`) and the in-game menu.
 *
 * Format is deliberately dumb: `key=value` lines, `#` comments, blank lines kept.
 * Writes preserve every untouched line, replace changed keys in place, append
 * missing keys at the end, and go through a temp file plus atomic rename so a
 * crash can never corrupt the user's settings.
 */
object NexusConfig {

    const val FILE_NAME = "gow3.ini"

    /** Keys we own, plus the defaults the UI shows when a key is absent. */
    val defaults: Map<String, String> = linkedMapOf(
        // Video
        "render_resolution" to "720p",
        "upscaler" to "off",
        "frames_queued" to "2",
        "anisotropy" to "0",
        "async_shaders" to "1",
        // Audio
        "audio_backend" to "audiotrack",
        "audio_latency" to "62",
        // CPU
        "engine_fps" to "60",
        "cpu_threads" to "0",
        // Debug
        "log_level" to "info",
    )

    fun fileFor(gameDir: File): File = File(gameDir, FILE_NAME)

    /** Parses `key=value` lines. A missing file, or unreadable lines, are ignored. */
    fun load(gameDir: File?): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        val file = gameDir?.let(::fileFor) ?: return map
        if (!file.isFile || !file.canRead()) return map

        runCatching {
            file.forEachLine { raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEachLine
                val eq = line.indexOf('=')
                if (eq <= 0) return@forEachLine
                val key = line.substring(0, eq).trim()
                val value = line.substring(eq + 1).trim()
                if (key.isNotEmpty()) map[key] = value
            }
        }
        return map
    }

    /** Merges [defaults] underneath whatever the file already defines. */
    fun loadWithDefaults(gameDir: File?): LinkedHashMap<String, String> =
        LinkedHashMap(defaults).apply { putAll(load(gameDir)) }

    /**
     * Rewrites the file so every key in [values] holds the given value, keeping
     * all other lines intact. Returns true when the write succeeded.
     */
    fun save(gameDir: File, values: Map<String, String>): Boolean = runCatching {
        val file = fileFor(gameDir)
        if (!gameDir.isDirectory) gameDir.mkdirs()

        val lines = if (file.isFile) file.readLines().toMutableList() else mutableListOf()
        val pending = LinkedHashMap(values)

        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val key = line.substring(0, eq).trim()
            val replacement = pending.remove(key) ?: continue
            lines[i] = "$key=$replacement"
        }

        if (pending.isNotEmpty()) {
            if (lines.isNotEmpty() && lines.last().isNotBlank()) lines += ""
            pending.forEach { (key, value) -> lines += "$key=$value" }
        }

        val tmp = File(gameDir, "$FILE_NAME.tmp")
        tmp.writeText(lines.joinToString(separator = "\n", postfix = "\n"))
        if (file.exists() && !file.delete()) {
            tmp.delete()
            return@runCatching false
        }
        val renamed = tmp.renameTo(file)
        if (!renamed) tmp.delete()
        renamed
    }.getOrDefault(false)

    /** Deletes the file so the next launch falls back to built-in defaults. */
    fun reset(gameDir: File): Boolean = runCatching {
        val file = fileFor(gameDir)
        !file.exists() || file.delete()
    }.getOrDefault(false)
}
