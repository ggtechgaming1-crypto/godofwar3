package com.gow3.nexus.game

import android.view.KeyEvent
import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the pure mapping tables in [InputMapper]. No emulator, no device, and
 * no real controller — the mapper is deliberately side-effect free so the whole
 * pad contract is covered here.
 */
class InputMapperTest {

    @Test
    fun `pad bits match the canonical cell layout`() {
        assertEquals(0x4000, InputMapper.PadButton.CROSS.bit)
        assertEquals(0x2000, InputMapper.PadButton.CIRCLE.bit)
        assertEquals(0x1000, InputMapper.PadButton.TRIANGLE.bit)
        assertEquals(0x8000, InputMapper.PadButton.SQUARE.bit)
        assertEquals(0x0008, InputMapper.PadButton.START.bit)
        assertEquals(0x0001, InputMapper.PadButton.SELECT.bit)
    }

    @Test
    fun `gamepad face buttons map to playstation glyphs`() {
        assertEquals(InputMapper.PadButton.CROSS, InputMapper.buttonFor(KeyEvent.KEYCODE_BUTTON_A, true))
        assertEquals(InputMapper.PadButton.CIRCLE, InputMapper.buttonFor(KeyEvent.KEYCODE_BUTTON_B, true))
        assertEquals(InputMapper.PadButton.SQUARE, InputMapper.buttonFor(KeyEvent.KEYCODE_BUTTON_X, true))
        assertEquals(
            InputMapper.PadButton.TRIANGLE,
            InputMapper.buttonFor(KeyEvent.KEYCODE_BUTTON_Y, true)
        )
    }

    @Test
    fun `keyboard fallback mirrors the default bindings`() {
        assertEquals(InputMapper.PadButton.UP, InputMapper.buttonFor(KeyEvent.KEYCODE_W, false))
        assertEquals(InputMapper.PadButton.DOWN, InputMapper.buttonFor(KeyEvent.KEYCODE_S, false))
        assertEquals(InputMapper.PadButton.LEFT, InputMapper.buttonFor(KeyEvent.KEYCODE_A, false))
        assertEquals(InputMapper.PadButton.RIGHT, InputMapper.buttonFor(KeyEvent.KEYCODE_D, false))
        assertEquals(InputMapper.PadButton.CROSS, InputMapper.buttonFor(KeyEvent.KEYCODE_SPACE, false))
        assertEquals(InputMapper.PadButton.START, InputMapper.buttonFor(KeyEvent.KEYCODE_ENTER, false))
    }

    @Test
    fun `unmapped keys return null`() {
        assertNull(InputMapper.buttonFor(KeyEvent.KEYCODE_F1, true))
        assertNull(InputMapper.buttonFor(KeyEvent.KEYCODE_F1, false))
    }

    @Test
    fun `dpad maps identically from either source`() {
        assertEquals(InputMapper.PadButton.UP, InputMapper.buttonFor(KeyEvent.KEYCODE_DPAD_UP, false))
        assertEquals(InputMapper.PadButton.UP, InputMapper.buttonFor(KeyEvent.KEYCODE_DPAD_UP, true))
    }

    @Test
    fun `motion axes resolve to logical sticks`() {
        assertEquals(InputMapper.PadAxis.LEFT_X, InputMapper.axisFor(MotionEvent.AXIS_X))
        assertEquals(InputMapper.PadAxis.LEFT_Y, InputMapper.axisFor(MotionEvent.AXIS_Y))
        assertEquals(InputMapper.PadAxis.RIGHT_X, InputMapper.axisFor(MotionEvent.AXIS_RX))
        assertEquals(InputMapper.PadAxis.RIGHT_Y, InputMapper.axisFor(MotionEvent.AXIS_RY))
        assertNull(InputMapper.axisFor(MotionEvent.AXIS_GAS))
    }

    @Test
    fun `deadzone collapses tiny drift to exactly zero`() {
        assertEquals(0f, InputMapper.applyDeadzone(0.10f), 0.0001f)
        assertEquals(0f, InputMapper.applyDeadzone(-0.10f), 0.0001f)
        assertEquals(0f, InputMapper.applyDeadzone(0f), 0.0001f)
    }

    @Test
    fun `deadzone rescales the remaining travel to full range`() {
        assertEquals(1f, InputMapper.applyDeadzone(1f), 0.0001f)
        assertEquals(-1f, InputMapper.applyDeadzone(-1f), 0.0001f)
        assertEquals(0.5f, InputMapper.applyDeadzone(0.5f, deadzone = 0.0f), 0.0001f)
        // 0.5 with a 0.1 deadzone -> (0.5 - 0.1) / 0.9
        assertEquals(0.4444f, InputMapper.applyDeadzone(0.5f, deadzone = 0.1f), 0.001f)
    }

    @Test
    fun `deadzone output never exceeds unit range`() {
        assertEquals(1f, InputMapper.applyDeadzone(1.4f), 0.0001f)
        assertEquals(-1f, InputMapper.applyDeadzone(-1.4f), 0.0001f)
    }

    @Test
    fun `encode folds distinct buttons into distinct bits`() {
        val mask = InputMapper.encode(listOf(InputMapper.PadButton.CROSS, InputMapper.PadButton.UP))
        assertEquals(0x4000 or 0x0010, mask)
        assertTrue(InputMapper.isPressed(mask, InputMapper.PadButton.CROSS))
        assertTrue(InputMapper.isPressed(mask, InputMapper.PadButton.UP))
        assertFalse(InputMapper.isPressed(mask, InputMapper.PadButton.CIRCLE))
    }

    @Test
    fun `encode of an empty set is zero`() {
        assertEquals(0, InputMapper.encode(emptyList()))
    }

    @Test
    fun `encoding all buttons fills every bit`() {
        val all = InputMapper.encode(InputMapper.PadButton.entries)
        assertEquals(0xFFFF, all)
    }
}
