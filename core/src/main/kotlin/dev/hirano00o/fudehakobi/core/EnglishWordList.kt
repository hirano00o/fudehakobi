package dev.hirano00o.fudehakobi.core

/**
 * 英字の表記の一覧（`scripts/make_english_words.py` が作る。1 行に 1 つ）。打ったキーの並びとは、
 * 大文字と小文字を区別せずに照らす。
 */
class EnglishWordList(lines: Sequence<String>) : EnglishWords {
    // 英字だけの行のほかは読まない。小文字にして同じになる表記は、先のものを使う。
    private val words: Map<String, String> = HashMap<String, String>().apply {
        lines.filter { WORD.matches(it) }.forEach { putIfAbsent(it.lowercase(), it) }
    }

    val size: Int get() = words.size

    override fun find(typed: String): String? = words[typed]

    private companion object {
        val WORD = Regex("[A-Za-z]{2,}")
    }
}
