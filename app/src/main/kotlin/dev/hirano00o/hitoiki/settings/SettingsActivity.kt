package dev.hirano00o.hitoiki.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var settings: Settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        column.addView(
            button("1. ひといきを有効にする") {
                startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
            },
        )
        column.addView(
            button("2. ひといきに切り替える") {
                getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            },
        )
        column.addView(EditText(this).apply { hint = "ここで試し打ち（Ctrl+Space で日本語／英数）" })

        column.addView(toggle("ライブ変換", settings.liveConversion) { settings.liveConversion = it })
        val delay = TextView(this)
        fun showDelay() {
            delay.text = "変換までの待ち時間: ${settings.liveDelayMs} ms"
        }
        showDelay()
        column.addView(delay)
        column.addView(
            SeekBar(this).apply {
                max = 20
                progress = settings.liveDelayMs / 50
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                        settings.liveDelayMs = value * 50
                        showDelay()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
            },
        )
        column.addView(toggle("AI 補正", settings.correction) { settings.correction = it })
        column.addView(toggle("学習（変換履歴と AI 補正の採否）", settings.learning) { settings.learning = it })
        column.addView(toggle("未入力時の Space を全角にする", settings.fullWidthSpace) { settings.fullWidthSpace = it })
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
        column.addView(TextView(this).apply { text = "設定は、次に入力欄を選んだときから反映されます。" })

        setContentView(
            ScrollView(this).apply {
                addView(column)
                setOnApplyWindowInsetsListener { v: View, insets: WindowInsets ->
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                    insets
                }
            },
        )
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    private fun toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = label
        isChecked = value
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }
}
