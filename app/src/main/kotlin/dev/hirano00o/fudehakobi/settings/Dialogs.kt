package dev.hirano00o.fudehakobi.settings

import android.app.Activity
import android.app.AlertDialog
import android.widget.TextView

/** [text] を、小さな窓で出す。ほかへ写せるように、文面を選べるようにする。 */
internal fun Activity.showSelectableText(title: String, text: String) {
    val dialog = AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(text)
        .setPositiveButton("閉じる", null)
        .show()
    dialog.findViewById<TextView>(android.R.id.message)?.setTextIsSelectable(true)
}

/** [message] を出して確かめ、[action] の名前のボタンが押されたら [onConfirm] を行う。「やめる」なら何もしない。 */
internal fun Activity.confirm(message: String, action: String, onConfirm: () -> Unit) {
    AlertDialog.Builder(this)
        .setMessage(message)
        .setPositiveButton(action) { _, _ -> onConfirm() }
        .setNegativeButton("やめる", null)
        .show()
}
