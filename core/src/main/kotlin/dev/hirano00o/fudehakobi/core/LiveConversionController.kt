package dev.hirano00o.fudehakobi.core

data class LiveConversionConfig(
    val liveConversion: Boolean = true,
    val liveDelayMs: Long = 200,
    val minLiveReading: Int = 2,
    val correction: Boolean = true,
    val minCorrectionReading: Int = 3,
    val maxCorrectionReading: Int = 64,
    /** false のとき採否を記録せず、記録済みの採否も使わない（学習を止めた入力欄）。 */
    val learning: Boolean = true,
    /** 「、」「。」を打ったら、そこまでを確定する。 */
    val commitOnPunctuation: Boolean = true,
    /** 「！」「？」を打ったら、そこまでを確定する。 */
    val commitOnExclamation: Boolean = true,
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

/** 打ったキーの並び（英小文字）から、英字の表記（GitHub など）を引く。なければ null。 */
fun interface EnglishWords {
    fun find(typed: String): String?
}

/**
 * 遅延付きライブ変換、AI 補正、採否の学習をまとめる状態機械。Android には依存しない。
 *
 * 打鍵が止まると、こちらから SPACE を送って Mozc を変換状態にする（[Phase.LIVE]）。
 * 続きが打たれたら ESCAPE で入力中へ戻してから、そのキーを送る。
 *
 * 句読点（設定によっては感嘆符と疑問符も）は文の切れ目として扱い、そこまでを確定する。
 * 続きを打つたびに前の文まで変換し直さないためで、次の 3 つの場面がある。
 *  - 変換の表示中に句読点を打つ: 表示と句読点を確定する
 *  - 句読点で終わる読みの続きを打つ: 句読点までを確定してから、続きを受け取る
 *  - 句読点だけを打つ: すぐに確定する
 * 変換の前に打った句読点は読みに入れたままにする。打鍵が止まれば、句読点まで含めて AI 補正を頼める。
 *
 * 英単語の綴りをローマ字入力で打つと、かなにならない字が残る（github は「ぎてゅｂ」）。Mozc は読みで辞書を
 * 引くので、ここから英字の表記は出せない。打鍵が止まったら、打ったキーの並びで [words] を引き、あれば
 * その表記を表示する。Mozc は入力中のままで、表示だけを差し替える。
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
    private val words: EnglishWords = EnglishWords { null },
) {
    var config = LiveConversionConfig()

    private var phase = Phase.IDLE
    private var output = EngineOutput()
    private var correction: String? = null

    /** 読みの代わりに表示している英字の表記。入力中（[Phase.COMPOSING]）の間だけ入る。 */
    private var english: String? = null

    /** いまの読みを作った英小文字のキーの並び。ほかのキーが混ざって分からなくなったら null。 */
    private var typed: String? = ""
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
            val e = english
            // 英字の表記も、自動変換の結果と同じ見た目で出す。
            val shown = if (e != null) Phase.LIVE else phase
            val segments = when {
                e != null -> listOf(Segment(e, output.reading))
                phase == Phase.LIVE && c != null -> listOf(Segment(c, output.reading))
                phase == Phase.LIVE -> output.segments.map { it.copy(highlighted = false) }
                else -> output.segments
            }
            return ViewState(
                phase = shown,
                segments = segments,
                cursor = if (shown == Phase.LIVE) segments.sumOf { it.value.length } else output.cursor,
                candidates = if (shown == Phase.LIVE) emptyList() else output.candidates,
                focusedCandidate = if (shown == Phase.LIVE) null else output.focusedCandidate,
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
        val result = when (phase) {
            Phase.LIVE -> onLiveKey(key)
            Phase.COMPOSING -> onComposingKey(key)
            else -> forward(key)
        }
        if (key.char == null || phase != Phase.COMPOSING || !commitsAt(output.reading.singleOrNull())) return result
        // 句読点だけの入力は、変換を待たずに確定する。
        timer.cancel()
        return result.then(forward(ImeKey.of(SpecialKey.ENTER)))
    }

    fun onCandidate(id: Int): KeyResult {
        cancelPending()
        lastAccepted = null
        correction = null
        english = null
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
        english?.let { return commitOurselves(it) }
        return if (phase == Phase.LIVE) onLiveKey(key) else forward(key)
    }

    private fun onComposingKey(key: ImeKey): KeyResult {
        val word = english
        english = null
        if (word != null) {
            val plain = !key.ctrl && !key.shift && !key.alt
            when {
                // Shift や Ctrl と一緒でも、表示しているものを確定する。Mozc に送ると、かなが確定される。
                key.special == SpecialKey.ENTER -> return commitOurselves(word)

                // かなに戻す。自動変換の ESC と同じく、次の編集まで出し直さない。
                plain && key.special == SpecialKey.ESCAPE -> {
                    liveSuppressed = true
                    return KeyResult(true, "", view)
                }

                typesMark(key) -> return commitOurselves(word).then(forward(key))
            }
        }
        // 自動変換を待たずに Enter を押しても、句読点の続きを打っても、待った場合と同じ結果を確定する。
        val enter = key.special == SpecialKey.ENTER && !key.ctrl && !key.shift
        if ((enter || continuesAfterMark(key)) && liveEligible()) {
            if (startLive(requestCorrection = false)) return onLiveKey(key)
        }
        return forward(key)
    }

    private fun onLiveKey(key: ImeKey): KeyResult {
        val shown = correction
        val plain = !key.ctrl && !key.shift && !key.alt
        return when {
            shown != null && plain && key.special == SpecialKey.ENTER -> commitCorrection(shown, config.learning)

            shown != null && plain && (key.special == SpecialKey.SPACE || key.special == SpecialKey.ESCAPE) -> {
                if (config.learning) feedback.reject(feedbackKey(shown))
                correction = null
                correctionDismissed = true
                KeyResult(true, "", view)
            }

            // 句読点は文を続けるために打つ。補正を見て選んだとは限らないので、採否は記録しない。
            continuesAfterMark(key) || typesMark(key) -> {
                val committed =
                    if (shown != null) commitCorrection(shown, learn = false) else forward(ImeKey.of(SpecialKey.ENTER))
                committed.then(forward(key))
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

    /** 句読点で終わる読みの続きを打った。 */
    private fun continuesAfterMark(key: ImeKey): Boolean = key.isText && commitsAt(output.reading.lastOrNull())

    /** 句読点を打った。数字の直後の「.」「,」は、Mozc が小数点や桁区切りとして扱うので、句読点にしない。 */
    private fun typesMark(key: ImeKey): Boolean =
        key.isText && commitsAt(MARK_OF_KEY[key.char]) &&
            !(key.char in NUMBER_SEPARATORS && output.reading.lastOrNull()?.isDigit() == true)

    /** [mark] を打ったら確定する設定か。 */
    private fun commitsAt(mark: Char?): Boolean = when (mark) {
        '、', '。' -> config.commitOnPunctuation
        '！', '？' -> config.commitOnExclamation
        else -> false
    }

    private val ImeKey.isText: Boolean get() = char != null && !ctrl && !alt

    /** 続けて行った 2 つの操作の結果を、1 打鍵の結果にまとめる。 */
    private fun KeyResult.then(next: KeyResult) = KeyResult(next.consumed, commit + next.commit, next.view)

    private fun forward(key: ImeKey): KeyResult {
        val edits = key.char != null || key.special == SpecialKey.BACKSPACE || key.special == SpecialKey.DELETE
        val out = engine.sendKey(key)
        val letter = key.char?.takeIf { key.isText && it in 'a'..'z' }
        typed = when {
            letter == null -> null

            // Mozc が前の内容を確定して、このキーから新しい入力を始めた。
            out.committed.isNotEmpty() -> letter.toString()

            else -> typed?.plus(letter)
        }
        return apply(out, edited = edits)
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
        } else if (phase == Phase.COMPOSING && englishWord() != null) {
            timer.schedule(config.liveDelayMs) {
                english = englishWord()?.takeIf { phase == Phase.COMPOSING }
                if (english != null) onAsyncUpdate(view)
            }
        }
        return KeyResult(out.consumed, out.committed, view)
    }

    /**
     * いまの読みの代わりに出す英字の表記。かなにならない字が残っていて、打ったキーの並びが一覧にあるときだけ。
     * 残っているのが末尾の「ｎ」だけなら出さない。「ん」を打つ途中と区別できない。
     */
    private fun englishWord(): String? {
        val keys = typed ?: return null
        if (!config.liveConversion || liveSuppressed || output.alphanumeric) return null
        val reading = output.reading
        if (output.cursor != output.text.length || reading.lastOrNull() !in ROMAN) return null
        if (reading.last() == 'ｎ' && reading.dropLast(1).none { it in ROMAN }) return null
        return words.find(keys)
    }

    private fun liveEligible(): Boolean =
        config.liveConversion && !liveSuppressed &&
            output.reading.length >= config.minLiveReading &&
            output.cursor == output.text.length &&
            // 子音を打っている途中では変換しない。Mozc は未確定のローマ字を全角で返す。
            output.reading.last() !in ROMAN &&
            // 英数の入力の間は、Space が変換ではなく空白になる。
            !output.alphanumeric

    private fun startLive(requestCorrection: Boolean): Boolean {
        val before = output
        val out = engine.sendKey(ImeKey.of(SpecialKey.SPACE))
        output = out
        if (!out.converting) {
            // 想定外の応答。変換せず、エンジンが返した状態に合わせる。
            if (out.segments.isEmpty()) clearState() else phase = Phase.COMPOSING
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

    private fun commitCorrection(text: String, learn: Boolean): KeyResult {
        val key = feedbackKey(text)
        val result = commitOurselves(text)
        if (learn) {
            feedback.accept(key)
            lastAccepted = key
            engine.learn(key.reading, text)
        }
        return result
    }

    /** Mozc には、こちらで決めた文字列を確定する手段がない。入力を取り消してから、自分で確定する。 */
    private fun commitOurselves(text: String): KeyResult {
        // 変換中なら 1 回目で入力中に戻り、2 回目で入力が消える。入力中なら 1 回目で消える。
        engine.sendKey(ImeKey.of(SpecialKey.ESCAPE))
        engine.sendKey(ImeKey.of(SpecialKey.ESCAPE))
        clearState()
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
        english = null
        typed = ""
        liveSuppressed = false
        correctionDismissed = false
    }

    private companion object {
        val EDITING_KEYS = setOf(SpecialKey.BACKSPACE, SpecialKey.DELETE, SpecialKey.ESCAPE)

        /** ローマ字入力で句読点になるキー。 */
        val MARK_OF_KEY = mapOf(',' to '、', '.' to '。', '!' to '！', '?' to '？')
        val NUMBER_SEPARATORS = setOf(',', '.')

        /** Mozc が、かなにならないローマ字を読みに残すときの字（全角の英小文字）。 */
        val ROMAN = 'ａ'..'ｚ'
    }
}
