package dev.hirano00o.fudehakobi.ime

import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.UnderlineSpan
import dev.hirano00o.fudehakobi.core.Phase
import dev.hirano00o.fudehakobi.core.ViewState

private const val FOCUS_COLOR = 0x553F7FFF
private const val CORRECTED_COLOR = 0x33338D85

/** 入力欄に出す未確定文字列に、下線と、注目している文節、補正した印、カーソルの位置の色を付ける。 */
internal fun composingText(state: ViewState): CharSequence {
    val s = SpannableString(state.text)
    if (s.isEmpty()) return s
    s.setSpan(UnderlineSpan(), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    if (state.corrected) {
        s.setSpan(BackgroundColorSpan(CORRECTED_COLOR), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    var start = 0
    for (segment in state.segments) {
        val end = start + segment.value.length
        if (segment.highlighted) {
            s.setSpan(BackgroundColorSpan(FOCUS_COLOR), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        start = end
    }
    // 途中にあるカーソルは、次の文字に色を付けて示す。
    if (state.phase == Phase.COMPOSING && state.cursor < s.length) {
        s.setSpan(BackgroundColorSpan(FOCUS_COLOR), state.cursor, state.cursor + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return s
}
