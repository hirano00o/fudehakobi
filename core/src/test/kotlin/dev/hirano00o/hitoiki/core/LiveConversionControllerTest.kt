package dev.hirano00o.hitoiki.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveConversionControllerTest {
    private val engine = FakeEngine(
        mapOf(
            "にのります" to listOf("に乗ります", "に載ります"),
            "にのりますね" to listOf("に乗りますね"),
            "にのります。" to listOf("に乗ります。"),
        ),
    )
    private val corrector = FakeCorrector()
    private val timer = FakeTimer()
    private val feedback = FeedbackStore(null)
    private val updates = mutableListOf<ViewState>()
    private var leftContext = "雑誌"
    private val c = LiveConversionController(engine, corrector, feedback, timer, { leftContext }, { updates += it })

    private val key = FeedbackStore.Key("にのります", "に乗ります", "に載ります")

    private fun type(s: String) = s.map { c.onKey(ImeKey.of(it)) }.last()
    private fun press(k: SpecialKey) = c.onKey(ImeKey.of(k))
    private fun answer(text: String?) = c.onCorrection(corrector.requests.last().id, text)

    @Test fun 打鍵が止まると変換する() {
        assertEquals("にのります", type("にのります").view.text)
        timer.fire()
        assertEquals("に乗ります", updates.last().text)
        assertEquals(Phase.LIVE, updates.last().phase)
        assertEquals(CorrectionRequest(1, "にのります", "雑誌"), corrector.requests.single())
    }

    @Test fun 左文脈は最後の制御文字や区切り文字より後だけをAIに渡す() {
        leftContext = "見出し\t来月の雑誌"
        type("にのります"); timer.fire()
        assertEquals("来月の雑誌", corrector.requests.single().leftContext)
    }

    @Test fun 続きを打つとかなに戻り確定はしない() {
        type("にのります"); timer.fire()
        val r = type("ね")
        assertEquals("", r.commit)
        assertEquals("にのりますね", r.view.text)
        assertTrue(engine.commits.isEmpty())
    }

    @Test fun 変換直後のBackspaceは読みを1文字消す() {
        type("にのりますね"); timer.fire()
        assertEquals("にのります", press(SpecialKey.BACKSPACE).view.text)
    }

    @Test fun 補正を表示してEnterで採用する() {
        type("にのります"); timer.fire(); answer("に載ります")
        assertTrue(updates.last().corrected)
        val r = press(SpecialKey.ENTER)
        assertEquals("に載ります", r.commit)
        assertTrue(r.consumed)
        assertEquals(Phase.IDLE, r.view.phase)
        assertTrue(engine.commits.isEmpty())
        assertEquals(listOf("にのります" to "に載ります"), engine.learned)
        assertEquals(1, feedback.counts(key).accepted)
    }

    @Test fun Spaceで補正だけを戻し却下として数える() {
        type("にのります"); timer.fire(); answer("に載ります")
        val r = press(SpecialKey.SPACE)
        assertEquals("に乗ります", r.view.text)
        assertFalse(r.view.corrected)
        assertEquals(1, feedback.counts(key).rejected)
        // もう一度 Space を押すと、Mozc の次候補に進む。
        val next = press(SpecialKey.SPACE)
        assertEquals("に載ります", next.view.text)
        assertEquals(Phase.SELECTING, next.view.phase)
        assertEquals("に載ります", press(SpecialKey.ENTER).commit)
    }

    @Test fun 二度却下した補正は出さない() {
        repeat(2) {
            type("にのります"); timer.fire(); answer("に載ります")
            press(SpecialKey.SPACE); press(SpecialKey.ENTER)
        }
        type("にのります"); timer.fire(); answer("に載ります")
        assertFalse(c.view.corrected)
        assertEquals("に乗ります", c.view.text)
    }

    @Test fun 二度採用した補正は推論を待たずに出す() {
        repeat(2) {
            type("にのります"); timer.fire(); answer("に載ります"); press(SpecialKey.ENTER)
        }
        val before = corrector.requests.size
        type("にのります"); timer.fire()
        assertTrue(updates.last().corrected)
        assertEquals("に載ります", updates.last().text)
        assertEquals(before, corrector.requests.size)
    }

    @Test fun 採用直後のBackspaceは採用を取り消しキーはアプリへ渡す() {
        type("にのります"); timer.fire(); answer("に載ります"); press(SpecialKey.ENTER)
        assertFalse(press(SpecialKey.BACKSPACE).consumed)
        assertEquals(0, feedback.counts(key).accepted)
        assertEquals(0, feedback.counts(key).rejected)
    }

    @Test fun 続きを打った後に届いた補正は捨てる() {
        type("にのります"); timer.fire()
        val old = corrector.requests.last().id
        type("ね")
        assertEquals(1, corrector.cancels)
        c.onCorrection(old, "に載ります")
        assertEquals("にのりますね", c.view.text)
        timer.fire()
        c.onCorrection(old, "に載りますね")
        assertFalse(c.view.corrected)
    }

    @Test fun 読みに合わない補正は出さない() {
        type("にのります"); timer.fire(); answer("に載りました")
        assertFalse(c.view.corrected)
    }

    @Test fun 推論に失敗してもMozcの結果で確定できる() {
        type("にのります"); timer.fire(); answer(null)
        assertEquals("に乗ります", press(SpecialKey.ENTER).commit)
    }

    @Test fun 変換を待たずにEnterを押しても変換結果を確定する() {
        type("にのります")
        assertEquals("に乗ります", press(SpecialKey.ENTER).commit)
        assertTrue(corrector.requests.isEmpty())
    }

    @Test fun 英数の入力の間は自動変換しない() {
        engine.alphanumeric = true
        type("にのります")
        assertFalse(timer.pending)

        // 元の入力に戻れば、読みに英字が残っていても変換する。
        engine.alphanumeric = false
        type("PCで")
        assertTrue(timer.pending)
    }

    @Test fun ESCでかなに戻すとそのまま確定でき編集すると再開する() {
        type("にのります"); timer.fire()
        assertEquals("にのります", press(SpecialKey.ESCAPE).view.text)
        assertFalse(timer.pending)
        assertEquals("にのります", press(SpecialKey.ENTER).commit)

        type("にのります"); timer.fire(); press(SpecialKey.ESCAPE); type("ね")
        assertTrue(timer.pending)
    }

    @Test fun 選択中に文字を打つと確定して次の入力を始める() {
        type("にのります"); timer.fire(); press(SpecialKey.SPACE)
        val r = type("ね")
        assertEquals("に載ります", r.commit)
        assertEquals("ね", r.view.text)
    }

    @Test fun 子音を打ちかけている間は変換しない() {
        type("にのりますｎ")
        assertFalse(timer.pending)
    }

    @Test fun 学習を止めた欄では記録も利用もしない() {
        repeat(2) { feedback.accept(key) }
        c.config = c.config.copy(learning = false)
        type("にのります"); timer.fire()
        assertFalse(c.view.corrected)
        answer("に載ります"); press(SpecialKey.ENTER)
        assertEquals(2, feedback.counts(key).accepted)
        assertTrue(engine.learned.isEmpty())
    }

    @Test fun ライブ変換を切ると自動では何もしない() {
        c.config = c.config.copy(liveConversion = false)
        type("にのります")
        assertFalse(timer.pending)
        assertEquals("にのります", press(SpecialKey.ENTER).commit)
    }

    @Test fun 未入力のときのキーはアプリへ渡す() {
        assertFalse(press(SpecialKey.ENTER).consumed)
        assertFalse(press(SpecialKey.BACKSPACE).consumed)
    }

    @Test fun resetで未確定の内容と待ちを捨てる() {
        type("にのります"); timer.fire()
        c.reset()
        assertEquals(Phase.IDLE, c.view.phase)
        answer("に載ります")
        assertEquals("", c.view.text)
    }

    @Test fun commitDisplayedは表示どおりに確定する() {
        type("にのります")
        assertEquals("にのります", c.commitDisplayed())
        type("にのります"); timer.fire(); answer("に載ります")
        assertEquals("に載ります", c.commitDisplayed())
        assertEquals("", c.commitDisplayed())
    }

    @Test fun 却下のあと同じ入力で遅れた応答を出し直さない() {
        type("にのります"); timer.fire(); answer("に載ります"); press(SpecialKey.SPACE)
        answer("に載ります")
        assertFalse(c.view.corrected)
        assertNull(updates.lastOrNull { it.corrected && it.text != "に載ります" })
    }

    @Test fun 変換の表示中に句読点を打つと表示と句読点を確定する() {
        type("にのります"); timer.fire()
        val r = type(".")
        assertEquals("に乗ります。", r.commit)
        assertTrue(r.consumed)
        assertEquals(Phase.IDLE, r.view.phase)
        assertEquals(listOf("に乗ります", "。"), engine.commits)
        assertFalse(timer.pending)

        type("にのります"); timer.fire()
        assertEquals("に乗ります、", type(",").commit)
    }

    @Test fun 補正の表示中に句読点を打つと補正を採用して確定する() {
        type("にのります"); timer.fire(); answer("に載ります")
        val r = type(".")
        assertEquals("に載ります。", r.commit)
        assertEquals(Phase.IDLE, r.view.phase)
        assertEquals(listOf("にのります" to "に載ります"), engine.learned)
        assertEquals(1, feedback.counts(key).accepted)
        // 補正は自分で確定し、句点だけを Mozc に確定させる。
        assertEquals(listOf("。"), engine.commits)
    }

    @Test fun 補正と句読点を確定した直後のBackspaceは採用を取り消さない() {
        type("にのります"); timer.fire(); answer("に載ります"); type(".")
        // この Backspace が消すのは句点。未入力なので、アプリへ渡す。
        assertFalse(press(SpecialKey.BACKSPACE).consumed)
        assertEquals(1, feedback.counts(key).accepted)
    }

    @Test fun 句読点で終わる読みの補正の表示中に続きを打つと補正を採用して確定する() {
        type("にのります."); timer.fire(); answer("に載ります。")
        assertTrue(c.view.corrected)
        val r = type("ね")
        assertEquals("に載ります。", r.commit)
        assertEquals("ね", r.view.text)
        assertEquals(listOf("にのります。" to "に載ります。"), engine.learned)
        assertEquals(1, feedback.counts(FeedbackStore.Key("にのります。", "に乗ります。", "に載ります。")).accepted)
    }

    @Test fun ESCでかなに戻した後は句読点の続きを打っても確定しない() {
        type("にのります."); timer.fire(); press(SpecialKey.ESCAPE)
        val r = type("ね")
        assertEquals("", r.commit)
        assertEquals("にのります。ね", r.view.text)
    }

    @Test fun 英数の入力の間は句読点の続きを打っても確定しない() {
        engine.alphanumeric = true
        val r = type("にのります.ね")
        assertEquals("", r.commit)
        assertEquals("にのります。ね", r.view.text)
    }

    @Test fun 変換の前に打った句読点は読みに入り次の文字で確定する() {
        val typed = type("にのります.")
        assertEquals("", typed.commit)
        assertEquals("にのります。", typed.view.text)
        timer.fire()
        // 句点まで打ってから止まっても、AI 補正を頼む。
        assertEquals("にのります。", corrector.requests.single().reading)
        assertEquals("に乗ります。", c.view.text)

        val next = type("ね")
        assertEquals("に乗ります。", next.commit)
        assertEquals("ね", next.view.text)
        assertEquals(Phase.COMPOSING, next.view.phase)
    }

    @Test fun 句読点の後を待たずに打っても句読点までを変換して確定する() {
        val r = type("にのります.ね")
        assertEquals("に乗ります。", r.commit)
        assertEquals("ね", r.view.text)
        assertTrue(corrector.requests.isEmpty())
    }

    @Test fun 句読点の後の変換の表示中に句読点を打つと両方を確定する() {
        type("にのります."); timer.fire()
        val r = type(".")
        assertEquals("に乗ります。。", r.commit)
        assertEquals(Phase.IDLE, r.view.phase)
    }

    @Test fun 句読点だけを打つとすぐに確定する() {
        val r = type(".")
        assertEquals("。", r.commit)
        assertTrue(r.consumed)
        assertEquals(Phase.IDLE, r.view.phase)
        assertFalse(timer.pending)
    }

    @Test fun 候補を選んでいる間に句読点を打つと選んだ候補と句読点を確定する() {
        type("にのります"); timer.fire(); press(SpecialKey.SPACE)
        assertEquals(Phase.SELECTING, c.view.phase)
        val r = type(".")
        assertEquals("に載ります。", r.commit)
        assertEquals(Phase.IDLE, r.view.phase)
    }

    @Test fun 数字の後の点では確定しない() {
        type("12"); timer.fire()
        assertEquals(Phase.LIVE, c.view.phase)
        val r = type(".")
        assertEquals("", r.commit)
        assertEquals("12．", r.view.text)
        val next = type("5")
        assertEquals("", next.commit)
        assertEquals("12．5", next.view.text)
        assertTrue(engine.commits.isEmpty())
    }

    @Test fun 数字の後の感嘆符では確定する() {
        type("12"); timer.fire()
        assertEquals("12！", type("!").commit)
    }

    @Test fun 句読点で確定しない設定では読みに入れて続ける() {
        c.config = c.config.copy(commitOnPunctuation = false)
        type("にのります"); timer.fire()
        assertEquals("", type(".").commit)
        assertEquals("にのります。", c.view.text)
        assertEquals("", type("ね").commit)
        assertEquals("にのります。ね", c.view.text)
        c.reset()
        // 句読点だけを打ったときも、確定しない。
        assertEquals("", type(",").commit)
        assertEquals("、", c.view.text)
        c.reset()
        // 感嘆符と疑問符の設定は、句読点の設定とは別に効く。
        type("にのります"); timer.fire()
        assertEquals("に乗ります！", type("!").commit)
    }

    @Test fun 感嘆符と疑問符で確定するかは句読点とは別に決める() {
        type("にのります"); timer.fire()
        assertEquals("に乗ります！", type("!").commit)
        type("にのります"); timer.fire()
        assertEquals("に乗ります？", type("?").commit)

        c.config = c.config.copy(commitOnExclamation = false)
        type("にのります"); timer.fire()
        assertEquals("", type("?").commit)
        assertEquals("", type("ね").commit)
        assertEquals("にのります？ね", c.view.text)
        c.reset()
        type("にのります"); timer.fire()
        assertEquals("に乗ります。", type(".").commit)
    }

    @Test fun ライブ変換を切っているときは句読点の後を打っても確定しない() {
        c.config = c.config.copy(liveConversion = false)
        val r = type("にのります.ね")
        assertEquals("", r.commit)
        assertEquals("にのります。ね", r.view.text)
        assertTrue(engine.commits.isEmpty())
    }
}
