package dev.hirano00o.fudehakobi.ime

import android.content.Context
import android.view.View

/**
 * 絵文字の一覧（[EmojiPanel]）を、いつ出し入れするかを決める。一覧は IME のウィンドウに付けて浮かせるので、
 * ウィンドウが閉じているときに頼まれたら、開いたときに出す。
 *
 * 一覧の部品は、最初に要るときに作る。[hideIfCreated] と [resetIfCreated] は、作ってあるときだけ触る。
 * ほかの操作は、作っていなければ作る。
 *
 * @param anchor 一覧を付ける IME のウィンドウ。ウィンドウが出ていなければ null
 * @param requestWindow IME のウィンドウを出すよう頼む
 * @param onPick 絵文字を選んだ
 */
internal class EmojiController(
    context: Context,
    private val anchor: () -> View?,
    private val requestWindow: () -> Unit,
    onPick: (String) -> Unit,
) {
    private val panelLazy = lazy { EmojiPanel(context, { mayRecord }, onPick) }
    private val panel by panelLazy

    /** 選んだ絵文字を「最近使った絵文字」に覚えてよい欄か。学習を止めている欄とパスワードなどの欄では覚えない。書くのは、入力欄を選んだとき（onStartInput）だけ。 */
    var mayRecord = false

    /** 絵文字キーを押したが、IME のウィンドウが閉じていた。開いたら絵文字の一覧を出す。 */
    var pending = false
        private set

    val isOpen: Boolean get() = panel.isOpen

    /** 一覧を出し入れする。ウィンドウが閉じていれば出すよう頼み、開いたときに出す（[showPending]）。 */
    fun toggle() {
        if (panel.isOpen) {
            panel.hide()
        } else {
            pending = !show()
            if (pending) requestWindow()
        }
    }

    /** 出せたら true。IME のウィンドウが出ていなければ出せない。 */
    private fun show(): Boolean {
        val parent = anchor() ?: return false
        return panel.show(parent)
    }

    /** 絵文字キーを押したときに IME のウィンドウが閉じていた。開いたので出す。 */
    fun showPending() {
        if (pending && show()) pending = false
    }

    /** 頼まれたまま出せなかった一覧を、後から出さない。 */
    fun cancelPending() {
        pending = false
    }

    /** IME のウィンドウが隠れた。一覧も閉じる。 */
    fun onWindowHidden() {
        panel.hide()
        pending = false
    }

    /** 画面の向きや配色が変わった。次に出すときに作り直す。 */
    fun onConfigurationChanged() {
        panel.reset()
    }

    /** 一覧を作ってあれば、閉じる。 */
    fun hideIfCreated() {
        if (panelLazy.isInitialized()) panel.hide()
    }

    /** 一覧を作ってあれば、次に出すときに作り直す。最近使った絵文字を消した後に、出ている一覧に残さない。 */
    fun resetIfCreated() {
        if (panelLazy.isInitialized()) panel.reset()
    }
}
