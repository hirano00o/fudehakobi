package dev.hirano00o.fudehakobi.ime

import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.PopupWindow

/** IME のウィンドウに付けて、アプリの画面の上に浮かせる枠。候補一覧と絵文字の一覧が使う。 */
internal object ImePopup {
    fun create(content: View?, elevation: Float) = PopupWindow(content, WRAP_CONTENT, WRAP_CONTENT).apply {
        // IME のウィンドウは画面の下端にある。その外（上）に出すので、親の範囲で切り取らせない。
        isClippingEnabled = false
        inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
        this.elevation = elevation
    }

    /** [parent]（IME のウィンドウ）の、画面の上での左上の位置。 */
    fun origin(parent: View) = IntArray(2).also(parent::getLocationOnScreen)

    /** 浮かせる枠を収める範囲の下端。IME のウィンドウより上に収める。ウィンドウの位置がまだ決まっていなければ、画面の高さを使う。 */
    fun areaBottom(parent: View, origin: IntArray) =
        if (origin[1] > 0) origin[1] else parent.resources.displayMetrics.heightPixels

    /** 画面の上での位置 ([x], [y]) に出す。出ていれば動かす。 */
    fun PopupWindow.placeOnScreen(parent: View, origin: IntArray, x: Int, y: Int, width: Int, height: Int) {
        // 位置は、親のウィンドウの左上からの相対で渡す。
        if (isShowing) {
            update(x - origin[0], y - origin[1], width, height)
        } else {
            this.width = width
            this.height = height
            showAtLocation(parent, Gravity.NO_GRAVITY, x - origin[0], y - origin[1])
        }
    }
}
