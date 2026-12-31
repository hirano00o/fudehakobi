package dev.hirano00o.fudehakobi.ime

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.hirano00o.fudehakobi.core.ViewState

/**
 * 状態、未確定文字列（アプリ側に出せないとき）、候補を並べる。
 *
 * [vertical] が false なら横 1 行、true なら 1 件ずつ縦に並べる。はみ出す分はスクロールする。
 */
internal class CandidateView(
    context: Context,
    private val vertical: Boolean = false,
    private val onSelect: (Int) -> Unit,
) : FrameLayout(context) {
    private val row = LinearLayout(context).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(ROW_HEIGHT_DP)
    }
    private val scroller: FrameLayout = if (vertical) {
        ScrollView(context).apply { isVerticalScrollBarEnabled = false }
    } else {
        HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
    }

    init {
        setBackgroundColor(color(android.R.attr.colorBackground, Color.WHITE))
        scroller.addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(scroller, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun show(state: ViewState, japanese: Boolean, preedit: String?) {
        row.removeAllViews()
        val status = when {
            !japanese -> "A"
            state.corrected -> "AI"
            else -> "あ"
        }
        row.addView(label(status, bold = true))
        if (!preedit.isNullOrEmpty()) row.addView(label(preedit))
        if (state.corrected) row.addView(label("Space で戻す", dim = true))

        var focused: View? = null
        for (c in state.candidates) {
            val selected = c.id == state.focusedCandidate
            val v = label(if (c.description.isEmpty()) c.value else "${c.value}  ${c.description}", bold = selected)
            if (selected) {
                v.setBackgroundColor(color(android.R.attr.colorControlHighlight, Color.LTGRAY))
                focused = v
            }
            v.setOnClickListener { onSelect(c.id) }
            row.addView(v)
        }
        post {
            focused?.let {
                val rect = if (vertical) Rect(0, it.top, it.width, it.bottom) else Rect(it.left, 0, it.right, it.height)
                scroller.requestChildRectangleOnScreen(row, rect, true)
            } ?: scroller.scrollTo(0, 0)
        }
    }

    private fun label(text: String, bold: Boolean = false, dim: Boolean = false) = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTextColor(color(if (dim) android.R.attr.textColorSecondary else android.R.attr.textColorPrimary, Color.BLACK))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        maxLines = 1
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun color(attr: Int, fallback: Int): Int {
        val a = context.obtainStyledAttributes(intArrayOf(attr))
        return try {
            a.getColor(0, fallback)
        } finally {
            a.recycle()
        }
    }

    companion object {
        /** 1 行の最小の高さ。 */
        const val ROW_HEIGHT_DP = 44
    }
}
