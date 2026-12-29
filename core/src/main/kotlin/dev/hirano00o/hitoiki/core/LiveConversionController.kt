package dev.hirano00o.hitoiki.core

data class LiveConversionConfig(
    val liveConversion: Boolean = true,
    val liveDelayMs: Long = 200,
    val minLiveReading: Int = 2,
    val correction: Boolean = true,
    val minCorrectionReading: Int = 3,
    val maxCorrectionReading: Int = 64,
    /** false のとき採否を記録せず、記録済みの採否も使わない（学習を止めた入力欄）。 */
    val learning: Boolean = true,
)

enum class Phase { IDLE, COMPOSING, LIVE, SELECTING }

data class ViewState(
    val phase: Phase = Phase.IDLE,
    val segments: List<Segment> = emptyList(),
    val cursor: Int = 0,
    val candidates: List<Candidate> = emptyList(),
    val focusedCandidate: Int? = null,
    val corrected: Boolean = false,
) {
    val text: String get() = segments.joinToString("") { it.value }
}

/** 1 打鍵の結果。[consumed] が false のキーはアプリへ渡す。 */
data class KeyResult(val consumed: Boolean, val commit: String, val view: ViewState)

/**
 * 遅延付きライブ変換、AI 補正、採否の学習をまとめる状態機械。Android には依存しない。
 *
 * 打鍵が止まると、こちらから SPACE を送って Mozc を変換状態にする（[Phase.LIVE]）。
 * 続きが打たれたら ESCAPE で入力中へ戻してから、そのキーを送る。
 * すべてのメソッドを同じスレッドから呼ぶこと。
 */
class LiveConversionController(
    private val engine: ConversionEngine,
    private val corrector: Corrector,
    private val feedback: FeedbackStore,
    private val timer: Timer,
    private val leftContext: () -> String = { "" },
    /** タイマーや AI の応答で表示が変わったときに呼ばれる。打鍵の結果は戻り値で返す。 */
    private val onAsyncUpdate: (ViewState) -> Unit = {},
) {
    var config = LiveConversionConfig()

    private var phase = Phase.IDLE
    private var output = EngineOutput()
    private var correction: String? = null
    private var requestId = 0L
    private var pendingId: Long? = null

    /** ESC でかなに戻した後は、次の編集まで自動変換しない。 */
    private var liveSuppressed = false

    /** 同じ変換結果で一度戻した補正を、遅れて届いた応答で出し直さない。 */
    private var correctionDismissed = false
    private var lastAccepted: FeedbackStore.Key? = null

    val isIdle: Boolean get() = phase == Phase.IDLE

    val view: ViewState
        get() {
            val c = correction
            val segments = when {
                phase == Phase.LIVE && c != null -> listOf(Segment(c, output.reading))
                phase == Phase.LIVE -> output.segments.map { it.copy(highlighted = false) }
                else -> output.segments
            }
            return ViewState(
                phase = phase,
                segments = segments,
                cursor = if (phase == Phase.LIVE) segments.sumOf { it.value.length } else output.cursor,
                candidates = if (phase == Phase.LIVE) emptyList() else output.candidates,
                focusedCandidate = if (phase == Phase.LIVE) null else output.focusedCandidate,
                corrected = c != null,
            )
        }

    fun onKey(key: ImeKey): KeyResult {
        val justAccepted = lastAccepted
        lastAccepted = null
        if (phase == Phase.IDLE && key.special == SpecialKey.BACKSPACE && justAccepted != null && config.learning) {
            feedback.undoAccept(justAccepted)
        }
        cancelPending()
        return when (phase) {
            Phase.LIVE -> onLiveKey(key)
            Phase.COMPOSING -> onComposingKey(key)
            else -> forward(key)
        }
    }

    fun onCandidate(id: Int): KeyResult {
        cancelPending()
        lastAccepted = null
        correction = null
        return apply(engine.selectCandidate(id), edited = false)
    }

    fun onCorrection(id: Long, text: String?) {
        if (id != pendingId) return
        pendingId = null
        if (phase != Phase.LIVE || text == null) return
        if (showCorrection(text)) onAsyncUpdate(view)
    }

    /** 入力欄が変わった、またはアプリ側で文字列が変わった。未確定の内容は捨てる。 */
    fun reset() {
        cancelPending()
        engine.reset()
        clearState()
        lastAccepted = null
    }

    /** 表示中の内容をそのまま確定する。IME の切り替えや英数モードへの移行で使う。 */
    fun commitDisplayed(): String =
        if (phase == Phase.IDLE) "" else onKeyWithoutFlush(ImeKey.of(SpecialKey.ENTER)).commit

    private fun onKeyWithoutFlush(key: ImeKey): KeyResult {
        cancelPending()
        return if (phase == Phase.LIVE) onLiveKey(key) else forward(key)
    }

    private fun onComposingKey(key: ImeKey): KeyResult {
        // 自動変換を待たずに Enter を押しても、待った場合と同じ結果を確定する。
        if (key.special == SpecialKey.ENTER && !key.ctrl && !key.shift && liveEligible()) {
            if (startLive(requestCorrection = false)) return onLiveKey(key)
        }
        return forward(key)
    }

    private fun onLiveKey(key: ImeKey): KeyResult {
        val shown = correction
        val plain = !key.ctrl && !key.shift && !key.alt
        return when {
            shown != null && plain && key.special == SpecialKey.ENTER -> commitCorrection(shown)

            shown != null && plain && (key.special == SpecialKey.SPACE || key.special == SpecialKey.ESCAPE) -> {
                if (config.learning) feedback.reject(feedbackKey(shown))
                correction = null
                correctionDismissed = true
                KeyResult(true, "", view)
            }

            // 文字の追加・削除と ESC は、かなの状態に戻してから処理する。
            (key.char != null && !key.ctrl && !key.alt) || key.special in EDITING_KEYS -> {
                correction = null
                val reverted = engine.sendKey(ImeKey.of(SpecialKey.ESCAPE))
                if (key.special == SpecialKey.ESCAPE) {
                    liveSuppressed = true
                    apply(reverted, edited = false)
                } else {
                    output = reverted
                    phase = Phase.COMPOSING
                    forward(key)
                }
            }

            else -> {
                correction = null
                forward(key)
            }
        }
    }

    private fun forward(key: ImeKey): KeyResult {
        val edits = key.char != null || key.special == SpecialKey.BACKSPACE || key.special == SpecialKey.DELETE
        return apply(engine.sendKey(key), edited = edits)
    }

    private fun apply(out: EngineOutput, edited: Boolean): KeyResult {
        output = out
        correction = null
        phase = when {
            out.segments.isEmpty() -> Phase.IDLE
            out.converting -> Phase.SELECTING
            else -> Phase.COMPOSING
        }
        if (phase == Phase.IDLE) {
            clearState()
        } else if (edited) {
            liveSuppressed = false
        }
        if (phase == Phase.COMPOSING && liveEligible()) {
            timer.schedule(config.liveDelayMs) {
                if (phase == Phase.COMPOSING && startLive(requestCorrection = true)) onAsyncUpdate(view)
            }
        }
        return KeyResult(out.consumed, out.committed, view)
    }

    private fun liveEligible(): Boolean =
        config.liveConversion && !liveSuppressed &&
            output.reading.length >= config.minLiveReading &&
            output.cursor == output.text.length &&
            // 子音を打っている途中では変換しない。Mozc は未確定のローマ字を全角で返す。
            output.reading.last() !in 'ａ'..'ｚ' &&
            // 大文字を打つと、Mozc は確定するまで半角英数の入力に切り替わる。その間の Space は変換ではなく空白になる。
            output.reading.none { it in 'a'..'z' || it in 'A'..'Z' }

    private fun startLive(requestCorrection: Boolean): Boolean {
        val before = output
        val out = engine.sendKey(ImeKey.of(SpecialKey.SPACE))
        output = out
        if (!out.converting) {
            // 想定外の応答。変換せず、エンジンが返した状態に合わせる。
            phase = if (out.segments.isEmpty()) Phase.IDLE else Phase.COMPOSING
            return out != before
        }
        phase = Phase.LIVE
        correction = null
        correctionDismissed = false
        if (requestCorrection) requestCorrection()
        return true
    }

    private fun requestCorrection() {
        val reading = output.reading
        if (!config.correction || reading.length !in config.minCorrectionReading..config.maxCorrectionReading) return
        if (config.learning) {
            val known = feedback.preferred(reading, output.text)
            if (known != null && showCorrection(known)) return
        }
        val id = ++requestId
        pendingId = id
        corrector.request(CorrectionRequest(id, reading, LeftContext.from(leftContext())))
    }

    private fun showCorrection(text: String): Boolean {
        if (correctionDismissed || text == output.text) return false
        if (!CorrectionValidator.accept(output.reading, text)) return false
        if (config.learning && feedback.isBlocked(feedbackKey(text))) return false
        correction = text
        return true
    }

    private fun commitCorrection(text: String): KeyResult {
        val key = feedbackKey(text)
        // Mozc には AI の結果を確定する手段がないので、入力を取り消してから自分で確定する。
        engine.sendKey(ImeKey.of(SpecialKey.ESCAPE))
        engine.sendKey(ImeKey.of(SpecialKey.ESCAPE))
        clearState()
        if (config.learning) {
            feedback.accept(key)
            lastAccepted = key
            engine.learn(key.reading, text)
        }
        return KeyResult(true, text, view)
    }

    private fun feedbackKey(aiText: String) = FeedbackStore.Key(output.reading, output.text, aiText)

    private fun cancelPending() {
        timer.cancel()
        if (pendingId != null) {
            pendingId = null
            corrector.cancel()
        }
    }

    private fun clearState() {
        phase = Phase.IDLE
        output = EngineOutput()
        correction = null
        liveSuppressed = false
        correctionDismissed = false
    }

    private companion object {
        val EDITING_KEYS = setOf(SpecialKey.BACKSPACE, SpecialKey.DELETE, SpecialKey.ESCAPE)
    }
}
