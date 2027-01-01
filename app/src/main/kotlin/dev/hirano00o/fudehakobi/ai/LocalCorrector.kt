package dev.hirano00o.fudehakobi.ai

import android.content.Context
import android.os.Handler
import android.util.Log
import dev.hirano00o.fudehakobi.Assets
import dev.hirano00o.fudehakobi.core.CorrectionRequest
import dev.hirano00o.fudehakobi.core.Corrector
import dev.hirano00o.fudehakobi.core.ReadingMatcher
import java.util.concurrent.Executors

/** 同梱するモデルの、資産としての名前。 */
internal const val MODEL_ASSET = "nagamochi-v1-stage2-Q5_K_M.gguf"

/**
 * 推論を専用スレッドで行い、結果を [handler] のスレッドへ返す。
 * モデルがなければ何も返さず、Mozc の結果がそのまま使われる。
 *
 * @param timeoutMs 1 回の変換にかけてよい時間。超えたら結果を捨てる。
 */
class LocalCorrector(
    context: Context,
    private val handler: Handler,
    timeoutMs: Int,
    private val onResult: (id: Long, text: String?) -> Unit,
) : Corrector {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "fudehakobi-ai") }

    /** 最後に頼まれた要求。古い要求は、順番が来ても実行しない。 */
    @Volatile private var latest = NONE

    /** 差し替えと取り消しは [lock] を持って行う。取り消しの最中に解放しないため。 */
    @Volatile private var native: NativeCorrector? = null
    private val lock = Any()

    @Volatile private var timeoutMs = timeoutMs

    init {
        executor.execute(::load)
    }

    /** 時間切れは読み込むときに決まるので、変わったら読み込み直す。 */
    fun updateTimeout(timeoutMs: Int) {
        if (timeoutMs == this.timeoutMs || executor.isShutdown) return
        this.timeoutMs = timeoutMs
        cancel()
        executor.execute {
            unload()
            load()
        }
    }

    private fun load() {
        // 使えない端末では、モデルを取り出すこともしない。
        if (!CpuFeatures.correctorSupported) {
            Log.w(TAG, "AI 補正は使えない（CPU が必要な命令に対応しない）")
            return
        }
        val model = Assets.extract(appContext, MODEL_ASSET)
        val loaded = model?.let { NativeCorrector.load(it.path, THREADS, timeoutMs) }
        synchronized(lock) { native = loaded }
        if (loaded == null) Log.w(TAG, "AI 補正は使えない（モデル: ${model?.path ?: "同梱なし"}）")
    }

    private fun unload() {
        val old = synchronized(lock) { native.also { native = null } }
        old?.close()
    }

    override fun request(request: CorrectionRequest) {
        // close の後は、何もしない。
        if (executor.isShutdown) return
        latest = request.id
        executor.execute {
            val engine = native
            if (engine == null || latest != request.id) return@execute
            val start = System.nanoTime()
            val text = engine.convert(ReadingMatcher.toKatakana(request.reading), request.leftContext)
            // 入力した内容はログに出さない。
            if (Log.isLoggable(TAG, Log.DEBUG)) {
                Log.d(TAG, "len=${request.reading.length} ok=${text != null} ms=${(System.nanoTime() - start) / 1_000_000}")
            }
            handler.post { onResult(request.id, text) }
        }
    }

    override fun cancel() {
        latest = NONE
        synchronized(lock) { native?.cancel() }
    }

    fun close() {
        cancel()
        executor.execute(::unload)
        executor.shutdown()
    }

    private companion object {
        const val TAG = "LocalCorrector"
        const val NONE = -1L

        /** Pixel 9 Pro で測ると、増やすほど遅かった（docs/status.md の「AI 補正の速度」）。 */
        const val THREADS = 1
    }
}
