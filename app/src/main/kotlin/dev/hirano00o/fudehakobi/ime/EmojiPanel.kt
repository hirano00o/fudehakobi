package dev.hirano00o.fudehakobi.ime

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.emoji2.emojipicker.EmojiPickerView
import androidx.emoji2.emojipicker.RecentEmojiProvider

/**
 * 絵文字の一覧。アプリの画面の上に浮かせて出し、絵文字キーで出し入れする。右上の ✕ でも閉じられる。
 * 見出しをドラッグすると動かせる。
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
    private var parent: View? = null

    /** 利用者がドラッグで動かした分。既定の位置（画面の下寄り）からのずれ。 */
    private var movedX = 0
    private var movedY = 0

    /** いま出している位置の、既定の位置からのずれ。画面の端で止めた後の値。 */
    private var shownMovedX = 0
    private var shownMovedY = 0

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
        val origin = ImePopup.origin(parent)
        val areaBottom = ImePopup.areaBottom(parent, origin) - (BOTTOM_GAP_DP * metrics.density).toInt()
        val width = metrics.widthPixels - margin * 2
        val height = minOf((HEIGHT_DP * metrics.density).toInt(), areaBottom - margin)
        if (height <= 0) return false
        this.parent = parent
        // 利用者が動かした分をずらす。画面の外には出さない。
        // 上は、ステータスバーの下まで。見出しが隠れると、つかんで戻せなくなる。
        val top = statusBarHeight(parent)
        val x = (margin + movedX).coerceIn(0, maxOf(0, metrics.widthPixels - width))
        val y = (areaBottom - height + movedY).coerceIn(top, maxOf(top, metrics.heightPixels - height))
        // 画面の端で止まった分を超えて覚えない。次に動かすときに、指にすぐ付いてくるようにする。
        shownMovedX = x - margin
        shownMovedY = y - (areaBottom - height)
        with(ImePopup) { p.placeOnScreen(parent, origin, x, y, width, height) }
        return true
    }

    /** ステータスバーの高さ。IME のウィンドウから分からないときは、よくある高さを使う。 */
    private fun statusBarHeight(parent: View): Int {
        val inset = parent.rootWindowInsets?.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())?.top ?: 0
        return if (inset > 0) inset else (STATUS_BAR_DP * parent.resources.displayMetrics.density).toInt()
    }

    /**
     * 見出しをドラッグして、一覧を動かす。一覧が入力欄に重なるアプリがあるので、利用者がどけられるようにする。
     * 動かした分は、IME が動いている間は覚えておく。
     */
    private inner class Drag : View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var baseX = 0
        private var baseY = 0

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    baseX = movedX
                    baseY = movedY
                }

                MotionEvent.ACTION_MOVE -> {
                    movedX = baseX + (event.rawX - startX).toInt()
                    movedY = baseY + (event.rawY - startY).toInt()
                    parent?.let(::show)
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    movedX = shownMovedX
                    movedY = shownMovedY
                }
            }
            return true
        }
    }

    fun hide() {
        parent = null
        popup?.takeIf { it.isShowing }?.dismiss()
    }

    /** 画面の向きや配色が変わった。色と大きさを取り直すために、次に出すときに作り直す。 */
    fun reset() {
        hide()
        // 中のピッカーは、枠から外して手放す。
        (popup?.contentView as? ViewGroup)?.removeAllViews()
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
                    setOnTouchListener(Drag())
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
                            gravity = Gravity.CENTER
                            minWidth = (CLOSE_DP * density).toInt()
                            minHeight = (CLOSE_DP * density).toInt()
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
        ImePopup.create(frame, ELEVATION_DP * density)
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
        private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        override suspend fun getRecentEmojiList(): List<String> =
            prefs.getString(KEY, "").orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }

        override fun recordSelection(emoji: String) {
            if (!mayRecord()) return
            val current = prefs.getString(KEY, "").orEmpty().split(SEPARATOR).filter { it.isNotEmpty() }
            val next = (listOf(emoji) + (current - emoji)).take(MAX_RECENT)
            prefs.edit().putString(KEY, next.joinToString(SEPARATOR)).apply()
        }
    }

    companion object {
        /** 最近使った絵文字を消す。出ている一覧には、[reset] して作り直すまで残る。 */
        fun clearRecent(context: Context) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        }

        private const val PREFS = "emoji"
        private const val TAG = "FudehakobiIme"
        private const val HEIGHT_DP = 360
        private const val MARGIN_DP = 16
        private const val STATUS_BAR_DP = 48

        /** 一覧の下端と、IME のウィンドウの上端（ウィンドウがなければ画面の下端）との間。 */
        private const val BOTTOM_GAP_DP = 32

        /** ✕ の押せる範囲の一辺。 */
        private const val CLOSE_DP = 48
        private const val PADDING_DP = 8
        private const val CORNER_DP = 24f
        private const val ELEVATION_DP = 8f
        private const val TITLE_SP = 18f
        private const val KEY = "recent"
        private const val SEPARATOR = "\n"
        private const val MAX_RECENT = 36
    }
}
