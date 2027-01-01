package dev.hirano00o.fudehakobi.ai

import android.util.Log

/** native/ai/jni.cc の入口。文字列は標準の UTF-8 バイト列で受け渡す。 */
internal class NativeCorrector private constructor(private var handle: Long) {

    /** 時間切れ・取り消し・失敗のときは null。 */
    fun convert(katakanaReading: String, leftContext: String): String? =
        nativeConvert(handle, katakanaReading.toByteArray(), leftContext.toByteArray())?.toString(Charsets.UTF_8)

    /** ほかのスレッドから呼べる。 */
    fun cancel() = nativeCancel(handle)

    /** convert の実行中や、これ以降に呼び出しが残っている状態で呼ばないこと。 */
    fun close() {
        nativeFree(handle)
        handle = 0
    }

    companion object {
        /** 読み込めなければ null。CPU が対応しない端末（[CpuFeatures]）では、ライブラリを読み込まずに null を返す。 */
        fun load(path: String, threads: Int, timeoutMs: Int): NativeCorrector? {
            if (!CpuFeatures.correctorSupported) return null
            return try {
                System.loadLibrary("fudehakobi_ai")
                nativeLoad(path.toByteArray(), threads, timeoutMs).takeIf { it != 0L }?.let(::NativeCorrector)
            } catch (e: UnsatisfiedLinkError) {
                Log.e("NativeCorrector", "libfudehakobi_ai.so を読み込めない", e)
                null
            }
        }

        @JvmStatic private external fun nativeLoad(path: ByteArray, threads: Int, timeoutMs: Int): Long

        @JvmStatic private external fun nativeConvert(handle: Long, reading: ByteArray, context: ByteArray): ByteArray?

        @JvmStatic private external fun nativeCancel(handle: Long)

        @JvmStatic private external fun nativeFree(handle: Long)
    }
}
