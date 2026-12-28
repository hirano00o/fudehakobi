package dev.hirano00o.hitoiki.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingMatcherTest {
    private fun ok(r: String, o: String) = assertTrue("$r → $o", ReadingMatcher.matches(r, o))
    private fun ng(r: String, o: String) = assertFalse("$r → $o", ReadingMatcher.matches(r, o))

    @Test fun 読みに沿う変換は通す() {
        ok("せいどがたかい", "精度が高い")
        ok("きょうはいいてんきです", "今日はいい天気です")
        ok("さーばーをさいきどう", "サーバーを再起動")
        ok("ぎっとはぶにpushする", "GitHubにpushする")
        ok("かんじ", "漢字")
    }

    @Test fun 言い換えや脱落や付け足しは落とす() {
        ng("にのります", "に乗りました")
        ng("たかい", "高いです")
        ng("たかい", "")
        ng("", "高い")
        ng("か", "漢字か")
    }

    /** 漢字の読みは見ないので、漢字に隣り合う語の脱落は検出できない。既知の限界。 */
    @Test fun 漢字に隣り合う脱落は検出できない() = ok("きょうはいいてんきです", "今日は天気です")

    @Test fun かなの相互変換() {
        assertEquals("サーバーヲヴ", ReadingMatcher.toKatakana("さーばーをゔ"))
        assertEquals("さーばーをゔ", ReadingMatcher.toHiragana("サーバーヲヴ"))
    }

    @Test fun 左文脈は最後の制御文字や区切り文字より後だけを使う() {
        assertEquals("来月の雑誌", LeftContext.clean("来月の雑誌"))
        assertEquals("来月の雑誌", LeftContext.clean("見出し\t来月の雑誌"))
        assertEquals("雑誌", LeftContext.clean("前の行\n見出し\r来月の\uEE02雑誌"))
        // 私用領域の両端（U+E000、U+F8FF）は境界にし、その外（U+F900）は残す。
        assertEquals("雑誌", LeftContext.clean("来月の\uE000雑誌"))
        assertEquals("雑誌", LeftContext.clean("来月の\uF8FF雑誌"))
        assertEquals("来月の\uF900雑誌", LeftContext.clean("来月の\uF900雑誌"))
        assertEquals("雑誌", LeftContext.clean("来月の\u007F雑誌"))
        assertEquals("雑誌", LeftContext.clean("来月の\uFFFD雑誌"))
        assertEquals("", LeftContext.clean("来月の雑誌\t"))
        assertEquals("", LeftContext.clean(""))
        // 私用領域の外の文字（絵文字のサロゲートなど）は残す。
        assertEquals("😀の雑誌", LeftContext.clean("😀の雑誌"))
    }

    @Test fun 制御文字や異常な長さは落とす() {
        assertFalse(CorrectionValidator.accept("かんじ", "漢字\uEE01"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢\n字"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢".repeat(20)))
        assertTrue(CorrectionValidator.accept("かんじ", "漢字"))
    }
}
