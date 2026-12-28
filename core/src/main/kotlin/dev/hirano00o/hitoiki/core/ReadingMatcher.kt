package dev.hirano00o.hitoiki.core

/**
 * AI の出力が、打った読みと矛盾しないかを調べる。
 *
 * 出力に含まれるかなと長音・句読点は、読みの中に同じ順序でそのまま現れなければならない。
 * 漢字・英数字・その他の記号は、読みの 1 文字以上に対応するものとみなす。
 * 漢字の読みが正しいかまでは判定しない。言い換え・脱落・付け足しを落とすための検査である。
 */
object ReadingMatcher {
    private const val LITERALS = "ー、。・！？「」"

    fun matches(reading: String, output: String): Boolean {
        val r = toHiragana(reading)
        val o = toHiragana(output)
        if (r.isEmpty() || o.isEmpty()) return false
        // reachable[i]: 出力をここまで読んだとき、読みの i 文字目まで消費できるか
        var reachable = BooleanArray(r.length + 1).also { it[0] = true }
        var i = 0
        while (i < o.length) {
            val next = BooleanArray(r.length + 1)
            if (isLiteral(o[i])) {
                for (p in r.indices) if (reachable[p] && r[p] == o[i]) next[p + 1] = true
                i++
            } else {
                while (i < o.length && !isLiteral(o[i])) i++
                var seen = false
                for (p in r.indices) {
                    seen = seen || reachable[p]
                    if (seen) next[p + 1] = true
                }
            }
            reachable = next
        }
        return reachable[r.length]
    }

    fun toHiragana(s: String): String = buildString(s.length) {
        for (c in s) append(if (c in 'ァ'..'ヶ') c - 0x60 else c)
    }

    fun toKatakana(s: String): String = buildString(s.length) {
        for (c in s) append(if (c in 'ぁ'..'ゖ') c + 0x60 else c)
    }

    private fun isLiteral(c: Char) = c in 'ぁ'..'ゖ' || c in LITERALS
}

/** モデルとのやり取りに混ぜてはいけない文字。制御文字、私用領域（モデルの区切り文字を含む）、置換文字。 */
private fun isUnsafeForModel(c: Char) = c.isISOControl() || c in '\uE000'..'\uF8FF' || c == '\uFFFD'

/** AI 出力を画面に出してよいか。 */
object CorrectionValidator {
    fun accept(reading: String, output: String): Boolean =
        output.isNotBlank() &&
            output.length <= reading.length + 8 &&
            output.none(::isUnsafeForModel) &&
            ReadingMatcher.matches(reading, output)
}

/** AI に渡す左文脈。 */
object LeftContext {
    /**
     * 最後の制御文字や区切り文字より後だけを残す。
     *
     * 推論側は、これらの文字が入った左文脈を丸ごと捨てる。タブや改行の前は別の欄や行なので、
     * 入力位置に近い側だけを文脈として使う。
     */
    fun clean(context: String): String = context.substring(context.indexOfLast(::isUnsafeForModel) + 1)
}
