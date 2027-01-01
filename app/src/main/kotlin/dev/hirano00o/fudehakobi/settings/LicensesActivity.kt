package dev.hirano00o.fudehakobi.settings

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView

/** 設定画面の右上のメニューに出す名前。開く先の画面の題にも使う。 */
internal const val LICENSES_TITLE = "ライセンス"

private const val LICENSES_DIR = "licenses"

/**
 * このアプリと、同梱している第三者のソフトウェアとデータの、著作権の表示とライセンスの文面を出す画面。
 * 文面は APK に同梱したもの（ソースでは src/main/notices/licenses）で、通信しない。名前を選ぶと、その文面を小さな窓で出す。
 */
class LicensesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = LICENSES_TITLE
        // 一覧は「ファイル名（拡張子なし）<タブ>名前」の行。
        val entries = assets.open("$LICENSES_DIR/index.tsv").bufferedReader().useLines { lines ->
            lines.filter { it.isNotEmpty() }.map { it.split('\t') }.map { it[0] to it[1] }.toList()
        }
        val list = ListView(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, entries.map { it.second })
            setOnItemClickListener { _, _, position, _ -> show(entries[position].first, entries[position].second) }
        }
        setContentView(list.also(::avoidSystemBars))
    }

    private fun show(file: String, name: String) {
        val text = assets.open("$LICENSES_DIR/$file.txt").bufferedReader().use { it.readText() }
        val dialog = AlertDialog.Builder(this)
            .setTitle(name)
            .setMessage(text)
            .setPositiveButton("閉じる", null)
            .show()
        dialog.findViewById<TextView>(android.R.id.message)?.setTextIsSelectable(true)
    }
}
