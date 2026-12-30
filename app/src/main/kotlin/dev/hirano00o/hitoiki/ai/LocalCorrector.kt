package dev.hirano00o.hitoiki.ai

import android.content.Context
import android.os.Handler
import android.util.Log
import dev.hirano00o.hitoiki.Assets
import dev.hirano00o.hitoiki.core.CorrectionRequest
import dev.hirano00o.hitoiki.core.Corrector
import dev.hirano00o.hitoiki.core.ReadingMatcher
import java.util.concurrent.Executors

/** 同梱するモデルの、資産としての名前。 */
internal const val MODEL_ASSET = "nagamochi-v1-stage2-Q5_K_M.gguf"

/**
 * 推論を専用スレッドで行い、結果を [handler] のスレッドへ返す。
 * モデルがなければ何も返さず、Mozc の結果がそのまま使われる。
 */
class LocalCorrector(
    context: Context,
    private val handler: Handler,
    private val onResult: (id: Long, text: String?) -> Unit,
) : Corrector {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "hitoiki-ai") }

    /** 最後に頼まれた要求。古い要求は、順番が来ても実行しない。 */
    @Volatile private var latest = NONE

    @Volatile private var native: NativeCorrector? = null

    init {
        executor.execute {
            val model = Assets.extract(appContext, MODEL_ASSET)
            native = model?.let { NativeCorrector.load(it.path, THREADS, TIMEOUT_MS) }
            if (native == null) Log.w(TAG, "AI 補正は使えない（モデル: ${model?.path ?: "同梱なし"}）")
        }
    }

    override fun request(request: CorrectionRequest) {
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
        native?.cancel()
    }

    fun close() {
        cancel()
        executor.execute {
            native?.close()
            native = null
        }
        executor.shutdown()
    }

    private companion object {
        const val TAG = "LocalCorrector"
        const val NONE = -1L

        /** Pixel 9 での計測前の仮の値。設定画面の「AI 補正の速度を測る」の結果で決める。 */
        const val THREADS = 4
        const val TIMEOUT_MS = 250
    }
}
