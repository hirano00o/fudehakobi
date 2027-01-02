package dev.hirano00o.fudehakobi.ime

import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.CursorAnchorInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import dev.hirano00o.fudehakobi.LearningData
import dev.hirano00o.fudehakobi.ai.LocalCorrector
import dev.hirano00o.fudehakobi.core.EnglishWordList
import dev.hirano00o.fudehakobi.core.FeedbackStore
import dev.hirano00o.fudehakobi.core.KeyResult
import dev.hirano00o.fudehakobi.core.KeyRoute
import dev.hirano00o.fudehakobi.core.LeftContext
import dev.hirano00o.fudehakobi.core.LiveConversionController
import dev.hirano00o.fudehakobi.core.ViewState
import dev.hirano00o.fudehakobi.mozc.MozcEngine
import dev.hirano00o.fudehakobi.settings.Settings
import java.io.IOException

/** 物理キーボード用の IME。変換の状態は [LiveConversionController] が持ち、ここは Android との橋渡しだけをする。 */
class FudehakobiImeService : InputMethodService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var settings: Settings
    private var engine: MozcEngine? = null
    private var corrector: LocalCorrector? = null
    private var controller: LiveConversionController? = null
    private var feedback: FeedbackStore? = null
    private lateinit var strip: CandidateStrip
    private var guideView: View? = null
    private val emoji = EmojiController(this, ::emojiAnchor, { requestShowSelf(0) }, ::pickEmoji)
    private var emojiKey: KeyChord? = null
    private var toggleKey = KeyChord.DEFAULT_TOGGLE

    /** 入力欄とのつながりを通して送ったキー（Enter、Backspace、Delete）。離したときも同じ道で送る。 */
    private val sentKeys = mutableSetOf<Int>()

    /** いまの入力欄の種類。入力欄を選んだときに決める。 */
    private var fieldKind = FieldKind.PLAIN

    private var japanese = true

    private var leftContext = ""
    private var composingShown = false
    private var lastCandidatesStart = -1

    /** onKeyDown で受け取ったキーは、対応する onKeyUp も受け取る。 */
    private val heldKeys = HashSet<Int>()

    @Volatile
    private var englishWords: EnglishWordList? = null

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        strip = CandidateStrip(
            this,
            ::select,
            raw = { fieldKind.raw },
            japanese = { japanese },
            evaluateInput = { super.onEvaluateInputViewShown() },
        )
        Settings.clearLearningNow = ::clearLearningIfPending
        val mozc = MozcEngine.create(this)
        if (mozc == null) {
            clearLearningIfPending()
            return
        }
        engine = mozc
        val store = LearningData.feedback(this).also { feedback = it }
        val ai = LocalCorrector(this, handler, settings.correctionTimeoutMs) { id, text -> controller?.onCorrection(id, text) }
        corrector = ai
        controller = LiveConversionController(
            engine = mozc,
            corrector = ai,
            feedback = store,
            timer = HandlerTimer(handler),
            leftContext = { leftContext },
            onAsyncUpdate = { render("", it) },
            words = { englishWords?.find(it) },
        )
        loadEnglishWords()
        clearLearningIfPending()
    }

    /** 英字の表記の一覧を読む。数万行あるので、別のスレッドで読む。読み終えるまでと、同梱していないときは使わない。 */
    private fun loadEnglishWords() {
        Thread {
            englishWords = try {
                assets.open(ENGLISH_WORDS).bufferedReader().useLines { EnglishWordList(it) }
            } catch (_: IOException) {
                null
            }
        }.start()
    }

    /**
     * 設定画面で頼まれていたら、学習内容（Mozc の変換履歴、AI 補正の採否、最近使った絵文字）を消す。
     * 変換の途中なら、画面の文字は残して、変換をやめてから消す。
     */
    private fun clearLearningIfPending() {
        if (!settings.clearLearningPending) return
        // 起動の途中（変換が始まっていない）では、画面を触らない。
        controller?.takeIf { !it.isIdle }?.let(::dropComposition)
        // 変換履歴と、予測の学習。Mozc の側で、書き換えの学習（Rewriter）と予測の履歴（Predictor）を消す。
        engine?.clearHistory()
        // 読み込んである採否を消す。ファイルと最近使った絵文字は、IME が動いていなくても消せるので、設定の側で消す。
        feedback?.clear()
        LearningData.clear(this)
        emoji.resetIfCreated()
        settings.clearLearningPending = false
    }

    override fun onDestroy() {
        Settings.clearLearningNow = null
        handler.removeCallbacksAndMessages(null)
        strip.dismissFloating()
        emoji.hideIfCreated()
        engine?.sync()
        corrector?.close()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode() = false

    /**
     * 物理キーボードがあっても、入力ビューを出す扱いにする。
     *
     * 既定では端末の設定（物理キーボードの使用中に画面キーボードを表示する）に従い、オフだと
     * [CandidateStrip.show] がウィンドウを出すよう頼んでも断られる。物理キーボードの使用中、入力ビューの中身は
     * [updateGuide] が隠す。枠組みが super の呼び出しを求めるので呼ぶが、結果は使わない。
     */
    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onCreateCandidatesView(): View = strip.createView()

    private fun select(id: Int) {
        controller?.let { handle(it.onCandidate(id)) }
    }

    /**
     * 物理キーボードがないときか、Mozc を読み込めなかったときの案内。
     * フリック入力は未実装なので、別の IME へ切り替えられるようにする。
     */
    override fun onCreateInputView(): View = LinearLayout(this).apply {
        guideView = this
        updateGuide()
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        val pad = (24 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, pad * 2)
        addView(
            TextView(context).apply {
                text = if (engine == null) "Mozc を読み込めませんでした" else "物理キーボードを接続してください"
            },
        )
        addView(
            Button(context).apply {
                text = "ほかのキーボードに切り替える"
                setOnClickListener { if (!switchToPreviousInputMethod()) requestShowInputMethodPicker() }
            },
        )
    }

    /**
     * 物理キーボードがつながっていて入力できるときは、案内を出さない。
     *
     * 入力ビューそのものを出さない（[onEvaluateInputViewShown] で false を返す）方法は採らない。
     * システムが IME のウィンドウを出さなくなる。
     */
    private fun updateGuide() {
        val config = resources.configuration
        val hardKeyboard = config.keyboard != Configuration.KEYBOARD_NOKEYS &&
            config.hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES
        guideView?.visibility = if (hardKeyboard && engine != null) View.GONE else View.VISIBLE
    }

    /** 絵文字の一覧を出し入れする。 */
    private fun toggleEmoji() {
        emoji.toggle()
        trace { "emoji shown=${emoji.isOpen} pending=${emoji.pending} ${strip.windowState()}" }
    }

    /** 絵文字の一覧を付ける IME のウィンドウ。ウィンドウが出ていなければ null。 */
    private fun emojiAnchor(): View? {
        val decor = window?.window?.decorView
        return decor?.takeIf { isShowInputRequested && window?.isShowing == true }
    }

    /** 変換中の文字があれば先に確定し、続けて絵文字を入れる。 */
    private fun pickEmoji(emoji: String) {
        render((controller?.commitDisplayed() ?: "") + emoji, ViewState())
    }

    private fun requestShowInputMethodPicker() {
        getSystemService(android.view.inputmethod.InputMethodManager::class.java).showInputMethodPicker()
    }

    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        controller?.reset()
        composingShown = false
        lastCandidatesStart = -1
        heldKeys.clear()
        strip.onStartInput()

        val type = attribute.inputType
        fieldKind = FieldKind.of(type)

        strip.floatingEnabled = settings.floatingCandidates && !fieldKind.direct
        // 前の欄で頼んだまま出せなかった絵文字の一覧を、後から出さない。同じ欄の入力のやり直しでは残す。
        if (!restarting) emoji.cancelPending()
        emojiKey = settings.emojiKey
        toggleKey = settings.toggleKey
        strip.vertical = settings.verticalCandidates
        // 欄の種類は、アプリが決めた値で、入力内容ではない。
        trace {
            "startInput inputType=0x${type.toString(16)} imeOptions=0x${attribute.imeOptions.toString(16)} " +
                "direct=${fieldKind.direct} raw=${fieldKind.raw}"
        }
        if (strip.floatingEnabled) {
            val accepted = currentInputConnection?.requestCursorUpdates(
                InputConnection.CURSOR_UPDATE_IMMEDIATE or InputConnection.CURSOR_UPDATE_MONITOR,
            )
            trace { "requestCursorUpdates accepted=$accepted" }
        }

        val learning = fieldKind.mayLearn(settings.learning, attribute.imeOptions)
        emoji.mayRecord = learning
        engine?.learning = learning
        engine?.fullWidthSpace = settings.fullWidthSpace
        engine?.reloadUserDictionaryIfChanged()
        corrector?.updateTimeout(settings.correctionTimeoutMs)
        controller?.let {
            it.config = it.config.copy(
                liveConversion = settings.liveConversion,
                liveDelayMs = settings.liveDelayMs.toLong(),
                correction = settings.correction,
                learning = learning,
                commitOnPunctuation = settings.commitOnPunctuation,
                commitOnExclamation = settings.commitOnExclamation,
            )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        // 枠組みは、この後で入力をやり直す（onStartInput）。そこで変換の状態を捨てるので、
        // 変換中の文字があれば、先に表示どおりに確定する。確定しないと、入力欄に未確定の文字だけが残り、
        // 次に打った文字で置き換わる。
        controller?.takeIf { !it.isIdle }?.let { render(it.commitDisplayed(), ViewState()) }
        strip.onConfigurationChanged()
        emoji.onConfigurationChanged()
        super.onConfigurationChanged(newConfig)
    }

    override fun onUpdateCursorAnchorInfo(info: CursorAnchorInfo) {
        strip.updateAnchor(info)
    }

    override fun onFinishInput() {
        strip.dismissFloating()
        controller?.reset()
        composingShown = false
        super.onFinishInput()
    }

    /**
     * IME のウィンドウが隠れても、変換中の文字を確定しない。
     *
     * 既定の実装は finishComposingText を呼ぶ。入力ビューが出ていないときは、候補欄を隠すだけで
     * ウィンドウごと隠れるので、入力欄だけが確定され、こちらは読みを持ったままになって文字が重複する。
     * 物理キーボードでは、ウィンドウが隠れていても入力は続く。
     */
    override fun onFinishInputView(finishingInput: Boolean) = Unit

    /** [onFinishInputView] と同じ理由で、確定しない。 */
    override fun onFinishCandidatesView(finishingInput: Boolean) = Unit

    // 最初の入力が始まる前は、info が null で呼ばれることがある。
    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        updateGuide()
        strip.onStartInputView()
        emoji.showPending()
        trace { "startInputView ${strip.windowState()}" }
    }

    override fun onStartCandidatesView(info: EditorInfo?, restarting: Boolean) {
        super.onStartCandidatesView(info, restarting)
        trace { "startCandidatesView ${strip.windowState()}" }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        // ここではまだウィンドウが見える状態になっていないので、描かれるときに出す。
        window?.window?.decorView?.let(emoji::showPendingWhenDrawn)
        trace { "windowShown ${strip.windowState()}" }
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        strip.dismissFloating()
        emoji.onWindowHidden()
        trace { "windowHidden ${strip.windowState()}" }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val wasJapanese = japanese
        val consumed = handleKeyDown(keyCode, event)
        traceKey("keyDown", event, wasJapanese, consumed)
        return consumed
    }

    /** 受け取ったキーの記録（[KeyTrace]）。パスワードなどの欄では出さない（行の数から長さが分かる）。 */
    private fun traceKey(what: String, event: KeyEvent, wasJapanese: Boolean, consumed: Boolean) {
        if (fieldKind.secret) return
        trace { KeyTrace.message(what, event, wasJapanese, fieldKind.raw, consumed) }
    }

    /**
     * 絵文字の一覧を出すキー。Android の絵文字キーか、設定画面で登録した組み合わせ。
     * Clicks の絵文字キーは、Android の絵文字キーではなく、Alt と文字のキーの組み合わせで届く。
     */
    private fun isEmojiKey(event: KeyEvent): Boolean =
        event.keyCode == KeyEvent.KEYCODE_EMOJI_PICKER || KeyMapper.chord(event) == emojiKey

    private fun handleKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // 設定画面が、登録するキーを受け取っている。こちらでは使わない。
        if (Settings.capturingKey) return super.onKeyDown(keyCode, event)
        // 絵文字の一覧は Mozc を使わないので、どの欄でも出せる。
        if (isEmojiKey(event)) {
            if (event.repeatCount == 0) toggleEmoji()
            heldKeys += keyCode
            return true
        }
        val c = controller
        if (c == null || fieldKind.direct) return passToApp(keyCode, event)
        if (KeyMapper.isToggle(event, toggleKey)) {
            if (event.repeatCount == 0) toggle(c)
            heldKeys += keyCode
            return true
        }
        if (!japanese) return passToApp(keyCode, event)
        val key = KeyMapper.map(event) ?: return passToApp(keyCode, event)
        // 未入力のときのショートカットは、すべてアプリに任せる。
        if (c.isIdle && (key.ctrl || key.alt)) return passToApp(keyCode, event)

        if (c.isIdle) captureContext()
        val result = c.onKey(key)
        handle(result)
        if (!result.consumed) return passToApp(keyCode, event)
        heldKeys += keyCode
        return true
    }

    /**
     * こちらで使わなかったキーを、アプリに渡す。
     *
     * Enter、Backspace、Delete、矢印は、入力欄とのつながりを通して送る（[KeyRoute]）。送れなければ、キーのまま渡す。
     * Enter に割り当てられた動作（送信、完了、検索など）を IME の側で実行する方法は採らない。キーの Enter を
     * 自分で受けて処理するアプリ（ブラウザのページ内検索で、Enter で次へ進むなど）で、Enter が効かなくなる。
     */
    private fun passToApp(keyCode: Int, event: KeyEvent): Boolean {
        val route = KeyRoute.of(KeyMapper.special(keyCode), typed = !fieldKind.noInputType, connected = currentInputConnection != null)
        // 届いたキーをそのまま送るので、修飾キーと繰り返しは伝わる。
        val sent = route == KeyRoute.CONNECTION && currentInputConnection?.sendKeyEvent(event) == true
        if (sent) sentKeys += keyCode
        // パスワードなどの欄では、キーの記録（[traceKey]）と同じく出さない。削除の回数が分かってしまう。
        if (route != KeyRoute.RAW && !fieldKind.secret) trace { "pass route=$route sent=$sent" }
        return sent || super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val consumed = when {
            heldKeys.remove(keyCode) -> true

            // 押したときにつながりを通して送ったキー。離したときも同じ道で送る。入力欄が変わっていても送る
            // （押したままの扱いにならないように）。送れなければ、キーのまま渡す。
            sentKeys.remove(keyCode) -> currentInputConnection?.sendKeyEvent(event) == true || super.onKeyUp(keyCode, event)

            else -> super.onKeyUp(keyCode, event)
        }
        traceKey("keyUp", event, japanese, consumed)
        return consumed
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        lastCandidatesStart = candidatesStart
        val c = controller ?: return
        if (c.isIdle || fieldKind.raw) return
        if (candidatesStart >= 0) {
            if (newSelStart < candidatesStart || newSelStart > candidatesEnd) dropComposition(c)
        } else {
            // 直前の確定の通知が遅れて届くことがある。少し待っても戻らなければ、アプリが未確定文字列を消したとみなす。
            handler.removeCallbacks(checkComposition)
            handler.postDelayed(checkComposition, 150)
        }
    }

    private val checkComposition = Runnable {
        val c = controller
        if (c != null && !c.isIdle && composingShown && lastCandidatesStart < 0) dropComposition(c)
    }

    /** 画面に出ている文字はそのまま残し、変換だけをやめる。 */
    private fun dropComposition(c: LiveConversionController) {
        currentInputConnection?.finishComposingText()
        composingShown = false
        c.reset()
        strip.update(ViewState())
    }

    private fun toggle(c: LiveConversionController) {
        val text = c.commitDisplayed()
        japanese = !japanese
        render(text, ViewState())
        // 切り替えた結果が分かるように、少しの間だけ状態を出す。
        strip.show(ViewState())
        handler.postDelayed({ if (c.isIdle) strip.show(null) }, 800)
    }

    private fun captureContext() =
        updateContext(currentInputConnection?.getTextBeforeCursor(LeftContext.MAX_LENGTH, 0)?.toString().orEmpty())

    /** 改行やタブなどの境界より前は、別の行や欄なので文脈に使わない。 */
    private fun updateContext(text: String) {
        leftContext = LeftContext.from(text)
        engine?.precedingText = leftContext
    }

    private fun handle(result: KeyResult) = render(result.commit, result.view)

    private fun render(commit: String, state: ViewState) {
        val ic = currentInputConnection
        if (ic != null) {
            ic.beginBatchEdit()
            if (commit.isNotEmpty()) {
                ic.commitText(commit, 1)
                composingShown = false
                updateContext(leftContext + commit)
            }
            if (!fieldKind.raw) {
                if (state.segments.isNotEmpty()) {
                    ic.setComposingText(composingText(state), 1)
                    composingShown = true
                } else if (composingShown) {
                    ic.setComposingText("", 1)
                    ic.finishComposingText()
                    composingShown = false
                }
            }
            ic.endBatchEdit()
        }
        strip.update(state)
    }

    private companion object {
        const val ENGLISH_WORDS = "english_words.txt"
    }
}
