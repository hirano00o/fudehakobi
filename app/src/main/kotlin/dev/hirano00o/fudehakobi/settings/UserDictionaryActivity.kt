package dev.hirano00o.fudehakobi.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import dev.hirano00o.fudehakobi.core.UserDictionaryFile
import dev.hirano00o.fudehakobi.core.UserDictionaryText
import dev.hirano00o.fudehakobi.core.UserWord
import dev.hirano00o.fudehakobi.core.UserWordPos
import dev.hirano00o.fudehakobi.mozc.MozcEngine
import dev.hirano00o.fudehakobi.mozc.UserDictionaryStore
import java.io.IOException
import java.util.concurrent.Executors

/** 辞書に語を登録する画面。登録した語は、次に入力欄を選んだときから変換に出る。 */
class UserDictionaryActivity : Activity() {
    private lateinit var store: UserDictionaryStore
    private lateinit var listed: ArrayAdapter<String>
    private lateinit var list: ListView
    private lateinit var message: TextView
    private var words: List<UserWord> = emptyList()

    /** 選んだファイルの読み書きは、画面を止めないように別のスレッドで行う。辞書の保存は、小さいので画面のスレッドで行う。 */
    private val io = Executors.newSingleThreadExecutor()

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
        val import = Button(this).apply {
            text = "ファイルから取り込む"
            // 種類を絞らない。zip（Gboard の書き出し）も、拡張子のないテキストも選べるようにする。
            setOnClickListener { pick(Intent.ACTION_OPEN_DOCUMENT, "*/*", REQUEST_IMPORT) }
        }
        val export = Button(this).apply {
            text = "ファイルに書き出す"
            setOnClickListener {
                if (words.isEmpty()) message.text = "登録した語はありません。" else pick(Intent.ACTION_CREATE_DOCUMENT, "text/plain", REQUEST_EXPORT)
            }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            listOf(reading, word, pos, register, message).forEach(::addView)
            addView(TextView(context).apply { text = "登録した語（押して選ぶと、まとめて消せます）" })
            addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            listOf(deleteChosen, deleteAll, import, export).forEach(::addView)
        }
        // 余白を付けた枠を挟む。システムのバーを避ける処理が、中身の余白を上書きしないようにする。
        val fill = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        setContentView(LinearLayout(this).apply { addView(column, fill) }.also(::avoidSystemBars))

        try {
            show(store.load())
        } catch (_: IOException) {
            // 読めないまま保存すると、いまある語を失う。
            listOf(register, list, deleteChosen, deleteAll, import, export).forEach { it.isEnabled = false }
            message.text = "辞書を読めませんでした。登録、削除、取り込み、書き出しはできません。"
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
        if (merged.size > UserDictionaryText.MAX_WORDS) {
            message.text = TOO_MANY
            return false
        }
        return save(merged, "登録しました。次に入力欄を選んだときから使えます。")
    }

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    /** ファイルを選ぶ画面を開く。権限は要らない（選んだファイルだけを読み書きできる）。 */
    private fun pick(action: String, type: String, request: Int) {
        val intent = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType(type)
        if (request == REQUEST_EXPORT) intent.putExtra(Intent.EXTRA_TITLE, EXPORT_NAME)
        @Suppress("DEPRECATION") // Activity だけで作っているので、結果は onActivityResult で受ける。
        startActivityForResult(intent, request)
    }

    @Deprecated("Activity だけで作っているので、結果はここで受ける。")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQUEST_IMPORT -> import(uri)
            REQUEST_EXPORT -> export(uri)
        }
    }

    private fun import(uri: Uri) {
        message.text = "取り込んでいます。"
        inBackground(
            work = {
                val input = contentResolver.openInputStream(uri) ?: throw IOException("開けない")
                UserDictionaryText.parse(input.use(UserDictionaryFile::read))
            },
            failed = { e ->
                message.text = when ((e as? UserDictionaryFile.Rejected)?.failure) {
                    UserDictionaryFile.Failure.TOO_LARGE -> "ファイルが大きすぎます。"
                    UserDictionaryFile.Failure.NOT_TEXT -> "読めない形式です。UTF-8 か UTF-16 のテキスト、または Gboard の zip を選んでください。"
                    UserDictionaryFile.Failure.NO_DICTIONARY_IN_ZIP -> "zip の中に dictionary.txt がありません。"
                    null -> "ファイルを読めませんでした。"
                }
            },
        ) { imported ->
            val merged = UserWord.merge(words, imported.words)
            val added = merged.size - words.size
            val notes = listOfNotNull(
                "すでにある ${imported.words.size - added} 個は足していません".takeIf { added < imported.words.size },
                "読めない ${imported.skipped} 行を飛ばしました".takeIf { imported.skipped > 0 },
                "品詞が分からない ${imported.posReplaced} 個は名詞にしました".takeIf { imported.posReplaced > 0 },
            ).joinToString("") { "$it。" }
            when {
                imported.tooMany || merged.size > UserDictionaryText.MAX_WORDS -> message.text = TOO_MANY
                added == 0 -> message.text = "取り込める語がありませんでした。$notes"
                else -> save(merged, "$added 個を取り込みました。$notes")
            }
        }
    }

    private fun export(uri: Uri) {
        val text = UserDictionaryText.format(words)
        inBackground(
            work = {
                // "wt" で、すでにあるファイルの残りを切り捨てる。
                val output = contentResolver.openOutputStream(uri, "wt") ?: throw IOException("開けない")
                output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            },
            failed = { message.text = "書き出せませんでした。" },
        ) { message.text = "書き出しました。" }
    }

    /** [work] を別のスレッドで行い、結果を画面のスレッドで受ける。画面を閉じた後の結果は捨てる。 */
    private fun <T> inBackground(work: () -> T, failed: (Exception) -> Unit, done: (T) -> Unit) {
        io.execute {
            // 選んだファイルを開けないときは、IOException のほかに SecurityException などもありうる。
            val result = try {
                Result.success(work())
            } catch (e: Exception) {
                Result.failure(e)
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result.fold(done) { failed(it as Exception) }
            }
        }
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

    private companion object {
        const val REQUEST_IMPORT = 1
        const val REQUEST_EXPORT = 2
        const val EXPORT_NAME = "dictionary.txt"
        const val TOO_MANY = "登録できる語は ${UserDictionaryText.MAX_WORDS} 個までです。"
    }
}
