package com.gow3.nexus.game

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gow3.nexus.R
import com.gow3.nexus.data.LaunchParams
import com.gow3.nexus.data.NexusConfig
import com.gow3.nexus.nativebridge.NativeBridge
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hosts the emulation surface and the runtime lifecycle.
 *
 * Design notes:
 *  - [SurfaceView] hands the core an `ANativeWindow` it owns entirely, which is
 *    what the upstream runtime expects.
 *  - `NativeBridge.run()` blocks, so the session lives on its own thread.
 *  - Physical gamepad and keyboard input are folded into a single PS3 pad frame
 *    ([InputMapper]) and pushed to the core on every change.
 *  - Back / gamepad "select" toggles the overlay; back twice exits, so a stray
 *    tap can never kill a session mid-fight.
 */
class GameActivity : ComponentActivity(), SurfaceHolder.Callback {

    private lateinit var root: FrameLayout
    private var surfaceView: SurfaceView? = null
    private lateinit var overlayText: TextView

    private var gameDir: File? = null
    private val sessionRunning = AtomicBoolean(false)
    private var overlayEnabled = false
    private var lastBackAt = 0L

    // Live pad state, folded from whatever input devices are attached.
    private val pressedButtons = mutableSetOf<InputMapper.PadButton>()
    private var leftX = 0f
    private var leftY = 0f
    private var rightX = 0f
    private var rightY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        goFullscreen()

        overlayText = buildOverlay()
        root = FrameLayout(this).apply { addView(overlayText) }
        setContentView(root)

        val dirPath = intent.getStringExtra(EXTRA_GAME_DIR)
        gameDir = dirPath?.let(::File)?.takeIf { it.isDirectory }

        if (gameDir == null) {
            showFatal(getString(R.string.home_status_missing))
            return
        }
        if (!NativeBridge.isCoreAvailable) {
            showFatal(NativeBridge.loadError ?: getString(R.string.game_core_missing))
            return
        }

        val view = SurfaceView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            holder.addCallback(this@GameActivity)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        surfaceView = view
        // Surface sits underneath the overlay text.
        root.addView(view, 0)
        view.requestFocus()
    }

    private fun buildOverlay(): TextView = TextView(this).apply {
        setTextColor(0xFFD9A94C.toInt())
        textSize = 11f
        setShadowLayer(6f, 0f, 0f, 0xFF000000.toInt())
        visibility = TextView.GONE
        gravity = Gravity.START or Gravity.TOP
        setPadding(36, 36, 36, 36)
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.START or Gravity.TOP,
        )
    }

    private fun goFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    // --------------------------------------------------------------- surface

    override fun surfaceCreated(holder: SurfaceHolder) {
        val frame = holder.surfaceFrame
        NativeBridge.surfaceCreated(holder.surface, frame.width(), frame.height())
        startSession()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        NativeBridge.surfaceChanged(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        NativeBridge.stop()
        NativeBridge.surfaceDestroyed()
        sessionRunning.set(false)
    }

    // --------------------------------------------------------------- session

    private fun startSession() {
        val dir = gameDir ?: return
        if (!sessionRunning.compareAndSet(false, true)) return

        // Make sure gow3.ini exists and is complete before the core reads it.
        NexusConfig.save(dir, LaunchParams.resolve(NexusConfig.load(dir)))

        val configPath = NexusConfig.fileFor(dir).absolutePath
        val logPath = File(dir, LOG_FILE_NAME).absolutePath

        Thread({
            val initialised = NativeBridge.init(dir.absolutePath, configPath, logPath)
            if (!initialised) {
                sessionRunning.set(false)
                runOnUiThread { showFatal(getString(R.string.game_boot_failed)) }
                return@Thread
            }

            Log.i(TAG, "session start: ${dir.absolutePath}")
            val exitCode = NativeBridge.run()
            sessionRunning.set(false)
            Log.i(TAG, "session end: exit=$exitCode")

            if (!isFinishing && !isDestroyed) {
                runOnUiThread { finish() }
            }
        }, "gow3-session").start()
    }

    private fun showFatal(message: String) {
        overlayText.apply {
            visibility = TextView.VISIBLE
            text = message
        }
    }

    // ----------------------------------------------------------------- input

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (handleSystemKey(keyCode)) return true

        val button = InputMapper.buttonFor(event)
        if (button != null) {
            if (pressedButtons.add(button)) pushPad()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val button = InputMapper.buttonFor(event)
        if (button != null) {
            if (pressedButtons.remove(button)) pushPad()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_MOVE) return super.onGenericMotionEvent(event)
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) {
            return super.onGenericMotionEvent(event)
        }

        var changed = false
        changed = applyAxis(event, MotionEvent.AXIS_X, MotionEvent.AXIS_Y, left = true) || changed
        changed = applyAxis(event, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, left = false) || changed
        // Some pads report their right stick as AXIS_Z / AXIS_RZ instead.
        changed = applyAxis(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, left = false) || changed

        if (changed) pushPad()
        return true
    }

    /** Reads a stick pair, applies the dead zone, and stores it if it changed. */
    private fun applyAxis(event: MotionEvent, axisX: Int, axisY: Int, left: Boolean): Boolean {
        val rawX = InputMapper.applyDeadzone(event.getAxisValue(axisX))
        val rawY = InputMapper.applyDeadzone(event.getAxisValue(axisY))
        return if (left) {
            if (rawX == leftX && rawY == leftY) {
                false
            } else {
                leftX = rawX
                leftY = rawY
                true
            }
        } else {
            if (rawX == rightX && rawY == rightY) {
                false
            } else {
                rightX = rawX
                rightY = rawY
                true
            }
        }
    }

    /** System keys handled by the activity, never forwarded to the core. */
    private fun handleSystemKey(keyCode: Int): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                val now = System.currentTimeMillis()
                if (now - lastBackAt < DOUBLE_BACK_WINDOW_MS) {
                    NativeBridge.stop()
                    finish()
                } else {
                    lastBackAt = now
                    toggleOverlay()
                }
                return true
            }

            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_MENU -> {
                toggleOverlay()
                return true
            }
        }
        return false
    }

    /** Sends the current pad frame to the core. */
    private fun pushPad() {
        NativeBridge.sendPad(pressedButtons, leftX, leftY, rightX, rightY)
    }

    private fun toggleOverlay() {
        overlayEnabled = !overlayEnabled
        NativeBridge.setOverlay(overlayEnabled)
        overlayText.visibility = if (overlayEnabled) TextView.VISIBLE else TextView.GONE
        overlayText.text = buildString {
            appendLine("GoW3 Nexus — overlay")
            appendLine("core: ${NativeBridge.coreVersion()}")
            appendLine("game: ${gameDir?.name.orEmpty()}")
            appendLine("dir: ${gameDir?.absolutePath.orEmpty()}")
            appendLine("press back twice to exit")
        }
    }

    // -------------------------------------------------------------- lifecycle

    override fun onPause() {
        super.onPause()
        NativeBridge.pause()
    }

    override fun onResume() {
        super.onResume()
        NativeBridge.resume()
    }

    override fun onDestroy() {
        NativeBridge.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_GAME_DIR = "game_dir"
        private const val TAG = "Gow3Nexus/Game"
        private const val LOG_FILE_NAME = "gow3-nexus.log"
        private const val DOUBLE_BACK_WINDOW_MS = 2000L
    }
}
