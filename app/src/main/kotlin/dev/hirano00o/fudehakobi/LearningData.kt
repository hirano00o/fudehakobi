package dev.hirano00o.fudehakobi

import android.content.Context
import dev.hirano00o.fudehakobi.core.FeedbackStore
import dev.hirano00o.fudehakobi.ime.EmojiPanel
import java.io.File

/** アプリがファイルに保存する学習内容（AI 補正の採否、最近使った絵文字）。Mozc の学習は、ここでは扱わない。 */
internal object LearningData {
    private const val FEEDBACK_FILE = "feedback.tsv"

    fun feedback(context: Context) = FeedbackStore(File(context.noBackupFilesDir, FEEDBACK_FILE))

    /** 保存してある学習内容を消す。Mozc の分は、IME でしか消せない。 */
    fun clear(context: Context) {
        feedback(context).clear()
        EmojiPanel.clearRecent(context)
    }
}
