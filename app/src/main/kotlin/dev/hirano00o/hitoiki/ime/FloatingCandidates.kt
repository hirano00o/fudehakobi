package dev.hirano00o.hitoiki.ime

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.CursorAnchorInfo
import android.widget.PopupWindow
import dev.hirano00o.hitoiki.core.CandidatePlacement
import dev.hirano00o.hitoiki.core.ViewState

/**
 * 候補欄を、入力中の文字の近くに浮かせて出す。
 *
 * 位置は、アプリが知らせるカーソルの情報（[CursorAnchorInfo]）から決める。知らせないアプリでは出せないので、
 * 呼び出し側が画面下部の候補欄を使う。
 */
internal class FloatingCandidates(private val context: Context, private val onSelect: (Int) -> Unit) {
    private data class Anchor(val x: Int, val top: Int, val bottom: Int)

    private var view = CandidateView(context, onSelect = onSelect)

    /** 候補を縦に並べるか。変えると、中身を作り直す。 */
    var vertical = false
        set(value) {
            if (field == value) return
            field = value
            recreateView()
        }
    private val gap = (4 * context.resources.displayMetrics.density).toInt()

    /** 1 行分の高さ。[CandidateView] の行の最小の高さと同じ。 */
    private val minHeight = (CandidateView.ROW_HEIGHT_DP * context.resources.displayMetrics.density).toInt()
    private val popup = PopupWindow(view, WRAP_CONTENT, WRAP_CONTENT).apply {
        // IME のウィンドウは画面の下端にある。その外（上）に出すので、親の範囲で切り取らせない。
        isClippingEnabled = false
        inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
        elevation = gap.toFloat()
    }
    private var anchor: Anchor? = null
    private var parent: View? = null

    val hasAnchor: Boolean get() = anchor != null
    val isShowing: Boolean get() = popup.isShowing

    /** 未確定文字列の先頭、なければカーソルの位置を覚える。出ている間は追従する。 */
    fun updateAnchor(info: CursorAnchorInfo) {
        val bounds = info.composingTextStart.takeIf { it >= 0 }?.let { info.getCharacterBounds(it) }
        val points = when {
            bounds != null -> floatArrayOf(bounds.left, bounds.top, bounds.left, bounds.bottom)

            !info.insertionMarkerHorizontal.isNaN() && !info.insertionMarkerTop.isNaN() &&
                !info.insertionMarkerBottom.isNaN() -> floatArrayOf(
                info.insertionMarkerHorizontal,
                info.insertionMarkerTop,
                info.insertionMarkerHorizontal,
                info.insertionMarkerBottom,
            )

            else -> null
        }
        if (points == null) {
            // 位置のない知らせ。出ている間は、覚えていた位置に出したままにする。
            if (!popup.isShowing) anchor = null
            return
        }
        info.matrix.mapPoints(points)
        anchor = Anchor(points[0].toInt(), points[1].toInt(), points[3].toInt())
        // 置けなくなったら閉じる。次に候補欄を出すときに、画面の最下部に切り替わる。
        if (popup.isShowing && parent?.let(::place) != true) dismiss()
    }

    /** 画面の向きや配色が変わった。色と大きさを取り直すために、中身を作り直す。位置は覚えたままにする。 */
    fun recreateView() {
        dismiss()
        view = CandidateView(context, vertical, onSelect)
        popup.contentView = view
    }

    /** 入力欄が変わった。前の欄の位置は使わない。 */
    fun clear() {
        anchor = null
        dismiss()
    }

    /**
     * 出せたら true。位置が分からない、[parent] がウィンドウに付いていない、文字の上下に 1 行分の空きがない、
     * のどれかなら出さない。
     */
    fun show(parent: View, state: ViewState, japanese: Boolean, preedit: String?): Boolean {
        if (anchor == null || parent.windowToken == null) return false
        view.show(state, japanese, preedit)
        if (!place(parent)) {
            dismiss()
            return false
        }
        this.parent = parent
        return true
    }

    fun dismiss() {
        parent = null
        if (popup.isShowing) popup.dismiss()
    }

    /** 置けたら true。文字の上下に 1 行分の空きがなければ置かない。 */
    private fun place(parent: View): Boolean {
        val a = anchor ?: return false
        val metrics = parent.resources.displayMetrics
        val origin = IntArray(2).also(parent::getLocationOnScreen)
        // IME のウィンドウより上に収める。ウィンドウの位置がまだ決まっていなければ、画面の高さを使う。
        val areaBottom = if (origin[1] > 0) origin[1] else metrics.heightPixels
        val maxHeight = CandidatePlacement.maxHeight(a.top, a.bottom, areaBottom, gap)
        if (maxHeight < minHeight) return false
        view.measure(
            MeasureSpec.makeMeasureSpec(metrics.widthPixels, MeasureSpec.AT_MOST),
            // 縦に並べて高くなるときは、文字に重ならない高さまでにして中をスクロールさせる。
            MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST),
        )
        val width = view.measuredWidth
        val height = view.measuredHeight
        val p = CandidatePlacement.place(a.x, a.top, a.bottom, width, height, metrics.widthPixels, areaBottom, gap)
        // 位置は、親のウィンドウの左上からの相対で渡す。
        val x = p.x - origin[0]
        val y = p.y - origin[1]
        if (popup.isShowing) {
            popup.update(x, y, width, height)
        } else {
            popup.width = width
            popup.height = height
            popup.showAtLocation(parent, Gravity.NO_GRAVITY, x, y)
        }
        return true
    }
}
