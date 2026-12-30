package dev.hirano00o.hitoiki.ime

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.emoji2.emojipicker.EmojiPickerView
import androidx.emoji2.emojipicker.RecentEmojiProvider

/**
 * 絵文字の一覧。アプリの画面の上に浮かせて出し、絵文字キーで出し入れする。右上の ✕ でも閉じられる。
 *
 * 入力ビューの中に置くと、画面の下端に張り付き、背景がなくてアプリの画面が透ける。Gboard と同じく、
 * 背景のある枠に入れて浮かせる。
 *
 * 中身は AndroidX の絵文字ピッカー。最初に出すときに作る。作れなかったときは、何も出さない。
 *
 * @param mayRecord 選んだ絵文字を「最近使った絵文字」に覚えてよいか。学習を止めている欄では false を返す
 */
internal class EmojiPanel(
    private val context: Context,
    private val mayRecord: () -> Boolean,
    private val onPick: (String) -> Unit,
) {
    private var popup: PopupWindow? = null
    private var failed = false

    val isOpen: Boolean get() = popup?.isShowing == true

    /**
     * [parent]（IME のウィンドウ）の上に出す。出せたら true。[parent] がウィンドウに付いていないときと、
     * 中身を作れなかったときは出さない。
     */
    fun show(parent: View): Boolean {
        if (parent.windowToken == null) return false
        if (popup == null && !failed) popup = create()
        val p = popup ?: return false
        val metrics = parent.resources.displayMetrics
        val margin = (MARGIN_DP * metrics.density).toInt()
        val origin = IntArray(2).also(parent::getLocationOnScreen)
        // IME のウィンドウより上に収める。ウィンドウの位置がまだ決まっていなければ、画面の高さを使う。
        val areaBottom = (if (origin[1] > 0) origin[1] else metrics.heightPixels) - (BOTTOM_GAP_DP * metrics.density).toInt()
        val width = metrics.widthPixels - margin * 2
        val height = minOf((HEIGHT_DP * metrics.density).toInt(), areaBottom - margin)
        if (height <= 0) return false
        // 位置は、親のウィンドウの左上からの相対で渡す。
        val x = margin - origin[0]
        val y = areaBottom - height - origin[1]
        if (p.isShowing) {
            p.update(x, y, width, height)
        } else {
            p.width = width
            p.height = height
            p.showAtLocation(parent, Gravity.NO_GRAVITY, x, y)
        }
        return true
    }

    fun hide() {
        popup?.takeIf { it.isShowing }?.dismiss()
    }

    /** 画面の向きや配色が変わった。色と大きさを取り直すために、次に出すときに作り直す。 */
    fun reset() {
        hide()
        popup = null
        failed = false
    }

    private fun create(): PopupWindow? = try {
        // ピッカーの部品は AppCompat のテーマの属性（colorAccent など）を使う。IME のテーマにはないので、かぶせる。
        val themed = ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_DayNight)
        val density = themed.resources.displayMetrics.density
        val pad = (PADDING_DP * density).toInt()
        val frame = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(themed.color(android.R.attr.colorBackground))
                cornerRadius = CORNER_DP * density
            }
            // 角の丸みで中身を切り取る。
            clipToOutline = true
            addView(
                LinearLayout(themed).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(pad * 2, pad, pad, pad)
                    addView(
                        TextView(themed).apply {
                            text = "絵文字"
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
                        },
                        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
                    )
                    addView(
                        TextView(themed).apply {
                            text = "✕"
                            contentDescription = "絵文字の一覧を閉じる"
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, TITLE_SP)
                            setPadding(pad * 2, pad, pad * 2, pad)
                            setOnClickListener { hide() }
                        },
                    )
                },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
            addView(
                EmojiPickerView(themed).apply {
                    setRecentEmojiProvider(Recent())
                    setOnEmojiPickedListener { onPick(it.emoji) }
                },
                LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f),
            )
        }
        PopupWindow(frame, WRAP_CONTENT, WRAP_CONTENT).apply {
            // IME のウィンドウは画面の下端にある。その外（上）に出すので、親の範囲で切り取らせない。
            isClippingEnabled = false
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            elevation = ELEVATION_DP * density
        }
    } catch (e: RuntimeException) {
        // テーマの属性が足りないなどで、部品を作れないことがある。IME ごと落とさない。
        failed = true
        Log.e(TAG, "絵文字の一覧を作れない", e)
        null
    }

    private fun Context.color(attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) getColor(value.resourceId) else value.data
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
        const val HEIGHT_DP = 360
        const val MARGIN_DP = 16

        /** 画面の下端（ジェスチャーの操作の帯）との間。 */
        const val BOTTOM_GAP_DP = 32
        const val PADDING_DP = 8
        const val CORNER_DP = 24f
        const val ELEVATION_DP = 8f
        const val TITLE_SP = 18f
        const val KEY = "recent"
        const val SEPARATOR = "\n"
        const val MAX_RECENT = 36
    }
}
