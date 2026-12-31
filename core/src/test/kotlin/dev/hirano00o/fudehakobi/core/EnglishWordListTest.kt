package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnglishWordListTest {
    private val list = EnglishWordList(sequenceOf("GitHub", "vim", "iOS", "IOS", "", "MP3", "東京", "a", "New York"))

    @Test fun 小文字のキーの並びで表記を引く() {
        assertEquals("GitHub", list.find("github"))
        assertEquals("vim", list.find("vim"))
        assertNull(list.find("git"))
    }

    @Test fun 小文字にして同じ表記は先のものを使う() {
        assertEquals("iOS", list.find("ios"))
    }

    @Test fun 英字だけでない行と1字の行は読まない() {
        assertEquals(3, list.size)
        assertNull(list.find("mp3"))
        assertNull(list.find("a"))
        assertNull(list.find("new york"))
    }

    @Test fun 小文字でないキーの並びでは引けない() {
        // 大文字を打つと Mozc が英数の入力に切り替わり、打ったとおりの字が出る。表記を差し替えない。
        assertNull(list.find("GitHub"))
    }
}
