package dev.hirano00o.fudehakobi.ime

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyTraceTest {
    @Test
    fun `Shift と CapsLock は、記録に出さない`() {
        val shiftAndCaps = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON or KeyEvent.META_SHIFT_RIGHT_ON or
            KeyEvent.META_CAPS_LOCK_ON
        assertEquals(0, KeyTrace.loggedModifiers(shiftAndCaps))
    }

    @Test
    fun `公開されていない大文字の固定の印も、記録に出さない`() {
        assertEquals(0, KeyTrace.loggedModifiers(0x100))
    }

    @Test
    fun `Ctrl や Alt、Meta、Fn は、そのまま出す`() {
        val others = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or KeyEvent.META_ALT_ON or
            KeyEvent.META_ALT_RIGHT_ON or KeyEvent.META_META_ON or KeyEvent.META_FUNCTION_ON
        assertEquals(others, KeyTrace.loggedModifiers(others))
    }

    @Test
    fun `Shift と一緒に押した修飾キーは、Shift だけを落として出す`() {
        val ctrlShift = KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        assertEquals(KeyEvent.META_CTRL_ON, KeyTrace.loggedModifiers(ctrlShift))
    }
}
