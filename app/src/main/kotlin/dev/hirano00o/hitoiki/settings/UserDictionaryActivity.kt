package dev.hirano00o.hitoiki.settings

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import dev.hirano00o.hitoiki.core.UserWord
import dev.hirano00o.hitoiki.core.UserWordPos
import dev.hirano00o.hitoiki.mozc.MozcEngine
import dev.hirano00o.hitoiki.mozc.UserDictionaryStore
import java.io.IOException

/** 辞書に語を登録する画面。登録した語は、次に入力欄を選んだときから変換に出る。 */
class UserDictionaryActivity : Activity() {
    private lateinit var store: UserDictionaryStore
    private lateinit var listed: ArrayAdapter<String>
    private lateinit var list: ListView
    private lateinit var message: TextView
    private var words: List<UserWord> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "辞書"
        store = UserDictionaryStore(MozcEngine.userDictionaryFile(this))
        val pad = (16 * resources.displayMetrics.density).toInt()

        val reading = EditText(this).apply {
            hint = "読み（ひらがな、英数字、記号）"
            isSingleLine = true
        }
        val word = EditText(this).apply {
            hint = "単語"
            isSingleLine = true
        }
        val pos = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, UserWordPos.entries.map { it.label })
            setSelection(UserWordPos.NOUN.ordinal)
        }
        val register = Button(this).apply {
            text = "登録する"
            setOnClickListener {
                if (register(reading.text.toString(), word.text.toString(), UserWordPos.entries[pos.selectedItemPosition])) {
                    reading.text.clear()
                    word.text.clear()
                }
            }
        }
        message = TextView(this)
        listed = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, ArrayList<String>())
        list = ListView(this).apply {
            adapter = listed
            choiceMode = ListView.CHOICE_MODE_MULTIPLE
        }
        val deleteChosen = Button(this).apply {
            text = "選んだ語を消す"
            setOnClickListener { confirmDeleteChosen() }
        }
        val deleteAll = Button(this).apply {
            text = "登録した語をすべて消す"
            setOnClickListener { confirmDeleteAll() }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            listOf(reading, word, pos, register, message).forEach(::addView)
            addView(TextView(context).apply { text = "登録した語（押して選ぶと、まとめて消せます）" })
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(deleteChosen)
            addView(deleteAll)
        }
        // 余白を付けた枠を挟む。システムのバーを避ける処理が、中身の余白を上書きしないようにする。
        val fill = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        setContentView(LinearLayout(this).apply { addView(column, fill) }.also(::avoidSystemBars))

        try {
            show(store.load())
        } catch (_: IOException) {
            // 読めないまま保存すると、いまある語を失う。
            listOf(register, list, deleteChosen, deleteAll).forEach { it.isEnabled = false }
            message.text = "辞書を読めませんでした。登録と削除はできません。"
        }
    }

    /** 登録できたら true。 */
    private fun register(reading: String, word: String, pos: UserWordPos): Boolean {
        val added = UserWord.of(reading, word, pos)
        if (added == null) {
            message.text = "登録できません。読みには、ひらがな、カタカナ、英数字、記号が使えます。読みと単語は、それぞれ 100 文字ほどまでです。"
            return false
        }
        val merged = UserWord.merge(words, listOf(added))
        if (merged.size == words.size) {
            message.text = "すでに登録されています。"
            return false
        }
        return save(merged, "登録しました。次に入力欄を選んだときから使えます。")
    }

    private fun confirmDeleteChosen() {
        val checked = list.checkedItemPositions
        val chosen = words.indices.filter { checked[it] }.toSet()
        if (chosen.isEmpty()) {
            message.text = "消す語を、一覧から押して選んでください。"
            return
        }
        AlertDialog.Builder(this)
            .setMessage("選んだ ${chosen.size} 個の語を消しますか。")
            .setPositiveButton("消す") { _, _ -> save(words.filterIndexed { index, _ -> index !in chosen }, "消しました。") }
            .setNegativeButton("やめる", null)
            .show()
    }

    private fun confirmDeleteAll() {
        if (words.isEmpty()) {
            message.text = "登録した語はありません。"
            return
        }
        AlertDialog.Builder(this)
            .setMessage("登録した語を ${words.size} 個すべて消しますか。元には戻せません。")
            .setPositiveButton("すべて消す") { _, _ -> save(emptyList(), "すべて消しました。") }
            .setNegativeButton("やめる", null)
            .show()
    }

    private fun save(updated: List<UserWord>, done: String): Boolean = try {
        store.save(updated)
        show(updated)
        message.text = done
        true
    } catch (_: IOException) {
        message.text = "保存できませんでした。"
        false
    }

    private fun show(updated: List<UserWord>) {
        words = updated
        // 並びが変わるので、前の選択を残さない。
        list.clearChoices()
        listed.clear()
        listed.addAll(updated.map(::describe))
    }

    private fun describe(word: UserWord) = "${word.reading} → ${word.word}（${word.pos.label}）"
}
