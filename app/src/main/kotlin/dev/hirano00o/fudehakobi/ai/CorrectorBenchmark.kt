package dev.hirano00o.fudehakobi.ai

import android.content.Context
import android.os.Build
import android.os.Handler
import dev.hirano00o.fudehakobi.Assets
import dev.hirano00o.fudehakobi.core.CorrectionBenchmark

/**
 * 端末での AI 補正の速度を、スレッド数を変えながら測る。アプリが使うのと同じ入口（[NativeCorrector]）を通す。
 * 決まった例文だけを変換し、利用者が入力した内容は使わない。結果はログに出さず、[onLine] で 1 行ずつ返す。
 * [onLine] と [onDone] は [handler] のスレッドで呼ぶ。
 */
internal class CorrectorBenchmark(
    context: Context,
    private val handler: Handler,
    private val onLine: (String) -> Unit,
    private val onDone: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val lock = Any()

    @Volatile private var stopped = false

    /** いま測っている補正器。[lock] を持って触る。 */
    private var current: NativeCorrector? = null

    fun start() {
        Thread(::run, "fudehakobi-bench").start()
    }

    /**
     * 途中でやめる。やめた後は、[onLine] も [onDone] も呼ばない。
     * モデルの読み込みは止められないので、スレッドが終わるまで少しかかることがある。すぐに測り直すと、その間は CPU を取り合う。
     */
    fun stop() {
        stopped = true
        synchronized(lock) { current?.cancel() }
    }

    private fun run() {
        val cpus = Runtime.getRuntime().availableProcessors()
        report("端末 ${Build.MODEL}、CPU $cpus 個、例文 ${CorrectionBenchmark.CASES.size} つを $REPEAT 回ずつ")
        val model = if (CpuFeatures.correctorSupported) Assets.extract(appContext, MODEL_ASSET) else null
        if (!CpuFeatures.correctorSupported) {
            report("この端末の CPU は AI 補正に必要な命令に対応していないので、測れません")
        } else if (model == null) {
            report("モデルが同梱されていないので、測れません")
        } else {
            for (threads in THREADS.filter { it <= cpus }) {
                if (stopped) break
                report(measure(model.path, threads) ?: break)
            }
        }
        if (!stopped) handler.post { if (!stopped) onDone() }
    }

    /** 止められたら null。 */
    private fun measure(path: String, threads: Int): String? {
        val start = System.nanoTime()
        val native = NativeCorrector.load(path, threads, TIMEOUT_MS) ?: return "$threads スレッド: モデルを読み込めません"
        val loadMs = (System.nanoTime() - start) / 1_000_000
        synchronized(lock) { current = native }
        try {
            val result = CorrectionBenchmark.measure(threads, loadMs, REPEAT, System::nanoTime, { stopped }) {
                native.convert(it.katakanaReading, it.leftContext)
            }
            return result?.let(CorrectionBenchmark::format)
        } finally {
            synchronized(lock) { current = null }
            native.close()
        }
    }

    private fun report(line: String) {
        handler.post { if (!stopped) onLine(line) }
    }

    private companion object {
        /** scripts/bench_on_device.sh と同じ。使える CPU 数を超えるものは測らない。 */
        val THREADS = listOf(1, 2, 3, 4, 6)
        const val REPEAT = 10

        /** 遅くても最後まで測れるように、アプリの時間切れより十分に長くする。 */
        const val TIMEOUT_MS = 10_000
    }
}
