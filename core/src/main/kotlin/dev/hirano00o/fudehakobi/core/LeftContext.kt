package dev.hirano00o.fudehakobi.core

/**
 * 文章として扱わない文字のうち、最後のものの位置。なければ -1。
 *
 * 制御文字、私用領域（モデルの区切り文字を含む）、置換文字、埋め込みオブジェクト（U+FFFC）、
 * 行と段落の区切り（U+2028、U+2029）、対になっていないサロゲート。
 * 左文脈ではここが文脈の切れ目になり、AI の出力にあれば採用しない。
 */
internal fun String.lastNonTextIndex(): Int = indices.indexOfLast { isNonText(this, it) }

private fun isNonText(text: String, index: Int): Boolean {
    val c = text[index]
    return when {
        c.isHighSurrogate() -> text.getOrNull(index + 1)?.isLowSurrogate() != true
        c.isLowSurrogate() -> text.getOrNull(index - 1)?.isHighSurrogate() != true
        else -> c.isISOControl() || c in '\uE000'..'\uF8FF' || c == '\uFFFD' || c == '\uFFFC' || c == '\u2028' || c == '\u2029'
    }
}

/** 入力位置より前の文章。変換エンジンと AI に文脈として渡す。 */
object LeftContext {
    /** 文脈として使う長さの上限（UTF-16 の単位）。 */
    const val MAX_LENGTH = 40

    /**
     * 入力位置に近い [MAX_LENGTH] 文字のうち、最後の切れ目（[lastNonTextIndex]）より後だけを残す。
     *
     * 推論側は、制御文字や私用領域の文字が入った左文脈を丸ごと捨てる。タブや改行の前は別の欄や行なので、
     * 入力位置に近い側だけを文脈として使う。長さで切ると絵文字の後ろ半分だけが残ることがあり、それも切れ目になる。
     */
    fun from(context: String): String = context.takeLast(MAX_LENGTH).let { it.substring(it.lastNonTextIndex() + 1) }
}
