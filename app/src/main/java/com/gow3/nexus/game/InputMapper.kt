package com.gow3.nexus.game

import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.abs

/**
 * Translates Android input into the PS3 pad button bitmask the emulation core
 * expects (GCM/scePad layout).
 *
 * Pure and side-effect free on purpose: every function here is a total mapping
 * from an Android code to a [PadButton], which makes the whole table unit
 * testable without an emulator or a real controller attached.
 */
object InputMapper {

    /** PS3 pad buttons with their canonical `CellPadData` bit values. */
    enum class PadButton(val bit: Int) {
        SELECT(0x0001),
        L3(0x0002),
        R3(0x0004),
        START(0x0008),
        UP(0x0010),
        RIGHT(0x0020),
        DOWN(0x0040),
        LEFT(0x0080),
        L2(0x0100),
        R2(0x0200),
        L1(0x0400),
        R1(0x0800),
        TRIANGLE(0x1000),
        CIRCLE(0x2000),
        CROSS(0x4000),
        SQUARE(0x8000),
    }

    /** Android key codes for the primary axis of a stick, in -1..1 space. */
    enum class PadAxis { LEFT_X, LEFT_Y, RIGHT_X, RIGHT_Y }

    /** Buttons mapped from a physical gamepad `KeyEvent.keyCode`. */
    private val GAMEPAD_KEYS: Map<Int, PadButton> = mapOf(
        KeyEvent.KEYCODE_BUTTON_A to PadButton.CROSS,
        KeyEvent.KEYCODE_BUTTON_B to PadButton.CIRCLE,
        KeyEvent.KEYCODE_BUTTON_X to PadButton.SQUARE,
        KeyEvent.KEYCODE_BUTTON_Y to PadButton.TRIANGLE,
        KeyEvent.KEYCODE_BUTTON_L1 to PadButton.L1,
        KeyEvent.KEYCODE_BUTTON_R1 to PadButton.R1,
        KeyEvent.KEYCODE_BUTTON_L2 to PadButton.L2,
        KeyEvent.KEYCODE_BUTTON_R2 to PadButton.R2,
        KeyEvent.KEYCODE_BUTTON_THUMBL to PadButton.L3,
        KeyEvent.KEYCODE_BUTTON_THUMBR to PadButton.R3,
        KeyEvent.KEYCODE_BUTTON_START to PadButton.START,
        KeyEvent.KEYCODE_BUTTON_SELECT to PadButton.SELECT,
        KeyEvent.KEYCODE_DPAD_UP to PadButton.UP,
        KeyEvent.KEYCODE_DPAD_DOWN to PadButton.DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT to PadButton.LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT to PadButton.RIGHT,
    )

    /**
     * Keyboard fallback for emulator/desktop sessions with no gamepad. Mirrors
     * the default RPCS3 bindings so muscle memory carries over.
     */
    private val KEYBOARD_FALLBACK: Map<Int, PadButton> = mapOf(
        KeyEvent.KEYCODE_W to PadButton.UP,
        KeyEvent.KEYCODE_S to PadButton.DOWN,
        KeyEvent.KEYCODE_A to PadButton.LEFT,
        KeyEvent.KEYCODE_D to PadButton.RIGHT,
        KeyEvent.KEYCODE_SPACE to PadButton.CROSS,
        KeyEvent.KEYCODE_E to PadButton.CIRCLE,
        KeyEvent.KEYCODE_Q to PadButton.SQUARE,
        KeyEvent.KEYCODE_R to PadButton.TRIANGLE,
        KeyEvent.KEYCODE_COMMA to PadButton.L1,
        KeyEvent.KEYCODE_PERIOD to PadButton.R1,
        KeyEvent.KEYCODE_1 to PadButton.L2,
        KeyEvent.KEYCODE_2 to PadButton.R2,
        KeyEvent.KEYCODE_ENTER to PadButton.START,
    )

    /**
     * Resolves an Android key code to a pad button, preferring the gamepad
     * table when [fromGamepad] is true (event source hints), falling back to the
     * keyboard layout otherwise. Returns null for unmapped keys.
     */
    fun buttonFor(keyCode: Int, fromGamepad: Boolean): PadButton? {
        val primary = if (fromGamepad) GAMEPAD_KEYS else KEYBOARD_FALLBACK
        primary[keyCode]?.let { return it }
        return (GAMEPAD_KEYS[keyCode] ?: KEYBOARD_FALLBACK[keyCode])
    }

    /** Convenience overload deriving the source from the event itself. */
    fun buttonFor(event: KeyEvent): PadButton? {
        val fromGamepad = (event.source and android.view.InputDevice.SOURCE_GAMEPAD) ==
            android.view.InputDevice.SOURCE_GAMEPAD
        return buttonFor(event.keyCode, fromGamepad)
    }

    /** Maps an Android motion axis constant to a logical stick axis. */
    fun axisFor(axis: Int): PadAxis? = when (axis) {
        MotionEvent.AXIS_X, MotionEvent.AXIS_HAT_X -> PadAxis.LEFT_X
        MotionEvent.AXIS_Y, MotionEvent.AXIS_HAT_Y -> PadAxis.LEFT_Y
        MotionEvent.AXIS_RX, MotionEvent.AXIS_Z -> PadAxis.RIGHT_X
        MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ -> PadAxis.RIGHT_Y
        else -> null
    }

    /**
     * Applies a radial dead zone and normalises to -1..1.
     *
     * Below [deadzone] the value collapses to exactly 0.0 so a drifting stick
     * never leaks phantom input into the pad state.
     */
    fun applyDeadzone(value: Float, deadzone: Float = DEFAULT_DEADZONE): Float {
        if (deadzone <= 0f) return value.coerceIn(-1f, 1f)
        val magnitude = abs(value)
        if (magnitude < deadzone) return 0f
        val scaled = (magnitude - deadzone) / (1f - deadzone)
        return (if (value < 0f) -scaled else scaled).coerceIn(-1f, 1f)
    }

    /** Encodes a button set into the wire bitmask. */
    fun encode(buttons: Iterable<PadButton>): Int =
        buttons.fold(0) { mask, button -> mask or button.bit }

    /** True when [mask] has [button] asserted. */
    fun isPressed(mask: Int, button: PadButton): Boolean = (mask and button.bit) != 0

    const val DEFAULT_DEADZONE = 0.15f
}
