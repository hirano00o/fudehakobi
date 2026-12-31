package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FeedbackStoreTest {
    private val file = File.createTempFile("feedback", ".tsv").also { it.delete(); it.deleteOnExit() }
    private fun key(ai: String, reading: String = "よみ") = FeedbackStore.Key(reading, "読み", ai)

    @Test fun 保存して読み直せる() {
        FeedbackStore(file).apply { accept(key("黄泉")); accept(key("黄泉")); reject(key("詠み")) }
        val s = FeedbackStore(file)
        assertEquals("黄泉", s.preferred("よみ", "読み"))
        assertEquals(1, s.counts(key("詠み")).rejected)
    }

    @Test fun 壊れた行は読み飛ばす() {
        file.writeText("壊れた行\nよみ\t読み\t黄泉\tx\t0\t0\nよみ\t読み\t黄泉\t2\t0\t5\n")
        assertEquals(2, FeedbackStore(file).counts(key("黄泉")).accepted)
    }

    @Test fun 却下が上回ったときだけ止める() {
        val s = FeedbackStore(null)
        s.reject(key("黄泉")); assertFalse(s.isBlocked(key("黄泉")))
        s.reject(key("黄泉")); assertTrue(s.isBlocked(key("黄泉")))
        s.accept(key("黄泉")); s.accept(key("黄泉")); assertFalse(s.isBlocked(key("黄泉")))
        assertNull(s.preferred("よみ", "読み"))
    }

    @Test fun 上限を超えたら古いものから消す() {
        var t = 0L
        val s = FeedbackStore(null, capacity = 2) { ++t }
        listOf("あ", "い", "う").forEach { s.accept(key("x", it)) }
        assertEquals(0, s.counts(key("x", "あ")).accepted)
        assertEquals(1, s.counts(key("x", "う")).accepted)
    }

    @Test fun 消去できる() {
        FeedbackStore(file).apply { accept(key("黄泉")); clear() }
        assertEquals(0, FeedbackStore(file).counts(key("黄泉")).accepted)
    }
}
