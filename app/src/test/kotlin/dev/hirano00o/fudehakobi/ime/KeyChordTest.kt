package dev.hirano00o.fudehakobi.ime

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyChordTest {
    private val ctrlSpace = KeyChord(KeyEvent.KEYCODE_SPACE, KeyEvent.META_CTRL_ON)

    @Test
    fun `初めの切り替えキーは Ctrl+Space`() {
        assertEquals(ctrlSpace, KeyChord.DEFAULT_TOGGLE)
    }

    @Test
    fun `Ctrl や Alt、Meta、Fn と一緒なら、ふつうの入力に使うキーでも登録できる`() {
        for (modifier in listOf(KeyEvent.META_CTRL_ON, KeyEvent.META_ALT_ON, KeyEvent.META_META_ON, KeyEvent.META_FUNCTION_ON)) {
            assertTrue(KeyChord(KeyEvent.KEYCODE_J, modifier).canRegister(plainInput = true, taken = emptyList()))
        }
    }

    @Test
    fun `ふつうの入力に使うキーは、単独でも Shift や Sym と一緒でも登録できない`() {
        for (modifiers in listOf(0, KeyEvent.META_SHIFT_ON, KeyEvent.META_SYM_ON)) {
            assertFalse(KeyChord(KeyEvent.KEYCODE_SPACE, modifiers).canRegister(plainInput = true, taken = emptyList()))
        }
    }

    @Test
    fun `ふつうの入力に使わないキーは、単独で登録できる`() {
        assertTrue(KeyChord(KeyEvent.KEYCODE_EISU, 0).canRegister(plainInput = false, taken = emptyList()))
    }

    @Test
    fun `ほかの役目に使っている組み合わせは登録できない`() {
        assertFalse(ctrlSpace.canRegister(plainInput = true, taken = listOf(ctrlSpace)))
        assertFalse(KeyChord(KeyEvent.KEYCODE_EISU, 0).canRegister(plainInput = false, taken = listOf(KeyChord(KeyEvent.KEYCODE_EISU, 0))))
    }

    @Test
    fun `初めの切り替えキーは、ほかの役目に登録済みなら使えない`() {
        assertTrue(KeyChord.DEFAULT_TOGGLE.canRegister(plainInput = true, taken = emptyList()))
        assertFalse(KeyChord.DEFAULT_TOGGLE.canRegister(plainInput = true, taken = listOf(ctrlSpace)))
    }

    @Test
    fun `番号のないキーは登録できない`() {
        assertFalse(KeyChord(KeyEvent.KEYCODE_UNKNOWN, 0).canRegister(plainInput = false, taken = emptyList()))
        assertFalse(KeyChord(KeyEvent.KEYCODE_UNKNOWN, KeyEvent.META_CTRL_ON).canRegister(plainInput = false, taken = emptyList()))
    }

    @Test
    fun `キーが同じでも、修飾キーが違えば別の組み合わせ`() {
        assertTrue(KeyChord(KeyEvent.KEYCODE_SPACE, KeyEvent.META_ALT_ON).canRegister(plainInput = true, taken = listOf(ctrlSpace)))
        val ctrlShiftSpace = KeyChord(KeyEvent.KEYCODE_SPACE, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON)
        assertTrue(ctrlShiftSpace.canRegister(plainInput = true, taken = listOf(ctrlSpace)))
    }
}
