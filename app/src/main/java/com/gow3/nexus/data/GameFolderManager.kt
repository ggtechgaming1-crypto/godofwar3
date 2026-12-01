package com.gow3.nexus.data

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Resolves and validates the user's game folder.
 *
 * Two storage worlds are supported:
 *  - A plain filesystem path (`/storage/emulated/0/...`), used when the user
 *    grants MANAGE_EXTERNAL_STORAGE — the fast path the native runtime needs.
 *  - A SAF tree [Uri] from the system picker, mapped back onto a real path where
 *    the provider exposes one, and remembered so the choice survives restarts.
 */
internal object GameFolderManager {

    private const val PREFS = "gow3_nexus_prefs"
    private const val KEY_GAME_DIR = "game_dir"
    private const val KEY_TREE_URI = "game_tree_uri"

    /** Markers that reliably indicate a God of War III disc dump. */
    private val REQUIRED_MARKERS = listOf(
        "PS3_GAME",
        "PS3_DISC.SFB",
        "EBOOT.BIN",
        "USRDIR",
    )

    /** Volumes that a SAF document id can be mapped onto. */
    private val STORAGE_ROOTS = listOf(
        File("/storage/emulated/0"),
        File("/storage/self/primary"),
        File("/sdcard"),
    )

    sealed interface Validation {
        data class Valid(
            val path: File,
            val title: String?,
            val titleId: String?,
        ) : Validation

        data class Incomplete(
            val path: File,
            val found: List<String>,
            val missing: List<String>,
        ) : Validation

        data class Invalid(val reason: String) : Validation
    }

    // ------------------------------------------------------------------ prefs

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun rememberGameDir(context: Context, dir: File) {
        prefs(context).edit().putString(KEY_GAME_DIR, dir.absolutePath).apply()
    }

    fun storedGameDir(context: Context): File? =
        prefs(context).getString(KEY_GAME_DIR, null)
            ?.let(::File)
            ?.takeIf { it.isDirectory }

    fun rememberTreeUri(context: Context, uri: Uri?) {
        prefs(context).edit().putString(KEY_TREE_URI, uri?.toString()).apply()
    }

    fun storedTreeUri(context: Context): Uri? =
        prefs(context).getString(KEY_TREE_URI, null)?.let(Uri::parse)

    // ------------------------------------------------------------- resolution

    /**
     * Maps a SAF tree uri onto a real filesystem path when the provider exposes
     * one (the usual case for the emulated primary volume). Returns null when the
     * document lives in a provider we cannot path-map.
     *
     * Document ids look like `primary:Games/GodOfWar3`, so the part after the
     * colon is the path relative to the volume root.
     */
    fun pathFromTreeUri(context: Context, uri: Uri): File? {
        val docId = uri.lastPathSegment ?: return null
        val separator = docId.indexOf(':')
        if (separator < 0 || separator == docId.length - 1) return null

        val relative = docId.substring(separator + 1)
        return STORAGE_ROOTS
            .asSequence()
            .map { File(it, relative) }
            .firstOrNull { it.isDirectory }
    }

    /** Best effort: the stored path, else the stored SAF uri mapped to a path. */
    fun resolve(context: Context): File? =
        storedGameDir(context) ?: storedTreeUri(context)?.let { pathFromTreeUri(context, it) }

    // ------------------------------------------------------------- validation

    fun validate(dir: File): Validation {
        if (!dir.exists()) return Validation.Invalid("Path does not exist")
        if (!dir.isDirectory) return Validation.Invalid("Path is not a folder")
        if (!dir.canRead()) return Validation.Invalid("Folder is not readable")

        val found = REQUIRED_MARKERS.filter { marker -> dir.findMarker(marker) != null }
        if (found.isEmpty()) {
            return Validation.Incomplete(dir, found = emptyList(), missing = REQUIRED_MARKERS)
        }

        // PS3_GAME, EBOOT.BIN or PS3_DISC.SFB alone is enough to be a plausible dump.
        val plausible = found.any {
            it == "PS3_GAME" || it == "EBOOT.BIN" || it == "PS3_DISC.SFB"
        }
        if (!plausible) {
            return Validation.Incomplete(dir, found, REQUIRED_MARKERS - found.toSet())
        }

        val sfo = GameSfo.readFrom(dir)
        return Validation.Valid(
            path = dir,
            title = sfo?.title,
            titleId = sfo?.titleId,
        )
    }

    /** Case-insensitive marker lookup, one level deep — dumps vary in casing. */
    private fun File.findMarker(marker: String): File? {
        val direct = File(this, marker)
        if (direct.exists()) return direct
        return listFiles()?.firstOrNull { it.name.equals(marker, ignoreCase = true) }
    }

    /** Ensures the settings file has a home even before the first launch. */
    fun ensureConfig(context: Context): File? {
        val dir = resolve(context) ?: return null
        val file = NexusConfig.fileFor(dir)
        if (!file.exists()) {
            NexusConfig.save(dir, LaunchParams.resolve(NexusConfig.load(dir)))
        }
        return file
    }

    /** Human-readable one-liner for the home screen status row. */
    fun describe(validation: Validation): String = when (validation) {
        is Validation.Valid ->
            validation.title?.takeIf { it.isNotBlank() } ?: validation.path.name

        is Validation.Incomplete ->
            "Found: " + validation.found.joinToString(", ").ifEmpty { "nothing" }

        is Validation.Invalid -> validation.reason
    }
}
