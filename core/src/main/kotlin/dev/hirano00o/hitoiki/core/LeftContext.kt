package dev.hirano00o.hitoiki.core

/**
 * モデルとのやり取りに混ぜてはいけない文字。
 *
 * 制御文字、私用領域（モデルの区切り文字を含む）、置換文字、埋め込みオブジェクト（U+FFFC）、
 * 行と段落の区切り（U+2028、U+2029）。
 */
internal fun isUnsafeForModel(c: Char) =
    c.isISOControl() || c in '\uE000'..'\uF8FF' || c == '\uFFFD' || c == '\uFFFC' || c == '\u2028' || c == '\u2029'

/** 入力位置より前の文章。変換エンジンと AI に文脈として渡す。 */
object LeftContext {
    /**
     * 最後の境界より後だけを残す。境界は [isUnsafeForModel] の文字と、対になっていないサロゲート。
     *
     * 推論側は、制御文字や私用領域の文字が入った左文脈を丸ごと捨てる。タブや改行の前は別の欄や行なので、
     * 入力位置に近い側だけを文脈として使う。対になっていないサロゲートは、文字数で切ったときに残る。
     */
    fun clean(context: String): String =
        context.substring(context.indices.indexOfLast { isUnsafeForModel(context[it]) || isLoneSurrogate(context, it) } + 1)

    private fun isLoneSurrogate(text: String, index: Int): Boolean {
        val c = text[index]
        return when {
            c.isHighSurrogate() -> text.getOrNull(index + 1)?.isLowSurrogate() != true
            c.isLowSurrogate() -> text.getOrNull(index - 1)?.isHighSurrogate() != true
            else -> false
        }
    }
}
