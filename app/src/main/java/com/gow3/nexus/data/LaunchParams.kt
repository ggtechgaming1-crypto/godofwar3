package com.gow3.nexus.data

import com.gow3.nexus.R

/**
 * One editable runtime parameter: its `gow3.ini` key, its display strings and the
 * closed set of values the Android runtime actually honours.
 *
 * The data layer stays Android-free apart from string resource *ids*, which the UI
 * resolves through `stringResource`. An empty [options] list means free-form text.
 */
internal data class LaunchParam(
    val key: String,
    val labelRes: Int,
    val group: ParamGroup,
    val descriptionRes: Int,
    val options: List<String>,
    val defaultValue: String,
) {
    /** True when the value must be typed rather than picked from a list. */
    val isFreeForm: Boolean get() = options.isEmpty()

    /** Coerces an arbitrary stored string into a value the runtime accepts. */
    fun sanitize(raw: String?): String {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty()) return defaultValue
        if (isFreeForm) return candidate
        return if (options.contains(candidate)) candidate else defaultValue
    }
}

internal enum class ParamGroup(val labelRes: Int) {
    Video(R.string.group_video),
    Audio(R.string.group_audio),
    Cpu(R.string.group_cpu),
    Debug(R.string.group_debug),
}

/**
 * The canonical parameter catalogue.
 *
 * Adding a key here makes it appear in Settings **and** in the generated
 * `gow3.ini`, with no other change required.
 */
internal object LaunchParams {

    val all: List<LaunchParam> = listOf(
        LaunchParam(
            key = "render_resolution",
            labelRes = R.string.param_render_resolution,
            group = ParamGroup.Video,
            descriptionRes = R.string.param_render_resolution_desc,
            options = listOf("720p", "1080p", "1440p", "2160p", "native"),
            defaultValue = "720p",
        ),
        LaunchParam(
            key = "upscaler",
            labelRes = R.string.param_upscaler,
            group = ParamGroup.Video,
            descriptionRes = R.string.param_upscaler_desc,
            options = listOf("off", "fsr1", "rcas", "sharpen"),
            defaultValue = "off",
        ),
        LaunchParam(
            key = "frames_queued",
            labelRes = R.string.param_frames_queued,
            group = ParamGroup.Video,
            descriptionRes = R.string.param_frames_queued_desc,
            options = listOf("1", "2", "3"),
            defaultValue = "2",
        ),
        LaunchParam(
            key = "anisotropy",
            labelRes = R.string.param_anisotropy,
            group = ParamGroup.Video,
            descriptionRes = R.string.param_anisotropy_desc,
            options = listOf("0", "2", "4", "8", "16"),
            defaultValue = "0",
        ),
        LaunchParam(
            key = "async_shaders",
            labelRes = R.string.param_async_shaders,
            group = ParamGroup.Video,
            descriptionRes = R.string.param_async_shaders_desc,
            options = listOf("0", "1"),
            defaultValue = "1",
        ),
        LaunchParam(
            key = "audio_backend",
            labelRes = R.string.param_audio_backend,
            group = ParamGroup.Audio,
            descriptionRes = R.string.param_audio_backend_desc,
            options = listOf("audiotrack", "opensl", "aaudio"),
            defaultValue = "audiotrack",
        ),
        LaunchParam(
            key = "audio_latency",
            labelRes = R.string.param_audio_latency,
            group = ParamGroup.Audio,
            descriptionRes = R.string.param_audio_latency_desc,
            options = listOf("32", "48", "62", "96", "128"),
            defaultValue = "62",
        ),
        LaunchParam(
            key = "engine_fps",
            labelRes = R.string.param_engine_fps,
            group = ParamGroup.Cpu,
            descriptionRes = R.string.param_engine_fps_desc,
            options = listOf("30", "60", "90", "120", "unlocked"),
            defaultValue = "60",
        ),
        LaunchParam(
            key = "cpu_threads",
            labelRes = R.string.param_cpu_threads,
            group = ParamGroup.Cpu,
            descriptionRes = R.string.param_cpu_threads_desc,
            options = listOf("0", "2", "4", "6", "8"),
            defaultValue = "0",
        ),
        LaunchParam(
            key = "log_level",
            labelRes = R.string.param_log_level,
            group = ParamGroup.Debug,
            descriptionRes = R.string.param_log_level_desc,
            options = listOf("off", "error", "warn", "info", "debug"),
            defaultValue = "info",
        ),
    )

    val byKey: Map<String, LaunchParam> = all.associateBy { it.key }

    /** Parameters grouped in enum order, dropping any empty group. */
    fun grouped(): Map<ParamGroup, List<LaunchParam>> =
        ParamGroup.entries
            .associateWith { group -> all.filter { it.group == group } }
            .filterValues { it.isNotEmpty() }

    /** Coerces an arbitrary map into a complete, valid parameter set. */
    fun resolve(stored: Map<String, String>): LinkedHashMap<String, String> =
        LinkedHashMap<String, String>(all.size).apply {
            all.forEach { param -> put(param.key, param.sanitize(stored[param.key])) }
        }
}
