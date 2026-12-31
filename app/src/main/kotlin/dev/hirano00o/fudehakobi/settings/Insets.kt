package dev.hirano00o.fudehakobi.settings

import android.view.View
import android.view.WindowInsets

/** 画面の中身が、システムのバーとキーボードに隠れないようにする。 */
internal fun avoidSystemBars(view: View) {
    view.setOnApplyWindowInsetsListener { v, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
        v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
}
