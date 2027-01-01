package dev.hirano00o.fudehakobi.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import dev.hirano00o.fudehakobi.BuildConfig
import dev.hirano00o.fudehakobi.LearningData
import dev.hirano00o.fudehakobi.R
import dev.hirano00o.fudehakobi.ai.CorrectorBenchmark
import dev.hirano00o.fudehakobi.ai.CpuFeatures
import dev.hirano00o.fudehakobi.ai.MODEL_ASSET
import dev.hirano00o.fudehakobi.ime.KeyChord
import dev.hirano00o.fudehakobi.ime.KeyMapper

class SettingsActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var tryOut: EditText
    private val shortcutLabels = mutableMapOf<Shortcut, TextView>()

    /** 登録するキーを受け取っている最中の、キーの役目。 */
    private var capturing: Shortcut? = null

    /** 速度の測定を出す版（debug）でだけ入る。 */
    private lateinit var benchmarkResult: TextView

    /** 速度を測っている最中だけ入る。 */
    private var benchmark: CorrectorBenchmark? = null

    /** 登録するキーを受け取っている最中に押されたキー。離したときのキーも、ここで止める。 */
    private var capturedKeyCode = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        section(column, "はじめに")
        column.addView(
            button("1. ふではこびを有効にする") {
                startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
            },
        )
        column.addView(
            button("2. ふではこびに切り替える") {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            },
        )
        tryOut = EditText(this)
        column.addView(tryOut)
        column.addView(TextView(this).apply { text = "設定は、次に入力欄を選んだときから反映されます。" })

        section(column, "変換")
        column.addView(toggle("ライブ変換", settings.liveConversion) { settings.liveConversion = it })
        slider(column, "変換までの待ち時間", 0, 1000, settings.liveDelayMs) { settings.liveDelayMs = it }
        column.addView(
            toggle("「、」「。」でそこまでを確定する（変換の前に打ったときは、次の文字で確定。オフなら、続きと一緒に変換し直す）", settings.commitOnPunctuation) {
                settings.commitOnPunctuation = it
            },
        )
        column.addView(
            toggle("「！」「？」でそこまでを確定する", settings.commitOnExclamation) { settings.commitOnExclamation = it },
        )
        column.addView(toggle("未入力時の Space を全角にする", settings.fullWidthSpace) { settings.fullWidthSpace = it })

        section(column, "AI 補正")
        if (!CpuFeatures.correctorSupported) column.addView(TextView(this).apply { text = CORRECTION_UNSUPPORTED })
        column.addView(toggle("AI 補正", settings.correction) { settings.correction = it })
        slider(
            column,
            "AI 補正を待つ時間（長い文ほど時間がかかる。超えたら補正を出さない。短くしすぎると、短い文でも出なくなる）",
            Settings.CORRECTION_TIMEOUT_MIN_MS,
            Settings.CORRECTION_TIMEOUT_MAX_MS,
            settings.correctionTimeoutMs,
        ) { settings.correctionTimeoutMs = it }

        section(column, "学習")
        column.addView(toggle("学習（変換履歴と AI 補正の採否）", settings.learning) { settings.learning = it })
        val cleared = TextView(this)
        column.addView(
            button("学習内容を消す") {
                AlertDialog.Builder(this)
                    .setMessage("変換履歴、AI 補正の採否、最近使った絵文字を消します。元に戻せません。")
                    .setPositiveButton("消す") { _, _ ->
                        settings.clearLearningPending = true
                        // IME が動いていなければ、ここで消せるものだけ消す。変換履歴は、次に IME が動いたときに消える。
                        Settings.clearLearningNow?.invoke() ?: LearningData.clear(this)
                        cleared.text = if (settings.clearLearningPending) {
                            "AI 補正の採否と最近使った絵文字を消しました。変換履歴は、次にふではこびで入力するときに消します。"
                        } else {
                            "学習内容を消しました。"
                        }
                    }
                    .setNegativeButton("やめる", null)
                    .show()
            },
        )
        column.addView(cleared)

        section(column, "候補一覧")
        column.addView(
            toggle("候補一覧を入力中の文字の近くに出す（オフ、または対応していないアプリでは画面の最下部）", settings.floatingCandidates) {
                settings.floatingCandidates = it
            },
        )
        column.addView(
            toggle("近くに出す候補一覧を縦に並べる（オフで横 1 行。画面の最下部に出すときは、いつも横 1 行）", settings.verticalCandidates) {
                settings.verticalCandidates = it
            },
        )

        section(column, "キーの割り当て")
        for (shortcut in Shortcut.entries) {
            column.addView(TextView(this).also { shortcutLabels[shortcut] = it })
            column.addView(button("${shortcut.title}を登録する") { capture(shortcut) })
            column.addView(
                button(shortcut.resetLabel) {
                    capture(null)
                    showShortcuts(blocked = shortcut.takeUnless(::reset))
                },
            )
        }
        showShortcuts()

        section(column, "辞書")
        column.addView(button("辞書に語を登録する") { startActivity(Intent(this, UserDictionaryActivity::class.java)) })

        // 速度の測定は開発のためのもの。配る版（release）には出さない。
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) addBenchmark(column)

        setContentView(ScrollView(this).apply { addView(column) }.also(::avoidSystemBars))
    }

    /**
     * 画面の右上のメニュー（︙）に「このアプリについて」と「ライセンス」を置く。
     * メニューは、テーマにアクションバーがあるので出る。
     */
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuItem(menu, ABOUT_TITLE) { showAbout() }
        menuItem(menu, LICENSES_TITLE) { startActivity(Intent(this, LicensesActivity::class.java)) }
        return true
    }

    private fun menuItem(menu: Menu, title: String, onClick: () -> Unit) {
        menu.add(title).apply {
            setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
            setOnMenuItemClickListener {
                onClick()
                true
            }
        }
    }

    private fun showAbout() {
        // キーの受け取りの途中なら、やめる。窓を閉じた後に、受け取りが続いたままにしない。
        capture(null)
        val dialog = AlertDialog.Builder(this)
            .setTitle(ABOUT_TITLE)
            .setMessage(aboutText())
            .setPositiveButton("閉じる", null)
            .show()
        // 不具合の報告に写せるように、選べるようにする。
        dialog.findViewById<TextView>(android.R.id.message)?.setTextIsSelectable(true)
    }

    /** 名前、版、ビルドの元、同梱物の版。どのビルドかを見分けるためのもの。 */
    private fun aboutText() = listOf(
        "${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        "ビルドの元: ${BuildConfig.SOURCE_COMMIT.ifEmpty { "不明" }}",
        "かな漢字変換: Mozc ${BuildConfig.MOZC_COMMIT}",
        "AI 補正: ${MODEL_ASSET.removeSuffix(".gguf")}",
        "インターネットに接続しません。権限を 1 つも持ちません。",
        // 文字で出すだけ。開くのは利用者が写して行う（このアプリからは何も開かない）。
        "ソースコード: $SOURCE_URL",
    ).joinToString("\n")

    override fun onPause() {
        // 受け取りの途中で画面を離れたら、やめる。IME がキーを使わないままになるのを防ぐ。
        capture(null)
        stopBenchmark()
        super.onPause()
    }

    private fun addBenchmark(column: LinearLayout) {
        section(column, "速度の測定")
        column.addView(button("AI 補正の速度を測る（数分かかることがあります。画面を離れるとやめます）") { startBenchmark() })
        column.addView(
            button("速度の結果をコピーする") {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("ふではこび AI 補正の速度", benchmarkResult.text))
            },
        )
        benchmarkResult = TextView(this).apply { setTextIsSelectable(true) }
        column.addView(benchmarkResult)
    }

    /** 決まった例文で測る。入力した内容は使わない。測っている間に打つと、結果が遅く出る。 */
    private fun startBenchmark() {
        if (benchmark != null) return
        // 画面が消えると、画面を離れた扱いになって止まる。測っている間は消さない。
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        benchmarkResult.text = "測っています。終わるまで、文字を打たずにお待ちください。"
        benchmark = CorrectorBenchmark(
            this,
            Handler(Looper.getMainLooper()),
            onLine = { benchmarkResult.append("\n$it") },
            onDone = {
                benchmark = null
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                benchmarkResult.append("\n終わりました。")
            },
        ).also { it.start() }
    }

    private fun stopBenchmark() {
        val running = benchmark ?: return
        running.stop()
        benchmark = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        benchmarkResult.append("\n途中でやめました。")
    }

    /**
     * 登録するキーを受け取る。修飾キーだけの打鍵は待ち、次のキーと合わせて登録する。
     * 戻るキーは、登録せずにやめる。登録できないキーは登録させず、続けて待つ。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // 登録に使ったキーは、離すまでここで止める（繰り返しが試し打ちの欄に入らないように）。
        if (capturedKeyCode != 0 && event.keyCode == capturedKeyCode) {
            if (event.action == KeyEvent.ACTION_UP) capturedKeyCode = 0
            return true
        }
        val shortcut = capturing
        if (shortcut == null || event.action != KeyEvent.ACTION_DOWN || KeyEvent.isModifierKey(event.keyCode)) {
            return super.dispatchKeyEvent(event)
        }
        capturedKeyCode = event.keyCode
        val chord = KeyMapper.chord(event)
        // ほかの役目に使っているキーは登録させない。いつもその役目になるキー（全角／半角キーなど）も含む。
        when {
            event.keyCode == KeyEvent.KEYCODE_BACK -> capture(null)

            (Shortcut.entries - shortcut).none { it.fixedKeyCode == event.keyCode } &&
                chord.canRegister(KeyMapper.isPlainInput(event), takenByOthers(shortcut)) -> {
                store(shortcut, chord)
                capture(null)
            }

            else -> showShortcuts(rejected = true)
        }
        return true
    }

    /** [shortcut] のキーを受け取り始める。null なら、受け取りをやめる。 */
    private fun capture(shortcut: Shortcut?) {
        capturing = shortcut
        Settings.capturingKey = shortcut != null
        showShortcuts()
    }

    private fun stored(shortcut: Shortcut): KeyChord? = when (shortcut) {
        Shortcut.TOGGLE -> settings.toggleKey
        Shortcut.EMOJI -> settings.emojiKey
    }

    private fun store(shortcut: Shortcut, chord: KeyChord?) = when (shortcut) {
        Shortcut.TOGGLE -> settings.toggleKey = chord ?: KeyChord.DEFAULT_TOGGLE
        Shortcut.EMOJI -> settings.emojiKey = chord
    }

    /** [shortcut] のほかの役目に登録している組み合わせ。 */
    private fun takenByOthers(shortcut: Shortcut): List<KeyChord> = (Shortcut.entries - shortcut).mapNotNull(::stored)

    /**
     * [shortcut] を初めの設定に戻す。初めの設定の組み合わせをほかの役目に登録していたら、戻さずに false を返す
     * （同じ組み合わせが 2 つの役目に付くのを防ぐ）。
     */
    private fun reset(shortcut: Shortcut): Boolean {
        val initial = shortcut.initial
        if (initial != null && !initial.canRegister(plainInput = true, takenByOthers(shortcut))) return false
        store(shortcut, initial)
        return true
    }

    /** [rejected] は、押されたキーを登録できなかったとき。[blocked] は、初めの設定に戻せなかった役目。 */
    private fun showShortcuts(rejected: Boolean = false, blocked: Shortcut? = null) {
        for ((shortcut, label) in shortcutLabels) {
            val chord = stored(shortcut)
            label.text = "${shortcut.title}: " + when {
                shortcut == blocked ->
                    "初めの設定に戻せません。その組み合わせを、ほかのキーに登録しています（いまは ${chord?.let(::name)}）"

                shortcut == capturing && rejected ->
                    "そのキーは登録できません（ふつうの入力に使うキーか、ほかに登録したキー）。${shortcut.prompt}（戻るでやめる）"

                shortcut == capturing -> "${shortcut.prompt}（戻るでやめる）"

                chord == null -> "登録なし"

                chord == shortcut.initial -> "${name(chord)}（初めの設定）"

                else -> "登録済み（${name(chord)}）。この組み合わせは、ほかの入力には使えなくなります"
            }
        }
        tryOut.hint = "ここで試し打ち（${name(settings.toggleKey)} で日本語／英数）"
    }

    private fun name(chord: KeyChord): String {
        val modifiers = MODIFIER_NAMES.filter { chord.modifiers and it.first != 0 }.map { it.second }
        return (modifiers + KeyEvent.keyCodeToString(chord.code).removePrefix("KEYCODE_")).joinToString(" + ")
    }

    /** 種別の見出しを [column] に足す。上を空けて、前の種別と分ける。 */
    private fun section(column: LinearLayout, title: String) {
        val density = resources.displayMetrics.density
        // 最初の見出しの上は、画面の余白だけにする。
        val above = if (column.childCount == 0) 0 else (SECTION_GAP_ABOVE_DP * density).toInt()
        column.addView(
            TextView(this).apply {
                text = title
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, SECTION_TEXT_SP)
                setPadding(0, above, 0, (SECTION_GAP_BELOW_DP * density).toInt())
                isAccessibilityHeading = true
            },
        )
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    /** [minMs] から [maxMs] までを [SLIDER_STEP_MS] 刻みで選ぶつまみと、いまの値の表示を [column] に足す。 */
    private fun slider(column: LinearLayout, label: String, minMs: Int, maxMs: Int, value: Int, onChange: (Int) -> Unit) {
        val text = TextView(this)
        fun show(ms: Int) {
            text.text = "$label: $ms ms"
        }
        show(value)
        column.addView(text)
        column.addView(
            SeekBar(this).apply {
                max = (maxMs - minMs) / SLIDER_STEP_MS
                progress = (value - minMs) / SLIDER_STEP_MS
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, step: Int, fromUser: Boolean) {
                        val ms = minMs + step * SLIDER_STEP_MS
                        onChange(ms)
                        show(ms)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            },
        )
    }

    private fun toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = label
        isChecked = value
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }

    /**
     * 設定画面で登録するキーの役目。[fixedKeyCode] は、登録に関わらず、いつもその役目になるキー。
     * [initial] は初めの設定で、null なら登録なし。
     */
    private enum class Shortcut(
        val title: String,
        val prompt: String,
        val resetLabel: String,
        val fixedKeyCode: Int,
        val initial: KeyChord?,
    ) {
        TOGGLE(
            "日本語／英数を切り替えるキー",
            "切り替えに使うキーを押してください",
            "日本語／英数を切り替えるキーを初めの設定（Ctrl+Space）に戻す",
            KeyEvent.KEYCODE_ZENKAKU_HANKAKU,
            KeyChord.DEFAULT_TOGGLE,
        ),
        EMOJI(
            "絵文字の一覧を出すキー",
            "キーボードの絵文字キーを押してください",
            "絵文字の一覧を出すキーの登録を消す",
            KeyEvent.KEYCODE_EMOJI_PICKER,
            null,
        ),
    }

    private companion object {
        const val ABOUT_TITLE = "このアプリについて"
        const val SOURCE_URL = "https://github.com/hirano00o/fudehakobi"
        const val SLIDER_STEP_MS = 50
        const val CORRECTION_UNSUPPORTED =
            "この端末の CPU は AI 補正に必要な命令に対応していないので、AI 補正は使えません。かな漢字変換は使えます。"

        /** 種別の見出しの上下の空き。上を広く取って、見出しを下の項目に寄せる。 */
        const val SECTION_GAP_ABOVE_DP = 24
        const val SECTION_GAP_BELOW_DP = 6
        const val SECTION_TEXT_SP = 18f

        /** 設定画面に出す、修飾キーの名前。 */
        val MODIFIER_NAMES = listOf(
            KeyEvent.META_CTRL_ON to "Ctrl",
            KeyEvent.META_ALT_ON to "Alt",
            KeyEvent.META_SHIFT_ON to "Shift",
            KeyEvent.META_META_ON to "Meta",
            KeyEvent.META_FUNCTION_ON to "Fn",
            KeyEvent.META_SYM_ON to "Sym",
        )
    }
}
