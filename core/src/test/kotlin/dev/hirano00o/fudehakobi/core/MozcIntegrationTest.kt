package dev.hirano00o.fudehakobi.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * 実際の Mozc に対して状態遷移を確かめる。
 *
 * Linux で `apt install mozc-server emacs-mozc-bin` を行うと有効になる。なければ飛ばす。
 * 環境変数 `FUDEHAKOBI_REQUIRE_MOZC=1` を付けると、飛ばさずに失敗させる（[assumeAvailable]）。
 * Mozc は root では動かないので、一般ユーザーで実行すること。
 */
class MozcIntegrationTest {
    private var engine: MozcHelperEngine? = null
    private val timer = FakeTimer()
    private val corrector = FakeCorrector()
    private val feedback = FeedbackStore(null)
    private lateinit var c: LiveConversionController

    @Before fun setUp() {
        val e = MozcHelperEngine.start()
        assumeAvailable("mozc_emacs_helper", MozcHelperEngine.REQUIRE_ENV, e)
        engine = e
        c = LiveConversionController(e!!, corrector, feedback, timer, words = WORDS::get)
    }

    @After fun tearDown() {
        engine?.close()
    }

    private fun type(s: String) = s.map { c.onKey(ImeKey.of(it)) }.last()
    private fun press(k: SpecialKey) = c.onKey(ImeKey.of(k))

    @Test fun 止まるたびに変換しながら続けて打てる() {
        type("kyouhaii"); timer.fire()
        assertEquals("今日はいい", c.view.text)
        assertEquals("", type("tenki").commit)
        assertEquals("きょうはいいてんき", c.view.text)
        timer.fire()
        assertEquals("今日はいい天気", c.view.text)
        type("desu"); timer.fire()
        assertEquals("きょうはいいてんきです", corrector.requests.last().reading)
        assertEquals("今日はいい天気です", press(SpecialKey.ENTER).commit)
        assertEquals(Phase.IDLE, c.view.phase)
    }

    /** 辞書に足した語（scripts/add_dictionary_words.py）。足した辞書の Mozc で動かすときだけ確かめる。 */
    @Test fun 辞書に足した語は一度に変換できる() {
        assumeTrue("追加の語を足した辞書ではない", System.getenv("FUDEHAKOBI_ADDED_WORDS") == "1")
        type("nikyotennseikatu"); timer.fire()
        assertEquals("二拠点生活", c.view.text)
        // 優先度を下げて足しているので、もとからある語の変換は変わらない。
        press(SpecialKey.ENTER)
        type("hayamaruna"); timer.fire()
        assertEquals("早まるな", c.view.text)
    }

    /** 自作の顔文字（data/emoticons.tsv）。足した辞書の Mozc で動かすときだけ確かめる。 */
    @Test fun 足した顔文字は読みの候補に出る() {
        assumeTrue("自作の顔文字を足した辞書ではない", System.getenv("FUDEHAKOBI_ADDED_EMOTICONS") == "1")
        type("gakkuri"); timer.fire()
        // 顔文字は候補の後ろのほうに入る。Space で候補を順に送って探す。
        val shown = generateSequence { press(SpecialKey.SPACE).view.text }.take(30).toList()
        assertTrue("候補: $shown", "_| ̄|○" in shown)
    }

    @Test fun 大文字で始めた英字の途中で止まっても空白が入らない() {
        type("CamelC")
        assertFalse(timer.pending)
        assertEquals("CamelC", c.view.text)
        type("ase")
        assertFalse(timer.pending)
        assertEquals("CamelCase", c.view.text)
        assertEquals("CamelCase", press(SpecialKey.ENTER).commit)
    }

    @Test fun 大文字が続いた後にかなへ戻ると自動変換する() {
        type("PC")
        assertFalse(timer.pending)
        type("de")
        assertEquals("PCで", c.view.text)
        timer.fire()
        assertEquals(Phase.LIVE, c.view.phase)
        assertEquals("PCで", press(SpecialKey.ENTER).commit)
    }

    @Test fun 英字の後の数字で止まっても空白が入らない() {
        type("Camel1")
        assertFalse(timer.pending)
        assertEquals("Camel1", c.view.text)
    }

    @Test fun 子音の途中では待ちnの後も続けられる() {
        type("kyouhak")
        assertFalse(timer.pending)
        type("a")
        assertEquals("きょうはか", c.view.text)
        type("nn"); timer.fire()
        type("ji")
        assertEquals("きょうはかんじ", c.view.text)
    }

    @Test fun 変換の表示中に句読点を打つと表示と句読点を確定する() {
        type("kyouhaiitenkidesu"); timer.fire()
        assertEquals("今日はいい天気です。", type(".").commit)
        assertEquals(Phase.IDLE, c.view.phase)
        type("soudesu"); timer.fire()
        assertEquals("そうです？", type("?").commit)
        assertEquals(Phase.IDLE, c.view.phase)
    }

    @Test fun 句読点まで打ってから止まると次の文字で句読点までを確定する() {
        type("kyouhaiitenkidesu."); timer.fire()
        assertEquals("今日はいい天気です。", c.view.text)
        val r = type("a")
        assertEquals("今日はいい天気です。", r.commit)
        assertEquals("あ", r.view.text)
    }

    @Test fun 句読点だけを打つとすぐに確定する() {
        assertEquals("、", type(",").commit)
        assertEquals(Phase.IDLE, c.view.phase)
    }

    @Test fun 数字の途中の点とカンマでは確定しない() {
        type("12"); timer.fire()
        assertEquals("", type(".5").commit)
        assertEquals("１２．５", c.view.segments.joinToString("") { it.reading })
        press(SpecialKey.ESCAPE); press(SpecialKey.ESCAPE)
        type("10"); timer.fire()
        assertEquals("", type(",000").commit)
        assertEquals("１０，０００", c.view.segments.joinToString("") { it.reading })
    }

    @Test fun 英字の綴りを打って止まると一覧の表記を出しEnterで確定する() {
        assertEquals("ぎてゅｂ", type("github").view.text)
        timer.fire()
        assertEquals("GitHub", c.view.text)
        assertEquals("GitHub", press(SpecialKey.ENTER).commit)
        // Mozc に入力を残さない。
        assertFalse(press(SpecialKey.ENTER).consumed)

        type("vim"); timer.fire()
        assertEquals("vim。", type(".").commit)
        assertEquals(Phase.IDLE, c.view.phase)
    }

    @Test fun 英字の表記の表示中に続きを打つとかなに戻りSpaceでMozcの変換に進む() {
        type("github"); timer.fire()
        assertEquals("ぎてゅぶ", type("u").view.text)
        press(SpecialKey.ESCAPE); press(SpecialKey.ESCAPE)
        type("github"); timer.fire()
        assertEquals(Phase.SELECTING, press(SpecialKey.SPACE).view.phase)
    }

    @Test fun 末尾のnだけがかなにならない綴りでは英字の表記を出さない() {
        assertEquals("てｎ", type("ten").view.text)
        assertFalse(timer.pending)
    }

    @Test fun BackspaceとESCで読みに戻る() {
        type("kyouha"); timer.fire()
        assertEquals("きょう", press(SpecialKey.BACKSPACE).view.text)
        timer.fire()
        assertEquals(Phase.LIVE, c.view.phase)
        assertEquals("きょう", press(SpecialKey.ESCAPE).view.text)
        assertEquals("きょう", press(SpecialKey.ENTER).commit)
    }

    @Test fun 補正を採用してもMozcに入力が残らない() {
        type("ninorimasu"); timer.fire()
        val mozcText = c.view.text
        val ai = if (mozcText == "に載ります") "に乗ります" else "に載ります"
        c.onCorrection(corrector.requests.last().id, ai)
        assertEquals(ai, press(SpecialKey.ENTER).commit)
        assertEquals("か", type("ka").view.text)
    }

    @Test fun Spaceで候補を選んでから次を打つと確定する() {
        type("kyouha"); timer.fire()
        val r = press(SpecialKey.SPACE)
        assertEquals(Phase.SELECTING, r.view.phase)
        val chosen = r.view.text
        val next = type("i")
        assertEquals(chosen, next.commit)
        assertEquals("い", next.view.text)
    }

    @Test fun 未入力のEnterとBackspaceはアプリへ渡す() {
        assertFalse(press(SpecialKey.ENTER).consumed)
        assertFalse(press(SpecialKey.BACKSPACE).consumed)
    }

    private companion object {
        val WORDS = mapOf("github" to "GitHub", "vim" to "vim", "ten" to "TEN")
    }
}

/** Emacs 用の補助プロセス経由で Mozc を呼ぶ。 */
class MozcHelperEngine private constructor(
    private val home: File,
    private val process: Process,
    private val input: BufferedWriter,
    private val output: BufferedReader,
) : ConversionEngine {
    private var eventId = 0
    private val session: String

    init {
        output.readLine()
        session = Regex("""emacs-session-id \. (\d+)""").find(call("CreateSession"))!!.groupValues[1]
    }

    private fun call(command: String): String {
        input.write("(${eventId++} $command)\n")
        input.flush()
        return checkNotNull(output.readLine()) { "Mozc が応答しない" }
    }

    override fun sendKey(key: ImeKey): EngineOutput {
        val name = key.char?.code?.toString() ?: key.special!!.name.lowercase()
        val modifiers = listOfNotNull("shift".takeIf { key.shift }, "ctrl".takeIf { key.ctrl }, "alt".takeIf { key.alt })
        return parse(call("SendKey $session " + (listOf(name) + modifiers).joinToString(" ")))
    }

    override fun selectCandidate(id: Int): EngineOutput = error("未対応")

    override fun reset() {
        repeat(2) { sendKey(ImeKey.of(SpecialKey.ESCAPE)) }
    }

    fun close() = stop(process, home)

    private fun parse(s: String): EngineOutput {
        val preedit = s.substringAfter("(preedit ", "").substringBefore("(status ").substringBefore("(candidates ")
        val segments = Regex("""\(annotation \. (\w+)\)\(value \. "([^"]*)"\)\(value-length \. \d+\)(?:\(key \. "([^"]*)"\))?""")
            .findAll(preedit)
            .map { Segment(it.groupValues[2], it.groupValues[3].ifEmpty { it.groupValues[2] }, it.groupValues[1] == "highlight") }
            .toList()
        val result = s.substringAfter("(result ", "").substringBefore("(preedit ")
        return EngineOutput(
            consumed = "(consumed . t)" in s,
            committed = Regex("""\(value \. "([^"]*)"\)""").find(result)?.groupValues?.get(1).orEmpty(),
            segments = segments,
            cursor = Regex("""\(cursor \. (\d+)\)""").find(preedit)?.groupValues?.get(1)?.toInt() ?: 0,
            // 最初に出る mode が現在の入力の状態。後ろの status の中にも mode がある。
            alphanumeric = Regex("""\(mode \. ([\w-]+)\)""").find(s)?.groupValues?.get(1) in setOf("half-ascii", "full-ascii"),
        )
    }

    companion object {
        const val REQUIRE_ENV = "FUDEHAKOBI_REQUIRE_MOZC"

        fun start(): MozcHelperEngine? {
            // Mozc は学習で候補の順位を変える。利用者の設定に影響されず、影響も与えないように、毎回空のホームで動かす。
            val home = Files.createTempDirectory("fudehakobi-mozc").toFile()
            // Mozc 2.28 は ~/.config がないと起動に失敗する。
            File(home, ".config").mkdirs()
            val builder = ProcessBuilder("mozc_emacs_helper").redirectErrorStream(true)
            builder.environment().apply {
                put("HOME", home.path)
                remove("XDG_CONFIG_HOME")
            }
            val p = try {
                builder.start()
            } catch (_: IOException) {
                home.deleteRecursively()
                return null
            }
            return try {
                MozcHelperEngine(home, p, p.outputStream.bufferedWriter(), p.inputStream.bufferedReader())
            } catch (e: Exception) {
                // 起動はできたが応答がおかしい（root で実行した場合など）。残さずに失敗させる。
                stop(p, home)
                throw e
            }
        }

        private fun stop(process: Process, home: File) {
            // 補助プロセスが起動した mozc_server は、親が終わっても残る。先に止める。
            process.descendants().forEach { it.destroy() }
            process.destroy()
            process.waitFor()
            home.deleteRecursively()
        }
    }
}
