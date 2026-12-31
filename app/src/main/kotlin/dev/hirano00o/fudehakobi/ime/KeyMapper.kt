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

    /** 日本語入力と英数入力の切り替え。US 配列には専用キーがないので Ctrl+Space を使う。 */
    fun isToggle(event: KeyEvent): Boolean = when (event.keyCode) {
        KeyEvent.KEYCODE_SPACE -> event.isCtrlPressed && !event.isShiftPressed && !event.isAltPressed && !event.isMetaPressed
        KeyEvent.KEYCODE_ZENKAKU_HANKAKU -> true
        else -> false
    }

    /** キーの組み合わせを比べるための修飾キー。左右の区別と、CapsLock などの状態を落とす。 */
    fun chordModifiers(event: KeyEvent): Int = KeyEvent.normalizeMetaState(event.metaState) and CHORD_MASK

    /**
     * 絵文字の一覧を出すキーとして登録してよい組み合わせ。
     * 登録すると、その組み合わせはほかに使えなくなる。ふつうの入力（文字、Enter、Space、矢印など）と、
     * 日本語／英数の切り替えは登録させない。Ctrl、Alt、Meta、Fn と一緒なら登録できる。
     */
    fun canBeShortcut(event: KeyEvent): Boolean = !isToggle(event) &&
        (chordModifiers(event) and COMMAND_MASK != 0 || (!event.isPrintingKey && event.keyCode !in SPECIAL))

    private const val COMMAND_MASK =
        KeyEvent.META_CTRL_ON or KeyEvent.META_ALT_ON or KeyEvent.META_META_ON or KeyEvent.META_FUNCTION_ON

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
