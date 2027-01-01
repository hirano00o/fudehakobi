package dev.hirano00o.fudehakobi.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import dev.hirano00o.fudehakobi.ai.CorrectorBenchmark

/** 設定画面の「速度の測定」。AI 補正の速度を測って、結果を画面に出す。開発のためのもの。 */
internal class BenchmarkSection(private val activity: Activity) {
    private val result = TextView(activity).apply { setTextIsSelectable(true) }

    /** 速度を測っている最中だけ入る。 */
    private var benchmark: CorrectorBenchmark? = null

    fun addTo(column: LinearLayout) {
        activity.section(column, "速度の測定")
        column.addView(activity.button("AI 補正の速度を測る（数分かかることがあります。画面を離れるとやめます）") { start() })
        column.addView(
            activity.button("速度の結果をコピーする") {
                activity.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("ふではこび AI 補正の速度", result.text))
            },
        )
        column.addView(result)
    }

    /** 決まった例文で測る。入力した内容は使わない。測っている間に打つと、結果が遅く出る。 */
    private fun start() {
        if (benchmark != null) return
        // 画面が消えると、画面を離れた扱いになって止まる。測っている間は消さない。
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        result.text = "測っています。終わるまで、文字を打たずにお待ちください。"
        benchmark = CorrectorBenchmark(
            activity,
            Handler(Looper.getMainLooper()),
            onLine = { result.append("\n$it") },
            onDone = {
                benchmark = null
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                result.append("\n終わりました。")
            },
        ).also { it.start() }
    }

    /** 測っている途中なら、やめる。 */
    fun stop() {
        val running = benchmark ?: return
        running.stop()
        benchmark = null
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        result.append("\n途中でやめました。")
    }
}
