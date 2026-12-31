package dev.hirano00o.fudehakobi.ime

import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.UnderlineSpan
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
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
import dev.hirano00o.fudehakobi.core.Phase
import dev.hirano00o.fudehakobi.core.Timer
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
    private var candidateView: CandidateView? = null
    private var guideView: View? = null
    private val emojiPanelLazy = lazy { EmojiPanel(this, { recordEmoji }, ::pickEmoji) }
    private val emojiPanel by emojiPanelLazy
    private var emojiKeyCode = 0
    private var emojiKeyModifiers = 0

    /** 選んだ絵文字を「最近使った絵文字」に覚えてよい欄か。学習を止めている欄とパスワードなどの欄では覚えない。 */
    private var recordEmoji = false
    private var floating: FloatingCandidates? = null

    /** 候補欄を、入力中の文字の近くに出す設定か。入力欄を選んだときに読む。 */
    private var floatingEnabled = false
    private var showSelfRequested = false

    /** 入力欄とのつながりを通して送ったキー（Enter、Backspace、Delete）。離したときも同じ道で送る。 */
    private val sentKeys = mutableSetOf<Int>()

    /** 絵文字キーを押したが、IME のウィンドウが閉じていた。開いたら絵文字の一覧を出す。 */
    private var pendingEmoji = false

    /** 入力の種類がない欄（ターミナルなど）。 */
    private var noInputType = false

    private var japanese = true

    /** パスワード欄など、変換してはいけない欄。 */
    private var directField = false

    /** 端末エミュレーターなど、未確定文字列を表示できない欄。候補欄に代わりに出す。 */
    private var rawField = false

    /** パスワードなどの欄。見えるパスワードの欄を含む。キーの記録を出さない。 */
    private var secretField = false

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
        floating = FloatingCandidates(this, ::select)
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
        if (emojiPanelLazy.isInitialized()) emojiPanel.reset()
        settings.clearLearningPending = false
    }

    override fun onDestroy() {
        Settings.clearLearningNow = null
        handler.removeCallbacksAndMessages(null)
        floating?.dismiss()
        if (emojiPanelLazy.isInitialized()) emojiPanel.hide()
        engine?.sync()
        corrector?.close()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode() = false

    /**
     * 物理キーボードがあっても、入力ビューを出す扱いにする。
     *
     * 既定では端末の設定（物理キーボードの使用中に画面キーボードを表示する）に従い、オフだと
     * [showStrip] がウィンドウを出すよう頼んでも断られる。物理キーボードの使用中、入力ビューの中身は
     * [updateGuide] が隠す。枠組みが super の呼び出しを求めるので呼ぶが、結果は使わない。
     */
    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onCreateCandidatesView(): View =
        CandidateView(this, onSelect = ::select).also { candidateView = it }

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

    /**
     * 絵文字の一覧を出し入れする。一覧は IME のウィンドウに付けて浮かせるので、ウィンドウが閉じていれば
     * 出すよう頼み、開いたときに出す（[showPendingEmoji]）。
     */
    private fun toggleEmoji() {
        if (emojiPanel.isOpen) {
            emojiPanel.hide()
        } else {
            pendingEmoji = !showEmoji()
            if (pendingEmoji) requestShowSelf(0)
        }
        trace { "emoji shown=${emojiPanel.isOpen} pending=$pendingEmoji ${windowState()}" }
    }

    /** 出せたら true。IME のウィンドウが出ていなければ出せない。 */
    private fun showEmoji(): Boolean {
        val decor = window?.window?.decorView
        return decor != null && isShowInputRequested && window?.isShowing == true && emojiPanel.show(decor)
    }

    /** 絵文字キーを押したときに IME のウィンドウが閉じていた。開いたので出す。 */
    private fun showPendingEmoji() {
        if (pendingEmoji && showEmoji()) pendingEmoji = false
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
        showSelfRequested = false
        floating?.clear()
        showStrip(null)

        val type = attribute.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        val password = when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD

            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> true

            else -> false
        }
        directField = password
        val visiblePassword = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        noInputType = type == InputType.TYPE_NULL
        rawField = noInputType || visiblePassword
        secretField = directField || visiblePassword

        floatingEnabled = settings.floatingCandidates && !directField
        // 前の欄で頼んだまま出せなかった絵文字の一覧を、後から出さない。同じ欄の入力のやり直しでは残す。
        if (!restarting) pendingEmoji = false
        emojiKeyCode = settings.emojiKeyCode
        emojiKeyModifiers = settings.emojiKeyModifiers
        floating?.vertical = settings.verticalCandidates
        // 欄の種類は、アプリが決めた値で、入力内容ではない。
        trace {
            "startInput inputType=0x${type.toString(16)} imeOptions=0x${attribute.imeOptions.toString(16)} " +
                "direct=$directField raw=$rawField"
        }
        if (floatingEnabled) {
            val accepted = currentInputConnection?.requestCursorUpdates(
                InputConnection.CURSOR_UPDATE_IMMEDIATE or InputConnection.CURSOR_UPDATE_MONITOR,
            )
            trace { "requestCursorUpdates accepted=$accepted" }
        }

        val private = attribute.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        val learning = settings.learning && !private
        recordEmoji = learning && !secretField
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
        floating?.recreateView()
        emojiPanel.reset()
        super.onConfigurationChanged(newConfig)
    }

    override fun onUpdateCursorAnchorInfo(info: CursorAnchorInfo) {
        if (floatingEnabled) floating?.updateAnchor(info)
    }

    override fun onFinishInput() {
        floating?.dismiss()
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
        // システムの要求でウィンドウが開いた。次に閉じられたら、また頼めるようにする。
        showSelfRequested = false
        showPendingEmoji()
        trace { "startInputView ${windowState()}" }
    }

    override fun onStartCandidatesView(info: EditorInfo?, restarting: Boolean) {
        super.onStartCandidatesView(info, restarting)
        trace { "startCandidatesView ${windowState()}" }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        showPendingEmoji()
        trace { "windowShown ${windowState()}" }
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        floating?.dismiss()
        emojiPanel.hide()
        pendingEmoji = false
        trace { "windowHidden ${windowState()}" }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val wasJapanese = japanese
        val consumed = handleKeyDown(keyCode, event)
        traceKey("keyDown", event, wasJapanese, consumed)
        return consumed
    }

    /**
     * 受け取ったキーの記録。パスワードなどの欄では出さない（行の数から長さが分かる）。
     *
     * 文字のキーは、修飾キーと一緒でも `char` とだけ出す。Shift と CapsLock は、大文字か小文字かが
     * 分かるので出さない。
     */
    private fun traceKey(what: String, event: KeyEvent, wasJapanese: Boolean, consumed: Boolean) {
        if (secretField) return
        trace {
            val key = if (event.isPrintingKey) "char" else KeyEvent.keyCodeToString(event.keyCode)
            val modifiers = event.metaState and (KeyEvent.META_SHIFT_MASK or KeyEvent.META_CAPS_LOCK_ON or META_CAP_LOCKED).inv()
            "$what key=$key modifiers=0x${modifiers.toString(16)} repeat=${event.repeatCount} " +
                "source=0x${event.source.toString(16)} device=${event.deviceId} flags=0x${event.flags.toString(16)} " +
                "japanese=$wasJapanese raw=$rawField consumed=$consumed"
        }
    }

    /**
     * 絵文字の一覧を出すキー。Android の絵文字キーか、設定画面で登録した組み合わせ。
     * Clicks の絵文字キーは、Android の絵文字キーではなく、Alt と文字のキーの組み合わせで届く。
     */
    private fun isEmojiKey(event: KeyEvent): Boolean = event.keyCode == KeyEvent.KEYCODE_EMOJI_PICKER ||
        (emojiKeyCode != 0 && event.keyCode == emojiKeyCode && KeyMapper.chordModifiers(event) == emojiKeyModifiers)

    private fun handleKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // 設定画面が、絵文字の一覧を出すキーを受け取っている。こちらでは使わない。
        if (Settings.capturingEmojiKey) return super.onKeyDown(keyCode, event)
        // 絵文字の一覧は Mozc を使わないので、どの欄でも出せる。
        if (isEmojiKey(event)) {
            if (event.repeatCount == 0) toggleEmoji()
            heldKeys += keyCode
            return true
        }
        val c = controller
        if (c == null || directField) return passToApp(keyCode, event)
        if (KeyMapper.isToggle(event)) {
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
     * Enter、Backspace、Delete は、入力欄とのつながりを通して送る（[KeyRoute]）。送れなければ、キーのまま渡す。
     * Enter に割り当てられた動作（送信、完了、検索など）を IME の側で実行する方法は採らない。キーの Enter を
     * 自分で受けて処理するアプリ（ブラウザのページ内検索で、Enter で次へ進むなど）で、Enter が効かなくなる。
     */
    private fun passToApp(keyCode: Int, event: KeyEvent): Boolean {
        val route = KeyRoute.of(KeyMapper.special(keyCode), typed = !noInputType, connected = currentInputConnection != null)
        // 届いたキーをそのまま送るので、修飾キーと繰り返しは伝わる。
        val sent = route == KeyRoute.CONNECTION && currentInputConnection?.sendKeyEvent(event) == true
        if (sent) sentKeys += keyCode
        // パスワードなどの欄では、キーの記録（[traceKey]）と同じく出さない。削除の回数が分かってしまう。
        if (route != KeyRoute.RAW && !secretField) trace { "pass route=$route sent=$sent" }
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
        if (c.isIdle || rawField) return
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
        updateStrip(ViewState())
    }

    private fun toggle(c: LiveConversionController) {
        val text = c.commitDisplayed()
        japanese = !japanese
        render(text, ViewState())
        // 切り替えた結果が分かるように、少しの間だけ状態を出す。
        showStrip(ViewState())
        handler.postDelayed({ if (c.isIdle) showStrip(null) }, 800)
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
            if (!rawField) {
                if (state.segments.isNotEmpty()) {
                    ic.setComposingText(decorate(state), 1)
                    composingShown = true
                } else if (composingShown) {
                    ic.setComposingText("", 1)
                    ic.finishComposingText()
                    composingShown = false
                }
            }
            ic.endBatchEdit()
        }
        updateStrip(state)
    }

    /**
     * 候補欄に [state] を出す。null なら隠す。
     *
     * 設定が「入力中の文字の近く」で、アプリからカーソルの位置が届いていれば、浮かせて出す（[FloatingCandidates]）。
     * そうでなければ、画面下部の候補欄に出す。
     *
     * 候補欄の親（枠組みの fullscreenArea）の表示は、枠組みが全画面かどうかを決めたときの候補欄の状態に
     * 合わせたきり、[setCandidatesViewShown] では変わらない。候補欄を隠した状態で決まると、後から出しても
     * 親が隠れたままで見えない。[setExtractViewShown] を切り替えると枠組みが親の表示を合わせ直すので、
     * 往復させて元の値に戻す。全画面にはしないので、抽出表示そのものには影響しない。
     *
     * 利用者が戻る操作などで IME のウィンドウを閉じた後は、IME の側から候補欄だけを出しても画面に出ない。
     * システムにウィンドウを出すよう頼み直す。頼むのは、入力欄ごと、閉じるたびに 1 回。変換が終わっても閉じ直さない。入力欄に入った直後と同じ状態に戻る。
     */
    private fun showStrip(state: ViewState?) {
        val shown = state != null
        val preedit = if (rawField) state?.text else null
        val decor = window?.window?.decorView
        // ウィンドウが要求済みでない間（出し直しを頼んで待っている間を含む）は、浮かせない。
        // 下で候補欄を隠すとウィンドウごと閉じ、浮かせた表示も一緒に消える。
        val floated = state != null && floatingEnabled && decor != null && isShowInputRequested &&
            window?.isShowing == true &&
            floating?.show(decor, state, japanese, preedit) == true
        if (!floated) floating?.dismiss()
        if (state != null && !floated) candidateView?.show(state, japanese, preedit)
        setCandidatesViewShown(shown && !floated)
        setExtractViewShown(false)
        setExtractViewShown(true)
        if (isShowInputRequested) {
            showSelfRequested = false
        } else if (shown && !showSelfRequested) {
            // 頼みは後から届く。届くまでの間や、通らなかったときに、打鍵のたびに頼み直さない。
            showSelfRequested = true
            trace { "requestShowSelf" }
            requestShowSelf(0)
        }
    }

    private fun updateStrip(state: ViewState) {
        val visible = state.phase != Phase.IDLE &&
            (rawField || state.candidates.isNotEmpty() || state.corrected)
        showStrip(if (visible) state else null)
        trace {
            "strip phase=${state.phase} segments=${state.segments.size} candidates=${state.candidates.size} " +
                "focused=${state.focusedCandidate != null} corrected=${state.corrected} want=$visible ${windowState()}"
        }
        // 配置が済んだ後の状態も見る。記録しないときは、処理を積まない。
        if (visible && tracing) candidateView?.post { trace { "strip after layout ${windowState()}" } }
    }

    /**
     * 表示の不具合を調べるための記録。`adb shell setprop log.tag.FudehakobiIme DEBUG` で有効になる。
     * 入力内容（読み、変換結果、左文脈、どの文字のキーを押したか）は出さない。件数、表示の状態、欄の種類、
     * 文字以外のキーの名前（ENTER、矢印、修飾キーなど）を出す。
     * 行の数と時刻から、打鍵の回数と間隔は分かる。
     */
    private inline fun trace(message: () -> String) {
        if (tracing) Log.d(TAG, message())
    }

    private val tracing get() = Log.isLoggable(TAG, Log.DEBUG)

    private fun windowState(): String {
        val strip = candidateView
        val decor = window?.window?.decorView
        val config = resources.configuration
        return "inputRequested=$isShowInputRequested inputShown=$isInputViewShown " +
            "evaluateInput=${super.onEvaluateInputViewShown()} keyboard=${config.keyboard} hardHidden=${config.hardKeyboardHidden} " +
            "window=${window?.isShowing} decorHeight=${decor?.height} " +
            "imeInset=${decor?.rootWindowInsets?.isVisible(WindowInsets.Type.ime())} " +
            "stripAttached=${strip?.isAttachedToWindow} stripParentShown=${(strip?.parent as? View)?.isShown} " +
            "areaVisibility=${(strip?.parent?.parent as? View)?.visibility} " +
            "stripShown=${strip?.isShown} stripSize=${strip?.width}x${strip?.height} " +
            "floating=${floating?.isShowing} anchor=${floating?.hasAnchor}"
    }

    private fun decorate(state: ViewState): CharSequence {
        val s = SpannableString(state.text)
        if (s.isEmpty()) return s
        s.setSpan(UnderlineSpan(), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (state.corrected) {
            s.setSpan(BackgroundColorSpan(CORRECTED_COLOR), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        var start = 0
        for (segment in state.segments) {
            val end = start + segment.value.length
            if (segment.highlighted) {
                s.setSpan(BackgroundColorSpan(FOCUS_COLOR), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            start = end
        }
        // 途中にあるカーソルは、次の文字に色を付けて示す。
        if (state.phase == Phase.COMPOSING && state.cursor < s.length) {
            s.setSpan(BackgroundColorSpan(FOCUS_COLOR), state.cursor, state.cursor + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return s
    }

    private class HandlerTimer(private val handler: Handler) : Timer {
        private var scheduled: Runnable? = null

        override fun schedule(delayMs: Long, action: () -> Unit) {
            cancel()
            scheduled = Runnable {
                scheduled = null
                action()
            }.also { handler.postDelayed(it, delayMs) }
        }

        override fun cancel() {
            scheduled?.let(handler::removeCallbacks)
            scheduled = null
        }
    }

    private companion object {
        const val TAG = "FudehakobiIme"
        const val ENGLISH_WORDS = "english_words.txt"

        /** KeyEvent の公開されていない META_CAP_LOCKED。大文字か小文字かが分かるので、記録から除く。 */
        const val META_CAP_LOCKED = 0x100
        const val FOCUS_COLOR = 0x553F7FFF
        const val CORRECTED_COLOR = 0x33338D85
    }
}
