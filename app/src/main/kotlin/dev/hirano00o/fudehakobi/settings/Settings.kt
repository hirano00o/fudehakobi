package dev.hirano00o.fudehakobi.settings

import android.content.Context
import android.content.SharedPreferences
import dev.hirano00o.fudehakobi.ime.KeyChord

class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var liveConversion: Boolean by bool("live_conversion", true)
    var correction: Boolean by bool("correction", true)
    var learning: Boolean by bool("learning", true)
    var fullWidthSpace: Boolean by bool("full_width_space", true)

    /** 「、」「。」を打ったら、そこまでを確定する。オフなら読みに入れたまま、続きと一緒に変換し直す。 */
    var commitOnPunctuation: Boolean by bool("commit_on_punctuation", true)

    /** 「！」「？」を打ったら、そこまでを確定する。 */
    var commitOnExclamation: Boolean by bool("commit_on_exclamation", true)

    /** 候補一覧を、入力中の文字の近くに出す。オフなら画面の最下部に出す。 */
    var floatingCandidates: Boolean by bool("floating_candidates", true)

    /** 入力中の文字の近くに出す候補一覧を、縦に並べる。オフなら横 1 行。画面の最下部に出すときは、いつも横 1 行。 */
    var verticalCandidates: Boolean by bool("vertical_candidates", false)

    /**
     * 絵文字の一覧を出すキー。null なら登録なし。
     * キーボードによって絵文字キーが送るものが違うので、設定画面で押して登録する。
     */
    internal var emojiKey: KeyChord? by chord("emoji_key")

    /** 日本語入力と英数入力を切り替えるキー。登録がなければ、初めの設定（Ctrl+Space）。 */
    internal var toggleKey: KeyChord
        get() = registeredToggleKey ?: KeyChord.DEFAULT_TOGGLE
        set(v) {
            registeredToggleKey = v.takeIf { it != KeyChord.DEFAULT_TOGGLE }
        }

    private var registeredToggleKey: KeyChord? by chord("toggle_key")

    var liveDelayMs: Int
        get() = prefs.getInt("live_delay_ms", 200)
        set(v) = prefs.edit().putInt("live_delay_ms", v.coerceIn(0, 2000)).apply()

    /**
     * 学習内容を消すよう頼まれたが、Mozc の分をまだ消していない。IME が動いていないときに頼まれても、
     * 次に動いたときに消せるように、保存しておく。
     */
    var clearLearningPending: Boolean by bool("clear_learning_pending", false)

    /** AI 補正の 1 回の変換にかけてよい時間。超えたら補正を出さない。 */
    var correctionTimeoutMs: Int
        get() = prefs.getInt("correction_timeout_ms", 400).coerceIn(CORRECTION_TIMEOUT_MIN_MS, CORRECTION_TIMEOUT_MAX_MS)
        set(v) = prefs.edit()
            .putInt("correction_timeout_ms", v.coerceIn(CORRECTION_TIMEOUT_MIN_MS, CORRECTION_TIMEOUT_MAX_MS)).apply()

    /** キーの組み合わせを、`<name>_code` と `<name>_modifiers` に保存する。番号が 0 なら登録なし。 */
    private fun chord(name: String) = object : kotlin.properties.ReadWriteProperty<Settings, KeyChord?> {
        override fun getValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>): KeyChord? {
            val code = prefs.getInt("${name}_code", 0)
            return if (code == 0) null else KeyChord(code, prefs.getInt("${name}_modifiers", 0))
        }

        override fun setValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>, value: KeyChord?) =
            prefs.edit().putInt("${name}_code", value?.code ?: 0).putInt("${name}_modifiers", value?.modifiers ?: 0).apply()
    }

    private fun bool(key: String, default: Boolean) = object : kotlin.properties.ReadWriteProperty<Settings, Boolean> {
        override fun getValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, default)
        override fun setValue(thisRef: Settings, property: kotlin.reflect.KProperty<*>, value: Boolean) =
            prefs.edit().putBoolean(key, value).apply()
    }

    companion object {
        const val CORRECTION_TIMEOUT_MIN_MS = 100
        const val CORRECTION_TIMEOUT_MAX_MS = 1000

        /**
         * 設定画面が、登録するキーを受け取っている最中。この間、IME はキーを使わずにアプリへ渡す。
         * IME と設定画面は同じプロセスなので、変数で持つ。保存すると、途中でプロセスが落ちたときに残ってしまう。
         */
        @Volatile
        var capturingKey = false

        /**
         * IME が動いている間だけ入る。[clearLearningPending] を見て、学習内容をその場で消す。
         * 設定画面から、メインスレッドで呼ぶ。
         */
        @Volatile
        var clearLearningNow: (() -> Unit)? = null
    }
}
