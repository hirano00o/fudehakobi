package dev.hirano00o.fudehakobi.settings

import android.view.KeyEvent
import dev.hirano00o.fudehakobi.ime.KeyChord
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutTest {
    private val altJ = KeyChord(KeyEvent.KEYCODE_J, KeyEvent.META_ALT_ON)

    /** 初めの状態。切り替えは初めの設定、絵文字は登録なし。 */
    private val initial = mapOf(Shortcut.TOGGLE to KeyChord.DEFAULT_TOGGLE)

    // 登録を引く関数は、ここで作る。日本語の名前のテストの中で作ると、クラスのファイル名に日本語が入る。
    private fun Shortcut.accepts(chord: KeyChord, stored: Map<Shortcut, KeyChord>, plainInput: Boolean = true) =
        accepts(chord.code, chord, plainInput, stored::get)

    private fun Shortcut.canReset(stored: Map<Shortcut, KeyChord>) = canReset(stored::get)

    @Test
    fun `どの役目にも使っていない組み合わせは登録できる`() {
        Shortcut.entries.forEach { assertTrue(it.name, it.accepts(altJ, initial)) }
    }

    @Test
    fun `ほかの役目に登録している組み合わせは登録できない`() {
        assertFalse(Shortcut.EMOJI.accepts(KeyChord.DEFAULT_TOGGLE, initial))
        assertFalse(Shortcut.TOGGLE.accepts(altJ, initial + (Shortcut.EMOJI to altJ)))
    }

    @Test
    fun `同じ役目にいま登録している組み合わせは、登録し直せる`() {
        assertTrue(Shortcut.TOGGLE.accepts(KeyChord.DEFAULT_TOGGLE, initial))
        assertTrue(Shortcut.EMOJI.accepts(altJ, initial + (Shortcut.EMOJI to altJ)))
    }

    @Test
    fun `いつもほかの役目になるキーは、修飾キーと一緒でも登録できない`() {
        val emojiKey = KeyChord(Shortcut.EMOJI.fixedKeyCode, KeyEvent.META_CTRL_ON)
        assertFalse(Shortcut.TOGGLE.accepts(emojiKey, initial, plainInput = false))
        val toggleKey = KeyChord(Shortcut.TOGGLE.fixedKeyCode, KeyEvent.META_CTRL_ON)
        assertFalse(Shortcut.EMOJI.accepts(toggleKey, initial, plainInput = false))
    }

    @Test
    fun `いつもその役目になるキーは、その役目に登録できる`() {
        val emojiKey = KeyChord(Shortcut.EMOJI.fixedKeyCode, 0)
        assertTrue(Shortcut.EMOJI.accepts(emojiKey, initial, plainInput = false))
    }

    @Test
    fun `ふつうの入力に使うキーは、単独では登録できない`() {
        assertFalse(Shortcut.EMOJI.accepts(KeyChord(KeyEvent.KEYCODE_J, 0), initial))
    }

    @Test
    fun `初めの設定の組み合わせをほかの役目に登録していたら、初めの設定に戻せない`() {
        val stored = mapOf(Shortcut.TOGGLE to altJ, Shortcut.EMOJI to KeyChord.DEFAULT_TOGGLE)
        assertFalse(Shortcut.TOGGLE.canReset(stored))
    }

    @Test
    fun `初めの設定の組み合わせが空いていれば、初めの設定に戻せる`() {
        assertTrue(Shortcut.TOGGLE.canReset(mapOf(Shortcut.TOGGLE to altJ)))
        assertTrue(Shortcut.TOGGLE.canReset(initial))
    }

    @Test
    fun `初めの設定が登録なしの役目は、いつでも戻せる`() {
        assertTrue(Shortcut.EMOJI.canReset(mapOf(Shortcut.TOGGLE to altJ, Shortcut.EMOJI to KeyChord.DEFAULT_TOGGLE)))
    }
}
