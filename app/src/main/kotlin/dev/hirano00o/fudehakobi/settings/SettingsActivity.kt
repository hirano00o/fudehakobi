package dev.hirano00o.fudehakobi.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import dev.hirano00o.fudehakobi.BuildConfig
import dev.hirano00o.fudehakobi.LearningData
import dev.hirano00o.fudehakobi.R
import dev.hirano00o.fudehakobi.ai.CpuFeatures
import dev.hirano00o.fudehakobi.ai.MODEL_ASSET

class SettingsActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var shortcutKeys: ShortcutKeys

    /** 速度の測定を出す版（debug）でだけ入る。 */
    private var benchmark: BenchmarkSection? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val column = pageColumn()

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
        val tryOut = EditText(this)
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
        shortcutKeys = ShortcutKeys(settings, tryOut).also { it.addTo(column) }

        section(column, "辞書")
        column.addView(button("辞書に語を登録する") { startActivity(Intent(this, UserDictionaryActivity::class.java)) })

        // 速度の測定は開発のためのもの。配る版（release）には出さない。
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            benchmark = BenchmarkSection(this).also { it.addTo(column) }
        }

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
        shortcutKeys.capture(null)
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
        shortcutKeys.capture(null)
        benchmark?.stop()
        super.onPause()
    }

    /** キーの登録の途中なら、押されたキーを登録に回す。 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = shortcutKeys.handle(event) || super.dispatchKeyEvent(event)

    private companion object {
        const val ABOUT_TITLE = "このアプリについて"
        const val SOURCE_URL = "https://github.com/hirano00o/fudehakobi"
        const val CORRECTION_UNSUPPORTED =
            "この端末の CPU は AI 補正に必要な命令に対応していないので、AI 補正は使えません。かな漢字変換は使えます。"
    }
}
