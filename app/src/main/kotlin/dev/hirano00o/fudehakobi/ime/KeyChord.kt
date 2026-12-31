package dev.hirano00o.fudehakobi.ime

import android.view.KeyEvent

/**
 * キーの組み合わせ。[code] は [KeyEvent] のキーの番号、[modifiers] は一緒に押す修飾キー
 * （[KeyMapper.chord] が、左右の区別と CapsLock などの状態を落とした値）。
 */
internal data class KeyChord(val code: Int, val modifiers: Int) {
    /**
     * 設定画面で、ある役目のキーとして登録してよいか。登録すると、その組み合わせはほかに使えなくなる。
     * ふつうの入力に使うキー（[plainInput]。文字、Enter、Space、矢印など）は、Ctrl、Alt、Meta、Fn と一緒のときだけ
     * 登録できる。ほかの役目に使っている組み合わせ（[taken]）は登録できない。
     * 番号のないキー（[KeyEvent.KEYCODE_UNKNOWN]）も登録できない（保存すると、登録なしと区別できない）。
     */
    fun canRegister(plainInput: Boolean, taken: Collection<KeyChord>): Boolean =
        code != KeyEvent.KEYCODE_UNKNOWN && this !in taken && (modifiers and COMMAND_MASK != 0 || !plainInput)

    companion object {
        /** 日本語入力と英数入力を切り替えるキーの、初めの設定。US 配列には専用キーがないので Ctrl+Space を使う。 */
        val DEFAULT_TOGGLE = KeyChord(KeyEvent.KEYCODE_SPACE, KeyEvent.META_CTRL_ON)

        private const val COMMAND_MASK =
            KeyEvent.META_CTRL_ON or KeyEvent.META_ALT_ON or KeyEvent.META_META_ON or KeyEvent.META_FUNCTION_ON
    }
}
