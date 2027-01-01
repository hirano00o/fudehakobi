package dev.hirano00o.fudehakobi.settings

import android.view.KeyEvent
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import dev.hirano00o.fudehakobi.ime.KeyChord
import dev.hirano00o.fudehakobi.ime.KeyMapper

/**
 * 設定画面で登録するキーの役目。[fixedKeyCode] は、登録に関わらず、いつもその役目になるキー。
 * [initial] は初めの設定で、null なら登録なし。
 */
internal enum class Shortcut(
    val title: String,
    val prompt: String,
    val resetLabel: String,
    val fixedKeyCode: Int,
    val initial: KeyChord?,
) {
    TOGGLE(
        "日本語／英数を切り替えるキー",
        "切り替えに使うキーを押してください",
        "日本語／英数を切り替えるキーを初めの設定（Ctrl+Space）に戻す",
        KeyEvent.KEYCODE_ZENKAKU_HANKAKU,
        KeyChord.DEFAULT_TOGGLE,
    ),
    EMOJI(
        "絵文字の一覧を出すキー",
        "キーボードの絵文字キーを押してください",
        "絵文字の一覧を出すキーの登録を消す",
        KeyEvent.KEYCODE_EMOJI_PICKER,
        null,
    ),
    ;

    /**
     * 押されたキー（番号は [keyCode]、組み合わせは [chord]）を、この役目に登録してよいか。[stored] は、役目ごとのいまの登録。
     * ほかの役目に使っているキーは登録させない。いつもその役目になるキー（全角／半角キーなど）も含む。
     */
    fun accepts(keyCode: Int, chord: KeyChord, plainInput: Boolean, stored: (Shortcut) -> KeyChord?): Boolean =
        (entries - this).none { it.fixedKeyCode == keyCode } && chord.canRegister(plainInput, takenByOthers(stored))

    /**
     * 初めの設定に戻してよいか。初めの設定の組み合わせをほかの役目に登録していたら、戻せない
     * （同じ組み合わせが 2 つの役目に付くのを防ぐ）。
     */
    fun canReset(stored: (Shortcut) -> KeyChord?): Boolean =
        initial?.canRegister(plainInput = true, takenByOthers(stored)) ?: true

    /** ほかの役目に登録している組み合わせ。 */
    private fun takenByOthers(stored: (Shortcut) -> KeyChord?): List<KeyChord> = (entries - this).mapNotNull(stored)
}

/**
 * 設定画面の「キーの割り当て」。役目ごとに、いまの登録の表示と、登録するボタン、初めの設定に戻すボタンを出す。
 * 登録するボタンを押した後のキーは、画面が [handle] に渡す。[tryOut] は試し打ちの欄で、切り替えのキーを案内に出す。
 */
internal class ShortcutKeys(private val settings: Settings, private val tryOut: EditText) {
    private val labels = mutableMapOf<Shortcut, TextView>()

    /** 登録するキーを受け取っている最中の、キーの役目。 */
    private var capturing: Shortcut? = null

    /** 登録するキーを受け取っている最中に押されたキー。離したときのキーも、ここで止める。 */
    private var capturedKeyCode = 0

    fun addTo(column: LinearLayout) {
        val context = column.context
        for (shortcut in Shortcut.entries) {
            column.addView(TextView(context).also { labels[shortcut] = it })
            column.addView(context.button("${shortcut.title}を登録する") { capture(shortcut) })
            column.addView(
                context.button(shortcut.resetLabel) {
                    capture(null)
                    show(blocked = shortcut.takeUnless(::reset))
                },
            )
        }
        show()
    }

    /**
     * 登録するキーを受け取る。受け取って止めたら true。修飾キーだけの打鍵は待ち、次のキーと合わせて登録する。
     * 戻るキーは、登録せずにやめる。登録できないキーは登録させず、続けて待つ。
     */
    fun handle(event: KeyEvent): Boolean {
        // 登録に使ったキーは、離すまでここで止める（繰り返しが試し打ちの欄に入らないように）。
        if (capturedKeyCode != 0 && event.keyCode == capturedKeyCode) {
            if (event.action == KeyEvent.ACTION_UP) capturedKeyCode = 0
            return true
        }
        val shortcut = capturing
        if (shortcut == null || event.action != KeyEvent.ACTION_DOWN || KeyEvent.isModifierKey(event.keyCode)) return false
        capturedKeyCode = event.keyCode
        val chord = KeyMapper.chord(event)
        when {
            event.keyCode == KeyEvent.KEYCODE_BACK -> capture(null)

            shortcut.accepts(event.keyCode, chord, KeyMapper.isPlainInput(event), ::stored) -> {
                store(shortcut, chord)
                capture(null)
            }

            else -> show(rejected = true)
        }
        return true
    }

    /** [shortcut] のキーを受け取り始める。null なら、受け取りをやめる。 */
    fun capture(shortcut: Shortcut?) {
        capturing = shortcut
        Settings.capturingKey = shortcut != null
        show()
    }

    private fun stored(shortcut: Shortcut): KeyChord? = when (shortcut) {
        Shortcut.TOGGLE -> settings.toggleKey
        Shortcut.EMOJI -> settings.emojiKey
    }

    private fun store(shortcut: Shortcut, chord: KeyChord?) = when (shortcut) {
        Shortcut.TOGGLE -> settings.toggleKey = chord ?: KeyChord.DEFAULT_TOGGLE
        Shortcut.EMOJI -> settings.emojiKey = chord
    }

    /** [shortcut] を初めの設定に戻す。戻せなければ false を返す（[Shortcut.canReset]）。 */
    private fun reset(shortcut: Shortcut): Boolean {
        if (!shortcut.canReset(::stored)) return false
        store(shortcut, shortcut.initial)
        return true
    }

    /** [rejected] は、押されたキーを登録できなかったとき。[blocked] は、初めの設定に戻せなかった役目。 */
    private fun show(rejected: Boolean = false, blocked: Shortcut? = null) {
        for ((shortcut, label) in labels) {
            val chord = stored(shortcut)
            label.text = "${shortcut.title}: " + when {
                shortcut == blocked ->
                    "初めの設定に戻せません。その組み合わせを、ほかのキーに登録しています（いまは ${chord?.let(::name)}）"

                shortcut == capturing && rejected ->
                    "そのキーは登録できません（ふつうの入力に使うキーか、ほかに登録したキー）。${shortcut.prompt}（戻るでやめる）"

                shortcut == capturing -> "${shortcut.prompt}（戻るでやめる）"

                chord == null -> "登録なし"

                chord == shortcut.initial -> "${name(chord)}（初めの設定）"

                else -> "登録済み（${name(chord)}）。この組み合わせは、ほかの入力には使えなくなります"
            }
        }
        tryOut.hint = "ここで試し打ち（${name(settings.toggleKey)} で日本語／英数）"
    }

    private fun name(chord: KeyChord): String {
        val modifiers = MODIFIER_NAMES.filter { chord.modifiers and it.first != 0 }.map { it.second }
        return (modifiers + KeyEvent.keyCodeToString(chord.code).removePrefix("KEYCODE_")).joinToString(" + ")
    }

    private companion object {
        /** 設定画面に出す、修飾キーの名前。 */
        val MODIFIER_NAMES = listOf(
            KeyEvent.META_CTRL_ON to "Ctrl",
            KeyEvent.META_ALT_ON to "Alt",
            KeyEvent.META_SHIFT_ON to "Shift",
            KeyEvent.META_META_ON to "Meta",
            KeyEvent.META_FUNCTION_ON to "Fn",
            KeyEvent.META_SYM_ON to "Sym",
        )
    }
}
