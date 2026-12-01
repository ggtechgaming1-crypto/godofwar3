package com.gow3.nexus.nativebridge

import android.util.Log
import com.gow3.nexus.game.InputMapper

/**
 * Single JNI surface for the emulation core.
 *
 * The core (`libgow3_core.so`) is **not** shipped in this repository — it is a
 * separate native project. When it is absent the bridge degrades gracefully:
 * [isCoreAvailable] reports false and the launcher disables the Launch button
 * instead of crashing.
 *
 * Expected native contract (see `libs/README.md` for the C++ side):
 * ```
 *  int  gow3_core_init(const char* gameDir, const char* configPath, const char* logPath);
 *  int  gow3_core_run(void);          // blocks until the session ends
 *  void gow3_core_pause(void);
 *  void gow3_core_resume(void);
 *  void gow3_core_stop(void);
 *  const char* gow3_core_version(void);
 *  void gow3_core_surface_created(ANativeWindow* window, int w, int h);
 *  void gow3_core_surface_changed(int w, int h);
 *  void gow3_core_surface_destroyed(void);
 *  void gow3_core_set_overlay(int enabled);
 *  void gow3_core_set_pad(int buttons, float lx, float ly, float rx, float ry);
 * ```
 */
object NativeBridge {

    private const val TAG = "Gow3Nexus/Native"
    private const val LIB_NAME = "gow3_core"

    /** True once `System.loadLibrary` succeeded. */
    @Volatile
    var isCoreAvailable: Boolean = false
        private set

    /** Reason the core is unavailable, for display in the UI/log. */
    @Volatile
    var loadError: String? = null
        private set

    init {
        load()
    }

    private fun load() {
        try {
            System.loadLibrary(LIB_NAME)
            isCoreAvailable = true
            loadError = null
            Log.i(TAG, "core loaded: ${runCatching { coreVersion() }.getOrDefault("unknown")}")
        } catch (t: UnsatisfiedLinkError) {
            isCoreAvailable = false
            loadError = t.message ?: "lib$LIB_NAME.so not found"
            Log.w(TAG, "core unavailable: $loadError")
        }
    }

    /** Retries loading; returns true on success. Useful after an in-app update. */
    fun reload(): Boolean {
        if (isCoreAvailable) return true
        load()
        return isCoreAvailable
    }

    fun coreVersion(): String = nativeVersion() ?: "not bundled"

    // ------------------------------------------------------------ lifecycle

    fun init(gameDir: String, configPath: String?, logPath: String?): Boolean =
        isCoreAvailable && nativeInit(gameDir, configPath, logPath) == 0

    /** Blocks until the session ends. Returns the native exit code. */
    fun run(): Int = if (isCoreAvailable) nativeRun() else -1

    fun pause() {
        if (isCoreAvailable) nativePause()
    }

    fun resume() {
        if (isCoreAvailable) nativeResume()
    }

    fun stop() {
        if (isCoreAvailable) nativeStop()
    }

    fun setOverlay(enabled: Boolean) {
        if (isCoreAvailable) nativeSetOverlay(if (enabled) 1 else 0)
    }

    // ---------------------------------------------------------------- input

    /**
     * Pushes one pad frame to the core.
     *
     * [buttons] is a set of [InputMapper.PadButton]; the four axis values are
     * expected to be dead-zoned and normalised to -1..1 by the caller.
     */
    fun sendPad(
        buttons: Set<InputMapper.PadButton>,
        leftX: Float = 0f,
        leftY: Float = 0f,
        rightX: Float = 0f,
        rightY: Float = 0f,
    ) {
        if (isCoreAvailable) {
            nativeInput(
                InputMapper.encode(buttons),
                leftX, leftY, rightX, rightY,
            )
        }
    }

    // ---------------------------------------------------------- runtime bus
    //
    // The native shim hosts a Bachata-S4 style AF_UNIX runtime server. An
    // external core process connects to the abstract socket named by
    // [runtimeSocket], performs the Vortek handshake and then streams input.

    /** True when an external core process is attached to the runtime socket. */
    fun isRuntimeConnected(): Boolean =
        isCoreAvailable && nativeRuntimeConnected()

    /** Abstract Unix-socket name a core should connect to (for UI/logs). */
    fun runtimeSocket(): String =
        if (isCoreAvailable) nativeRuntimeSocket() else "gow3nexus.runtime"

    // -------------------------------------------------------------- surface

    fun surfaceCreated(window: android.view.Surface, width: Int, height: Int) {
        if (isCoreAvailable) nativeSurfaceCreated(window, width, height)
    }

    fun surfaceChanged(width: Int, height: Int) {
        if (isCoreAvailable) nativeSurfaceChanged(width, height)
    }

    fun surfaceDestroyed() {
        if (isCoreAvailable) nativeSurfaceDestroyed()
    }

    // -------------------------------------------------------------- natives

    private external fun nativeVersion(): String?
    private external fun nativeInit(gameDir: String, configPath: String?, logPath: String?): Int
    private external fun nativeRun(): Int
    private external fun nativePause()
    private external fun nativeResume()
    private external fun nativeStop()
    private external fun nativeSetOverlay(enabled: Int)
    private external fun nativeInput(
        buttons: Int,
        leftX: Float,
        leftY: Float,
        rightX: Float,
        rightY: Float,
    )
    private external fun nativeRuntimeConnected(): Boolean
    private external fun nativeRuntimeSocket(): String
    private external fun nativeSurfaceCreated(window: android.view.Surface, width: Int, height: Int)
    private external fun nativeSurfaceChanged(width: Int, height: Int)
    private external fun nativeSurfaceDestroyed()
}
