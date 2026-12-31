package dev.hirano00o.hitoiki.settings

import android.content.Context
import android.content.SharedPreferences
import dev.hirano00o.hitoiki.core.FeedbackStore
import dev.hirano00o.hitoiki.ime.EmojiPanel
import java.io.File

class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var liveConversion: Boolean by bool("live_conversion", true)
    var correction: Boolean by bool("correction", true)
    var learning: Boolean by bool("learning", true)
    var fullWidthSpace: Boolean by bool("full_width_space", true)

    /** 候補一覧を、入力中の文字の近くに出す。オフなら画面の最下部に出す。 */
    var floatingCandidates: Boolean by bool("floating_candidates", true)

    /** 入力中の文字の近くに出す候補一覧を、縦に並べる。オフなら横 1 行。画面の最下部に出すときは、いつも横 1 行。 */
    var verticalCandidates: Boolean by bool("vertical_candidates", false)

    /**
     * 絵文字の一覧を出すキー（[android.view.KeyEvent] のキーの番号）。0 なら登録なし。
     * キーボードによって絵文字キーが送るものが違うので、設定画面で押して登録する。
     */
    var emojiKeyCode: Int
        get() = prefs.getInt("emoji_key_code", 0)
        set(v) = prefs.edit().putInt("emoji_key_code", v).apply()

    /** [emojiKeyCode] と一緒に押す修飾キー（[dev.hirano00o.hitoiki.ime.KeyMapper.chordModifiers] の値）。 */
    var emojiKeyModifiers: Int
        get() = prefs.getInt("emoji_key_modifiers", 0)
        set(v) = prefs.edit().putInt("emoji_key_modifiers", v).apply()

    var liveDelayMs: Int
        get() = prefs.getInt("live_delay_ms", 200)
        set(v) = prefs.edit().putInt("live_delay_ms", v.coerceIn(0, 2000)).apply()

    /**
     * 学習内容を消すよう頼まれたが、Mozc の分をまだ消していない。IME が動いていないときに頼まれても、
     * 次に動いたときに消せるように、保存しておく。
     */
    var clearLearningPending: Boolean by bool("clear_learning_pending", false)

    private fun bool(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<Settings, Boolean> {
        override fun getValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, default)
        override fun setValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>, value: Boolean) =
            prefs.edit().putBoolean(key, value).apply()
    }

    companion object {
        const val FEEDBACK_FILE = "feedback.tsv"

        /**
         * 設定画面が、絵文字の一覧を出すキーを受け取っている最中。この間、IME はキーを使わずにアプリへ渡す。
         * IME と設定画面は同じプロセスなので、変数で持つ。保存すると、途中でプロセスが落ちたときに残ってしまう。
         */
        @Volatile
        var capturingEmojiKey = false

        /**
         * IME が動いている間だけ入る。[clearLearningPending] を見て、学習内容をその場で消す。
         * 設定画面から、メインスレッドで呼ぶ。
         */
        @Volatile
        var clearLearningNow: (() -> Unit)? = null

        /** ファイルに保存した学習内容（AI 補正の採否、最近使った絵文字）を消す。Mozc の分は、IME でしか消せない。 */
        fun clearStoredLearning(context: Context) {
            FeedbackStore(File(context.noBackupFilesDir, FEEDBACK_FILE)).clear()
            EmojiPanel.clearRecent(context)
        }
    }
}
