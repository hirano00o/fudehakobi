package dev.hirano00o.hitoiki.ime

import android.content.Context
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.emoji2.emojipicker.EmojiPickerView
import androidx.emoji2.emojipicker.RecentEmojiProvider

/**
 * 絵文字の一覧。入力ビューの中に置き、絵文字キーで出し入れする。
 *
 * 中身は AndroidX の絵文字ピッカー。最初に出すときに作る。作れなかったときは、何も出さない。
 *
 * @param mayRecord 選んだ絵文字を「最近使った絵文字」に覚えてよいか。学習を止めている欄では false を返す
 */
internal class EmojiPanel(
    context: Context,
    private val mayRecord: () -> Boolean,
    private val onPick: (String) -> Unit,
) : FrameLayout(context) {
    private var picker: View? = null
    private var failed = false

    val isOpen: Boolean get() = visibility == VISIBLE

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
        // ピッカーの部品は AppCompat のテーマの属性（colorAccent など）を使う。IME のテーマにはないので、かぶせる。
        EmojiPickerView(ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_DayNight)).apply {
            setRecentEmojiProvider(Recent())
            setOnEmojiPickedListener { onPick(it.emoji) }
        }.also { addView(it, LayoutParams(MATCH_PARENT, (HEIGHT_DP * resources.displayMetrics.density).toInt())) }
    } catch (e: RuntimeException) {
        // テーマの属性が足りないなどで、部品を作れないことがある。IME ごと落とさない。
        failed = true
        Log.e(TAG, "絵文字の一覧を作れない", e)
        null
    }

    /**
     * 最近使った絵文字。ピッカーの既定の保存は欄を区別しないので、自前で持つ。
     * 端末の中（アプリの設定の保存先）にだけ置く。
     */
    private inner class Recent : RecentEmojiProvider {
        private val prefs = context.getSharedPreferences("emoji", Context.MODE_PRIVATE)

        override suspend fun getRecentEmojiList(): List<String> =
            prefs.getString(KEY, "").orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }

        override fun recordSelection(emoji: String) {
            if (!mayRecord()) return
            val current = prefs.getString(KEY, "").orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }
            val next = (listOf(emoji) + (current - emoji)).take(MAX_RECENT)
            prefs.edit().putString(KEY, next.joinToString(SEPARATOR)).apply()
        }
    }

    private companion object {
        const val TAG = "HitoikiIme"
        const val HEIGHT_DP = 280
        const val KEY = "recent"
        const val SEPARATOR = "\n"
        const val MAX_RECENT = 36
    }
}
