package dev.hirano00o.fudehakobi.ime

import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.CursorAnchorInfo
import dev.hirano00o.fudehakobi.core.Phase
import dev.hirano00o.fudehakobi.core.ViewState

/**
 * 候補欄を出し入れする。画面下部の候補欄（[CandidateView]）と、入力中の文字の近くに浮かせる候補欄
 * （[FloatingCandidates]）のどちらに出すかを決め、IME のウィンドウが閉じていれば、出すよう頼む。
 *
 * [ime] の公開のメソッド（window、isShowInputRequested、isInputViewShown、setCandidatesViewShown、
 * setExtractViewShown、requestShowSelf、resources）を直接呼ぶ。呼ぶ順番と回数に意味があるので
 * （[show] の説明）、変えるときは実機で確かめる。
 *
 * @param onSelect 候補を選んだ
 * @param raw いまの入力欄が、未確定文字列をアプリに出せない欄か
 * @param japanese いま日本語入力か
 * @param evaluateInput 枠組みの既定の、入力ビューを出すかの判定。記録に出すだけ
 */
internal class CandidateStrip(
    private val ime: InputMethodService,
    private val onSelect: (Int) -> Unit,
    private val raw: () -> Boolean,
    private val japanese: () -> Boolean,
    private val evaluateInput: () -> Boolean,
) {
    private var candidateView: CandidateView? = null
    private val floating = FloatingCandidates(ime, onSelect)
    private var showSelfRequested = false

    /** 候補欄を、入力中の文字の近くに出す設定か。入力欄を選んだときに決める。 */
    var floatingEnabled = false

    /** 浮かせる候補欄で、候補を縦に並べるか。 */
    var vertical: Boolean
        get() = floating.vertical
        set(value) {
            floating.vertical = value
        }

    /** 画面下部の候補欄を作る。枠組みが、候補欄を求めたときに呼ぶ。 */
    fun createView(): View = CandidateView(ime, onSelect = onSelect).also { candidateView = it }

    /** 入力欄が変わった。前の欄の位置と、ウィンドウを頼んだ覚えを捨てて、隠す。 */
    fun onStartInput() {
        showSelfRequested = false
        floating.clear()
        show(null)
    }

    /** システムの要求でウィンドウが開いた。次に閉じられたら、また頼めるようにする。 */
    fun onStartInputView() {
        showSelfRequested = false
    }

    /** アプリからカーソルの位置が届いた。 */
    fun updateAnchor(info: CursorAnchorInfo) {
        if (floatingEnabled) floating.updateAnchor(info)
    }

    /** 画面の向きや配色が変わった。浮かせる候補欄を作り直す。 */
    fun onConfigurationChanged() {
        floating.recreateView()
    }

    /** 浮かせた候補欄を閉じる。画面下部の候補欄には触らない。 */
    fun dismissFloating() {
        floating.dismiss()
    }

    /**
     * 候補欄に [state] を出す。null なら隠す。
     *
     * 設定が「入力中の文字の近く」で、アプリからカーソルの位置が届いていれば、浮かせて出す（[FloatingCandidates]）。
     * そうでなければ、画面下部の候補欄に出す。
     *
     * 候補欄の親（枠組みの fullscreenArea）の表示は、枠組みが全画面かどうかを決めたときの候補欄の状態に
     * 合わせたきり、[InputMethodService.setCandidatesViewShown] では変わらない。候補欄を隠した状態で決まると、
     * 後から出しても親が隠れたままで見えない。[InputMethodService.setExtractViewShown] を切り替えると枠組みが
     * 親の表示を合わせ直すので、往復させて元の値に戻す。全画面にはしないので、抽出表示そのものには影響しない。
     *
     * 利用者が戻る操作などで IME のウィンドウを閉じた後は、IME の側から候補欄だけを出しても画面に出ない。
     * システムにウィンドウを出すよう頼み直す。頼むのは、入力欄ごと、閉じるたびに 1 回。変換が終わっても閉じ直さない。入力欄に入った直後と同じ状態に戻る。
     */
    fun show(state: ViewState?) {
        val shown = state != null
        val preedit = if (raw()) state?.text else null
        val decor = ime.window?.window?.decorView
        // ウィンドウが要求済みでない間（出し直しを頼んで待っている間を含む）は、浮かせない。
        // 下で候補欄を隠すとウィンドウごと閉じ、浮かせた表示も一緒に消える。
        val floated = state != null && floatingEnabled && decor != null && ime.isShowInputRequested &&
            ime.window?.isShowing == true &&
            floating.show(decor, state, japanese(), preedit)
        if (!floated) floating.dismiss()
        if (state != null && !floated) candidateView?.show(state, japanese(), preedit)
        ime.setCandidatesViewShown(shown && !floated)
        ime.setExtractViewShown(false)
        ime.setExtractViewShown(true)
        if (ime.isShowInputRequested) {
            showSelfRequested = false
        } else if (shown && !showSelfRequested) {
            // 頼みは後から届く。届くまでの間や、通らなかったときに、打鍵のたびに頼み直さない。
            showSelfRequested = true
            trace { "requestShowSelf" }
            ime.requestShowSelf(0)
        }
    }

    /** 変換の状態に合わせて、候補欄を出すか隠す。出すのは、候補か補正があるときと、未確定文字列をアプリに出せない欄。 */
    fun update(state: ViewState) {
        val visible = state.phase != Phase.IDLE &&
            (raw() || state.candidates.isNotEmpty() || state.corrected)
        show(if (visible) state else null)
        trace {
            "strip phase=${state.phase} segments=${state.segments.size} candidates=${state.candidates.size} " +
                "focused=${state.focusedCandidate != null} corrected=${state.corrected} want=$visible ${windowState()}"
        }
        // 配置が済んだ後の状態も見る。記録しないときは、処理を積まない。
        if (visible && tracing) candidateView?.post { trace { "strip after layout ${windowState()}" } }
    }

    /** 記録に出す、ウィンドウと候補欄の表示の状態。入力内容は含まない。 */
    fun windowState(): String {
        val strip = candidateView
        val decor = ime.window?.window?.decorView
        val config = ime.resources.configuration
        return "inputRequested=${ime.isShowInputRequested} inputShown=${ime.isInputViewShown} " +
            "evaluateInput=${evaluateInput()} keyboard=${config.keyboard} hardHidden=${config.hardKeyboardHidden} " +
            "window=${ime.window?.isShowing} decorHeight=${decor?.height} " +
            "imeInset=${decor?.rootWindowInsets?.isVisible(WindowInsets.Type.ime())} " +
            "stripAttached=${strip?.isAttachedToWindow} stripParentShown=${(strip?.parent as? View)?.isShown} " +
            "areaVisibility=${(strip?.parent?.parent as? View)?.visibility} " +
            "stripShown=${strip?.isShown} stripSize=${strip?.width}x${strip?.height} " +
            "floating=${floating.isShowing} anchor=${floating.hasAnchor}"
    }
}
