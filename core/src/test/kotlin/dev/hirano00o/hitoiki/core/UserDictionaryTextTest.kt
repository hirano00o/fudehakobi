package dev.hirano00o.hitoiki.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserDictionaryTextTest {
    private fun word(reading: String, word: String, pos: UserWordPos = UserWordPos.NOUN, comment: String = "") =
        UserWord.of(reading, word, pos, comment)!!

    @Test fun Google日本語入力の形式を読む() {
        val text = "そうそうのふりーれん\t葬送のフリーレン\t固有名詞\t漫画\nきょう\t今日\t名詞\n"

        val result = UserDictionaryText.parse(text)

        assertEquals(
            listOf(
                word("そうそうのふりーれん", "葬送のフリーレン", UserWordPos.PROPER_NOUN, "漫画"),
                word("きょう", "今日"),
            ),
            result.words,
        )
        assertEquals(0, result.skipped)
        assertEquals(0, result.posReplaced)
    }

    @Test fun 空行とシャープの行と先頭のBOMと行末のCRを飛ばす() {
        val text = "\uFEFF# コメント\r\n\r\nあ\t亜\t名詞\r\n"

        assertEquals(listOf(word("あ", "亜")), UserDictionaryText.parse(text).words)
    }

    @Test fun 列が足りない行と登録できない語は数えて飛ばす() {
        val text = listOf(
            "あ\t亜",
            "\t亜\t名詞",
            "あ\t\t名詞",
            "漢字\t漢字\t名詞",
            "あ\t亜\t名詞",
        ).joinToString("\n")

        val result = UserDictionaryText.parse(text)

        assertEquals(listOf(word("あ", "亜")), result.words)
        assertEquals(4, result.skipped)
    }

    @Test fun 知らない品詞は名詞にして数える() {
        val result = UserDictionaryText.parse("あ\t亜\tなぞの品詞\nい\t井\t\n")

        assertEquals(listOf(word("あ", "亜"), word("い", "井")), result.words)
        assertEquals(2, result.posReplaced)
    }

    @Test fun 品詞に付いた言語の指定は無視する() {
        val result = UserDictionaryText.parse("あ\t亜\t人名:ja\n")

        assertEquals(listOf(word("あ", "亜", UserWordPos.PERSONAL_NAME)), result.words)
        assertEquals(0, result.posReplaced)
    }

    @Test fun Gboardの形式では3列目を言語として読み品詞なしにする() {
        val text = "# Gboard Dictionary version:1\n\nよろ\tよろしくお願いします\tja-JP\nbtw\tby the way\t\n"

        val result = UserDictionaryText.parse(text)

        assertEquals(
            listOf(
                word("よろ", "よろしくお願いします", UserWordPos.NO_POS),
                word("btw", "by the way", UserWordPos.NO_POS),
            ),
            result.words,
        )
        assertEquals(0, result.posReplaced)
    }

    @Test fun 書き出したものを読むと元に戻る() {
        val words = listOf(
            word("そうそうのふりーれん", "葬送のフリーレン", UserWordPos.PROPER_NOUN, "漫画"),
            word("かお", "(^_^)", UserWordPos.EMOTICON),
            word("よろ", "よろしく", UserWordPos.NO_POS),
        )

        val text = UserDictionaryText.format(words)

        assertEquals("そうそうのふりーれん\t葬送のフリーレン\t固有名詞\t漫画\nかお\t(^_^)\t顔文字\t\nよろ\tよろしく\t品詞なし\t\n", text)
        assertEquals(words, UserDictionaryText.parse(text).words)
    }

    @Test fun 読みはひらがなと半角の英数記号にそろえる() {
        assertEquals("ふりーれん", word("フリーレン", "x").reading)
        assertEquals("abc1", word("ａｂｃ１", "x").reading)
        assertEquals("がぎ", word("ｶﾞｷﾞ", "x").reading)
        assertEquals("ゔ", word("ヴ", "x").reading)
        assertEquals("か゛", word("カ゛", "x").reading)
        assertEquals("「あ」、〜。", word("「あ」、〜。", "x").reading)
    }

    @Test fun 登録できない語は作れない() {
        assertNull(UserWord.of("", "亜"))
        assertNull(UserWord.of("あ", ""))
        assertNull(UserWord.of("漢字", "亜"))
        assertNull(UserWord.of("あ い", "亜"))
        assertNull(UserWord.of("あ", "亜\t井"))
        assertNull(UserWord.of("あ", "亜", comment = "1 行目\n2 行目"))
        assertNull(UserWord.of("あ".repeat(101), "亜"))
        assertNull(UserWord.of("あ", "亜\uD83D"))
        assertNull(UserWord.of("あ", "亜", comment = "\uDE00"))
        assertNull(UserWord.of("あ", "亜".repeat(101)))
    }

    @Test fun 絵文字のような対になったサロゲートは登録できる() {
        assertEquals("\uD83D\uDE00", UserWord.of("えがお", "\uD83D\uDE00")?.word)
    }

    @Test fun 読みと単語と品詞が同じ行は最初の1つだけ読む() {
        val result = UserDictionaryText.parse("あ\t亜\t名詞\t1 つ目\nあ\t亜\t名詞\t2 つ目\nあ\t亜\t人名\n")

        assertEquals(listOf(word("あ", "亜", comment = "1 つ目"), word("あ", "亜", UserWordPos.PERSONAL_NAME)), result.words)
        assertEquals(0, result.skipped)
    }

    @Test fun シャープで始まる読みの語は書き出せても取り込めない() {
        val text = UserDictionaryText.format(listOf(word("#tag", "タグ")))

        assertEquals(emptyList<UserWord>(), UserDictionaryText.parse(text).words)
    }

    @Test fun 長さはUTF8の300バイトまで() {
        assertEquals("あ".repeat(100), UserWord.of("あ".repeat(100), "亜")?.reading)
        assertEquals("亜".repeat(100), UserWord.of("あ", "亜".repeat(100))?.word)
    }

    @Test fun 読みと単語と品詞が同じ語は足さない() {
        val existing = listOf(word("あ", "亜"), word("い", "井"))
        val added = listOf(
            word("あ", "亜", comment = "コメントだけ違う"),
            word("あ", "亜", UserWordPos.PERSONAL_NAME),
            word("う", "宇"),
            word("う", "宇"),
        )

        assertEquals(
            existing + listOf(word("あ", "亜", UserWordPos.PERSONAL_NAME), word("う", "宇")),
            UserWord.merge(existing, added),
        )
    }

    @Test fun 品詞の番号と名前はMozcの定義と同じ() {
        assertEquals((0..44).toList(), UserWordPos.entries.map { it.number })
        assertEquals(UserWordPos.entries.size, UserWordPos.entries.map { it.label }.toSet().size)
        assertEquals(UserWordPos.NOUN, UserWordPos.ofLabel("名詞"))
        assertEquals(UserWordPos.SUPPRESSION_WORD, UserWordPos.ofLabel("抑制単語"))
        assertNull(UserWordPos.ofLabel("なぞの品詞"))
    }

    @Test fun 語が上限を超えたら途中でやめる() {
        fun lines(count: Int) = (1..count).joinToString("") { "a$it\t語\t名詞\n" }

        val full = UserDictionaryText.parse(lines(UserDictionaryText.MAX_WORDS))
        assertEquals(UserDictionaryText.MAX_WORDS, full.words.size)
        assertEquals(false, full.tooMany)

        val over = UserDictionaryText.parse(lines(UserDictionaryText.MAX_WORDS + 2) + "列が足りない\n")
        assertEquals(UserDictionaryText.MAX_WORDS, over.words.size)
        assertEquals(true, over.tooMany)
        // 途中でやめたので、後ろの行は数えていない。
        assertEquals(0, over.skipped)
    }

    @Test fun 同じ語の繰り返しは上限に数えない() {
        val text = "あ\t亜\t名詞\n".repeat(UserDictionaryText.MAX_WORDS + 1)

        val result = UserDictionaryText.parse(text)

        assertEquals(1, result.words.size)
        assertEquals(false, result.tooMany)
    }
}
