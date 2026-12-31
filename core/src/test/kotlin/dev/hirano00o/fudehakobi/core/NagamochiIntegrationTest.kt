package dev.hirano00o.fudehakobi.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.BufferedWriter

/**
 * 変換制御・実際の Mozc・実際のモデルをつないだ通しの動作を確かめる。
 *
 * `native/ai` の `corrector_cli` のパスを `FUDEHAKOBI_CORRECTOR_CLI` に、モデルのパスを `FUDEHAKOBI_MODEL` に
 * 設定し、Mozc があるときに動く。なければ飛ばす。`FUDEHAKOBI_REQUIRE_MODEL=1` を付けると、飛ばさずに失敗させる。
 * 期待値は nagamochi v1 Stage 2（Q5_K_M）と Mozc 2.28 のもの。
 */
class NagamochiIntegrationTest {
    private var engine: MozcHelperEngine? = null
    private var corrector: CliCorrector? = null
    private val timer = FakeTimer()
    private var leftContext = ""
    private lateinit var c: LiveConversionController

    @Before fun setUp() {
        val ai = CliCorrector.start()
        assumeAvailable("corrector_cli とモデル", CliCorrector.REQUIRE_ENV, ai)
        corrector = ai
        val e = MozcHelperEngine.start()
        assumeAvailable("mozc_emacs_helper", MozcHelperEngine.REQUIRE_ENV, e)
        engine = e
        c = LiveConversionController(e!!, ai!!, FeedbackStore(null), timer, { leftContext })
        ai.onResult = c::onCorrection
    }

    @After fun tearDown() {
        engine?.close()
        corrector?.close()
    }

    private fun type(s: String) = s.map { c.onKey(ImeKey.of(it)) }.last()
    private fun press(k: SpecialKey) = c.onKey(ImeKey.of(k))

    @Test fun 左文脈に合わせてMozcの結果を補正し採用するとその結果を確定する() {
        leftContext = "この記事は来月の雑誌"
        type("ninorimasu"); timer.fire()
        assertEquals("に乗ります", c.view.text)
        assertEquals("に載ります", corrector!!.deliver())
        assertTrue(c.view.corrected)
        assertEquals("に載ります", c.view.text)
        assertEquals("に載ります", press(SpecialKey.ENTER).commit)
        // Mozc に前の入力が残っていない。
        assertEquals("か", type("ka").view.text)
    }

    @Test fun 左文脈にタブがあってもその後の文脈で補正する() {
        leftContext = "見出し\tこの記事は来月の雑誌"
        type("ninorimasu"); timer.fire()
        assertEquals("に載ります", corrector!!.deliver())
        assertTrue(c.view.corrected)
    }

    @Test fun Mozcの結果と同じなら補正を出さない() {
        leftContext = "駅前からバス"
        type("ninorimasu"); timer.fire()
        // モデルが答えを返したうえで（時間切れや不採用ではなく）、Mozc と同じだから出さないことを確かめる。
        assertEquals("に乗ります", corrector!!.deliver())
        assertFalse(c.view.corrected)
        assertEquals("に乗ります", c.view.text)
        assertEquals("に乗ります", press(SpecialKey.ENTER).commit)
    }
}

/**
 * `corrector_cli` 経由でモデルを呼ぶ。アプリの LocalCorrector と同じく、読みはカタカナにして渡す。
 * 結果は、テストが [deliver] を呼んだときに [onResult] へ渡す（アプリでは別スレッドの推論が終わったとき）。
 */
class CliCorrector private constructor(
    private val process: Process,
    private val input: BufferedWriter,
    private val output: BufferedReader,
) : Corrector {
    var onResult: (id: Long, text: String?) -> Unit = { _, _ -> }
    private var pending: CorrectionRequest? = null

    override fun request(request: CorrectionRequest) {
        pending = request
    }

    override fun cancel() {
        pending = null
    }

    /** 待っている要求をモデルに渡し、結果を返す。変換できなかったときは null。 */
    fun deliver(): String? {
        val request = checkNotNull(pending) { "要求がない" }
        pending = null
        input.write("${ReadingMatcher.toKatakana(request.reading)}\t${request.leftContext}\n")
        input.flush()
        val text = checkNotNull(output.readLine()) { "corrector_cli が応答しない" }.ifEmpty { null }
        onResult(request.id, text)
        return text
    }

    fun close() {
        process.destroy()
        process.waitFor()
    }

    companion object {
        const val REQUIRE_ENV = "FUDEHAKOBI_REQUIRE_MODEL"

        fun start(): CliCorrector? {
            val cli = System.getenv("FUDEHAKOBI_CORRECTOR_CLI") ?: return null
            val model = System.getenv("FUDEHAKOBI_MODEL") ?: return null
            // llama.cpp は標準エラーに大量の記録を出す。読まないと詰まるので捨てる。
            val p = ProcessBuilder(cli, model).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            return CliCorrector(p, p.outputStream.bufferedWriter(), p.inputStream.bufferedReader())
        }
    }
}
