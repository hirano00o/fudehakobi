package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue

/**
 * 外部の道具（Mozc、モデル）が要るテストの前提。なければ飛ばす。
 * 環境変数 [requireEnv] が 1 のときは、飛ばさずに失敗させる（CI 用）。
 */
fun assumeAvailable(what: String, requireEnv: String, value: Any?) {
    if (System.getenv(requireEnv) == "1") assertNotNull("${what}がない", value)
    assumeTrue("${what}がない", value != null)
}

/** 手動で進める時計。 */
class FakeTimer : Timer {
    private var action: (() -> Unit)? = null
    var delay = 0L
        private set
    val pending get() = action != null

    override fun schedule(delayMs: Long, action: () -> Unit) {
        delay = delayMs
        this.action = action
    }

    override fun cancel() {
        action = null
    }

    fun fire() {
        val a = checkNotNull(action) { "予約がない" }
        action = null
        a()
    }
}

class FakeCorrector : Corrector {
    val requests = mutableListOf<CorrectionRequest>()
    var cancels = 0

    override fun request(request: CorrectionRequest) {
        requests += request
    }

    override fun cancel() {
        cancels++
    }
}

/**
 * ひらがなを 1 打鍵 1 文字で受け取る、Mozc の代役。状態遷移は MS-IME キーマップに合わせてある。
 *
 * 英小文字はローマ字として受け取る。[ROMAJI] にある綴りだけをかなにし、かなにならない字は、
 * Mozc と同じく全角の英字のまま読みに残す。
 */
class FakeEngine(private val dictionary: Map<String, List<String>>) : ConversionEngine {
    private var reading = ""

    /** [reading] の末尾にある、かなになっていないローマ字の数。 */
    private var pending = 0
    private var index = -1
    val learned = mutableListOf<Pair<String, String>>()
    val commits = mutableListOf<String>()

    /** Mozc が一時的に英数の入力へ切り替わった状態をまねる。 */
    var alphanumeric = false

    override fun sendKey(key: ImeKey): EngineOutput {
        val converting = index >= 0
        key.char?.let {
            val commit = if (converting) commit() else ""
            if (it in 'a'..'z') romaji(it) else reading += typed(it).also { pending = 0 }
            return out(commit)
        }
        when (key.special) {
            SpecialKey.SPACE -> {
                if (reading.isEmpty()) return EngineOutput(consumed = true, committed = "　")
                index = (index + 1) % candidates().size
            }

            SpecialKey.ESCAPE -> {
                if (reading.isEmpty()) return EngineOutput(consumed = false)
                if (converting) index = -1 else reset()
            }

            SpecialKey.BACKSPACE -> {
                if (reading.isEmpty()) return EngineOutput(consumed = false)
                if (converting) {
                    index = -1
                } else {
                    reading = reading.dropLast(1)
                    pending = maxOf(pending - 1, 0)
                }
            }

            SpecialKey.ENTER -> {
                if (reading.isEmpty()) return EngineOutput(consumed = false)
                return out(commit())
            }

            else -> return if (reading.isEmpty()) EngineOutput(consumed = false) else out()
        }
        return out()
    }

    override fun selectCandidate(id: Int): EngineOutput {
        index = id
        return out(commit())
    }

    override fun reset() {
        reading = ""
        pending = 0
        index = -1
    }

    override fun learn(reading: String, text: String) {
        learned += reading to text
    }

    /** Mozc のローマ字入力と同じく、区切りの記号を全角にする。数字の直後の「.」「,」は句読点にしない。 */
    private fun typed(c: Char): Char = when {
        reading.lastOrNull()?.isDigit() == true && c == '.' -> '．'
        reading.lastOrNull()?.isDigit() == true && c == ',' -> '，'
        else -> MARKS[c] ?: c
    }

    private fun romaji(c: Char) {
        val typed = reading.takeLast(pending).map { it - 'ａ'.code + 'a'.code }.joinToString("") + c
        val kana = ROMAJI[typed]
        reading = reading.dropLast(pending) + (kana ?: typed.map { it - 'a'.code + 'ａ'.code }.joinToString(""))
        pending = if (kana == null) typed.length else 0
    }

    private fun candidates() = dictionary[reading] ?: listOf(reading)

    private fun commit(): String {
        val s = if (index >= 0) candidates()[index] else reading
        commits += s
        reset()
        return s
    }

    private fun out(committed: String = "") = EngineOutput(
        consumed = true,
        committed = committed,
        segments = when {
            reading.isEmpty() -> emptyList()
            index >= 0 -> listOf(Segment(candidates()[index], reading, highlighted = true))
            else -> listOf(Segment(reading, reading))
        },
        cursor = if (index >= 0) candidates()[index].length else reading.length,
        alphanumeric = alphanumeric,
    )

    private companion object {
        val MARKS = mapOf(',' to '、', '.' to '。', '!' to '！', '?' to '？')
        val ROMAJI = mapOf("gi" to "ぎ", "thu" to "てゅ", "bu" to "ぶ", "vi" to "ゔぃ", "te" to "て")
    }
}
