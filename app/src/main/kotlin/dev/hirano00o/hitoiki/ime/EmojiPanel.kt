package dev.hirano00o.hitoiki.ime

import android.content.Context
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.emoji2.emojipicker.EmojiPickerView

/**
 * 絵文字の一覧。入力ビューの中に置き、絵文字キーで出し入れする。
 *
 * 中身は AndroidX の絵文字ピッカー。最初に出すときに作る。作れなかったときは、何も出さない。
 */
internal class EmojiPanel(context: Context, private val onPick: (String) -> Unit) : FrameLayout(context) {
    private var picker: View? = null
    private var failed = false

    val isShown: Boolean get() = visibility == VISIBLE

    init {
        visibility = GONE
    }

    /** 出せたら true。 */
    fun show(): Boolean {
        if (picker == null && !failed) picker = create()
        if (picker == null) return false
        visibility = VISIBLE
        return true
    }

    fun hide() {
        visibility = GONE
    }

    private fun create(): View? = try {
        EmojiPickerView(context).apply {
            setOnEmojiPickedListener { onPick(it.emoji) }
        }.also { addView(it, LayoutParams(MATCH_PARENT, (HEIGHT_DP * resources.displayMetrics.density).toInt())) }
    } catch (e: RuntimeException) {
        // テーマの属性が足りないなどで、部品を作れないことがある。IME ごと落とさない。
        failed = true
        Log.e(TAG, "絵文字の一覧を作れない", e)
        null
    }

    private companion object {
        const val TAG = "HitoikiIme"
        const val HEIGHT_DP = 280
    }
}
