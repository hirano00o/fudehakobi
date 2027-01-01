package dev.hirano00o.fudehakobi.ime

import android.util.Log
import android.view.KeyEvent

/** 記録の札。`adb logcat -s FudehakobiIme` で見る。 */
internal const val TRACE_TAG = "FudehakobiIme"

/**
 * 表示の不具合を調べるための記録。`adb shell setprop log.tag.FudehakobiIme DEBUG` で有効になる。
 * 入力内容（読み、変換結果、左文脈、どの文字のキーを押したか）は出さない。件数、表示の状態、欄の種類、
 * 文字以外のキーの名前（ENTER、矢印、修飾キーなど）を出す。
 * 行の数と時刻から、打鍵の回数と間隔は分かる。
 */
internal inline fun trace(message: () -> String) {
    if (tracing) Log.d(TRACE_TAG, message())
}

internal val tracing get() = Log.isLoggable(TRACE_TAG, Log.DEBUG)

/** 受け取ったキーの記録に出す文を作る。パスワードなどの欄で出さない判断は、呼び出し側がする。 */
internal object KeyTrace {
    /** KeyEvent の公開されていない META_CAP_LOCKED。大文字か小文字かが分かるので、記録から除く。 */
    private const val META_CAP_LOCKED = 0x100

    /**
     * 文字のキーは、修飾キーと一緒でも `char` とだけ出す。Shift と CapsLock は、大文字か小文字かが
     * 分かるので出さない。
     */
    fun message(what: String, event: KeyEvent, wasJapanese: Boolean, raw: Boolean, consumed: Boolean): String {
        val key = if (event.isPrintingKey) "char" else KeyEvent.keyCodeToString(event.keyCode)
        val modifiers = loggedModifiers(event.metaState)
        return "$what key=$key modifiers=0x${modifiers.toString(16)} repeat=${event.repeatCount} " +
            "source=0x${event.source.toString(16)} device=${event.deviceId} flags=0x${event.flags.toString(16)} " +
            "japanese=$wasJapanese raw=$raw consumed=$consumed"
    }

    /** 記録に出す修飾キー。Shift と CapsLock を落とす。 */
    fun loggedModifiers(metaState: Int): Int =
        metaState and (KeyEvent.META_SHIFT_MASK or KeyEvent.META_CAPS_LOCK_ON or META_CAP_LOCKED).inv()
}
