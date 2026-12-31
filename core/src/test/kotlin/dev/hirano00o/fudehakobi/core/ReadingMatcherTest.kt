package dev.hirano00o.fudehakobi.core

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

    @Test fun 制御文字や異常な長さは落とす() {
        assertFalse(CorrectionValidator.accept("かんじ", "漢字\uEE01"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢\n字"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢\u2028字"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢\uFFFC字"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢\uD83D字"))
        assertFalse(CorrectionValidator.accept("かんじ", "漢".repeat(20)))
        assertTrue(CorrectionValidator.accept("かんじ", "漢字"))
    }
}
