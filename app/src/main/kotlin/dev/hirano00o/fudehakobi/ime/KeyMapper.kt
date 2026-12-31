package dev.hirano00o.fudehakobi.ime

import android.view.KeyCharacterMap
import android.view.KeyEvent
import dev.hirano00o.fudehakobi.core.ImeKey
import dev.hirano00o.fudehakobi.core.SpecialKey

/**
 * 物理キーボードの打鍵を [ImeKey] に直す。
 *
 * 文字は Android のキーボードレイアウトから得るので、US 配列は端末側の設定に従う。
 */
internal object KeyMapper {
    fun map(event: KeyEvent): ImeKey? {
        if (event.isMetaPressed) return null
        SPECIAL[event.keyCode]?.let {
            return ImeKey(special = it, shift = event.isShiftPressed, ctrl = event.isCtrlPressed, alt = event.isAltPressed)
        }
        val shiftState = event.metaState and
            (KeyEvent.META_SHIFT_MASK or KeyEvent.META_CAPS_LOCK_ON or KeyEvent.META_NUM_LOCK_ON)
        val code = event.getUnicodeChar(shiftState)
        if (code and KeyCharacterMap.COMBINING_ACCENT != 0 || code !in 0x21..0x7E) return null
        return ImeKey(char = code.toChar(), ctrl = event.isCtrlPressed, alt = event.isAltPressed)
    }

    /** 文字以外のキー。当たらなければ null。 */
    fun special(keyCode: Int): SpecialKey? = SPECIAL[keyCode]

    /**
     * 日本語入力と英数入力の切り替え。設定画面で登録した組み合わせ（[toggle]。初めは Ctrl+Space）か、
     * 全角／半角キー。
     */
    fun isToggle(event: KeyEvent, toggle: KeyChord): Boolean =
        event.keyCode == KeyEvent.KEYCODE_ZENKAKU_HANKAKU || chord(event) == toggle

    /** 打鍵を、比べられる組み合わせに直す。修飾キーは、左右の区別と、CapsLock などの状態を落とす。 */
    fun chord(event: KeyEvent): KeyChord =
        KeyChord(event.keyCode, KeyEvent.normalizeMetaState(event.metaState) and CHORD_MASK)

    /** ふつうの入力に使うキー（文字、Enter、Space、矢印など）。修飾キーなしでは、ほかの役目に登録させない。 */
    fun isPlainInput(event: KeyEvent): Boolean = event.isPrintingKey || event.keyCode in SPECIAL

    private const val CHORD_MASK = KeyEvent.META_SHIFT_ON or KeyEvent.META_CTRL_ON or KeyEvent.META_ALT_ON or
        KeyEvent.META_META_ON or KeyEvent.META_FUNCTION_ON or KeyEvent.META_SYM_ON

    private val SPECIAL = mapOf(
        KeyEvent.KEYCODE_SPACE to SpecialKey.SPACE,
        KeyEvent.KEYCODE_ENTER to SpecialKey.ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER to SpecialKey.ENTER,
        KeyEvent.KEYCODE_DEL to SpecialKey.BACKSPACE,
        KeyEvent.KEYCODE_FORWARD_DEL to SpecialKey.DELETE,
        KeyEvent.KEYCODE_ESCAPE to SpecialKey.ESCAPE,
        KeyEvent.KEYCODE_TAB to SpecialKey.TAB,
        KeyEvent.KEYCODE_DPAD_LEFT to SpecialKey.LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT to SpecialKey.RIGHT,
        KeyEvent.KEYCODE_DPAD_UP to SpecialKey.UP,
        KeyEvent.KEYCODE_DPAD_DOWN to SpecialKey.DOWN,
        KeyEvent.KEYCODE_MOVE_HOME to SpecialKey.HOME,
        KeyEvent.KEYCODE_MOVE_END to SpecialKey.END,
        KeyEvent.KEYCODE_PAGE_UP to SpecialKey.PAGE_UP,
        KeyEvent.KEYCODE_PAGE_DOWN to SpecialKey.PAGE_DOWN,
        KeyEvent.KEYCODE_F6 to SpecialKey.F6,
        KeyEvent.KEYCODE_F7 to SpecialKey.F7,
        KeyEvent.KEYCODE_F8 to SpecialKey.F8,
        KeyEvent.KEYCODE_F9 to SpecialKey.F9,
        KeyEvent.KEYCODE_F10 to SpecialKey.F10,
    )
}
