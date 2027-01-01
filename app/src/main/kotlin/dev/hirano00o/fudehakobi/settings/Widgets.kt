package dev.hirano00o.fudehakobi.settings

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

private const val PAGE_PADDING_DP = 16
private const val SLIDER_STEP_MS = 50

/** 種別の見出しの上下の空き。上を広く取って、見出しを下の項目に寄せる。 */
private const val SECTION_GAP_ABOVE_DP = 24
private const val SECTION_GAP_BELOW_DP = 6
private const val SECTION_TEXT_SP = 18f

/** 画面の項目を縦に並べる枠。まわりに余白を付ける。 */
internal fun Context.pageColumn(): LinearLayout {
    val pad = (PAGE_PADDING_DP * resources.displayMetrics.density).toInt()
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, pad, pad, pad)
    }
}

/** 種別の見出しを [column] に足す。上を空けて、前の種別と分ける。 */
internal fun Context.section(column: LinearLayout, title: String) {
    val density = resources.displayMetrics.density
    // 最初の見出しの上は、画面の余白だけにする。
    val above = if (column.childCount == 0) 0 else (SECTION_GAP_ABOVE_DP * density).toInt()
    column.addView(
        TextView(this).apply {
            text = title
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, SECTION_TEXT_SP)
            setPadding(0, above, 0, (SECTION_GAP_BELOW_DP * density).toInt())
            isAccessibilityHeading = true
        },
    )
}

internal fun Context.button(label: String, onClick: () -> Unit) = Button(this).apply {
    text = label
    setOnClickListener { onClick() }
}

/** [minMs] から [maxMs] までを [SLIDER_STEP_MS] 刻みで選ぶつまみと、いまの値の表示を [column] に足す。 */
internal fun Context.slider(column: LinearLayout, label: String, minMs: Int, maxMs: Int, value: Int, onChange: (Int) -> Unit) {
    val text = TextView(this)
    fun show(ms: Int) {
        text.text = "$label: $ms ms"
    }
    show(value)
    column.addView(text)
    column.addView(
        SeekBar(this).apply {
            max = (maxMs - minMs) / SLIDER_STEP_MS
            progress = (value - minMs) / SLIDER_STEP_MS
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, step: Int, fromUser: Boolean) {
                    val ms = minMs + step * SLIDER_STEP_MS
                    onChange(ms)
                    show(ms)
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        },
    )
}

internal fun Context.toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
    text = label
    isChecked = value
    setOnCheckedChangeListener { _, checked -> onChange(checked) }
}
