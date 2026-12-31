package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LeftContextTest {
    private fun gives(expected: String, context: String) = assertEquals(expected, LeftContext.from(context))

    @Test fun 境界になる文字がなければそのまま返す() {
        gives("来月の雑誌", "来月の雑誌")
        gives("", "")
        gives("😀の雑誌", "😀の雑誌")
    }

    @Test fun 最後の制御文字より後だけを残す() {
        gives("来月の雑誌", "見出し\t来月の雑誌")
        gives("雑誌", "前の行\n見出し\r来月の\u007F雑誌")
        gives("", "来月の雑誌\t")
    }

    @Test fun 私用領域の両端と置換文字は境界にしその外は残す() {
        gives("雑誌", "来月の\uE000雑誌")
        gives("雑誌", "来月の\uEE02雑誌")
        gives("雑誌", "来月の\uF8FF雑誌")
        gives("来月の\uF900雑誌", "来月の\uF900雑誌")
        gives("雑誌", "来月の\uFFFD雑誌")
    }

    @Test fun 上限より長ければ入力位置に近い側だけを残す() {
        val tail = "あ".repeat(LeftContext.MAX_LENGTH)
        gives(tail, "い$tail")
        gives(tail, tail)
        // 絵文字が上限の位置をまたぐと、後ろ半分だけが残るので絵文字ごと落とす。
        val shorter = "あ".repeat(LeftContext.MAX_LENGTH - 1)
        gives(shorter, "😀$shorter")
        gives("😀" + shorter.drop(1), "い😀" + shorter.drop(1))
    }

    /** リッチテキストの画像やチップ（U+FFFC）と、行・段落の区切り（U+2028、U+2029）。 */
    @Test fun 埋め込みオブジェクトと行や段落の区切りは境界にする() {
        gives("雑誌", "来月の\uFFFC雑誌")
        gives("雑誌", "来月の\u2028雑誌")
        gives("雑誌", "来月の\u2029雑誌")
    }

    /** アプリはカーソルの前を文字数で切るので、絵文字の後ろ半分だけが先頭に残ることがある。 */
    @Test fun 対になっていないサロゲートは境界にする() {
        gives("の雑誌", "\uDE00の雑誌")
        gives("の雑誌", "来月\uD83Dの雑誌")
        gives("", "来月の雑誌\uD83D")
        gives("雑誌", "\uDE00の😀\uDE00雑誌")
    }
}
