package dev.hirano00o.fudehakobi.core

import dev.hirano00o.fudehakobi.core.UserDictionaryFile.Failure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UserDictionaryFileTest {
    private val text = "よみ\t単語\t名詞\n"

    private fun read(bytes: ByteArray) = UserDictionaryFile.read(bytes.inputStream())

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun assertRejected(expected: Failure, bytes: ByteArray) {
        try {
            read(bytes)
            fail("断られなかった")
        } catch (e: UserDictionaryFile.Rejected) {
            assertEquals(expected, e.failure)
        }
    }

    @Test fun UTF8のテキストを読む() {
        assertEquals(text, read(text.toByteArray()))
        assertEquals("", read(ByteArray(0)))
    }

    @Test fun BOMの付いたUTF16を読む() {
        val little = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val big = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
        // BOM は残る。UserDictionaryText.parse が取り除く。
        assertEquals("\uFEFF$text", read(little))
        assertEquals("\uFEFF$text", read(big))
        assertEquals(1, UserDictionaryText.parse(read(little)).words.size)
    }

    @Test fun 文字コードが合わないファイルは断る() {
        assertRejected(Failure.NOT_TEXT, "よみ\t単語\t名詞\n".toByteArray(charset("Shift_JIS")))
        // UTF-16 で、サロゲートの片方だけ。
        assertRejected(Failure.NOT_TEXT, byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0xD8.toByte()))
    }

    @Test fun zipの中のdictionary_txtを読む() {
        assertEquals(text, read(zip("readme.txt" to "x".toByteArray(), "dictionary.txt" to text.toByteArray())))
        assertEquals(text, read(zip("folder/dictionary.txt" to text.toByteArray())))
    }

    @Test fun dictionary_txtのないzipは断る() {
        assertRejected(Failure.NO_DICTIONARY_IN_ZIP, zip("other.txt" to text.toByteArray()))
        assertRejected(Failure.NO_DICTIONARY_IN_ZIP, zip("dictionary.txt.bak" to text.toByteArray()))
    }

    @Test fun 上限ちょうどは読み上限を超えるファイルは断る() {
        assertEquals(UserDictionaryFile.MAX_BYTES, read(ByteArray(UserDictionaryFile.MAX_BYTES) { 'a'.code.toByte() }).length)
        assertRejected(Failure.TOO_LARGE, ByteArray(UserDictionaryFile.MAX_BYTES + 1) { 'a'.code.toByte() })
    }

    @Test fun 目当てでない項目を展開した量も上限に数える() {
        val big = ByteArray(UserDictionaryFile.MAX_BYTES + 1) { 'a'.code.toByte() }
        assertRejected(Failure.TOO_LARGE, zip("other.txt" to big, "dictionary.txt" to text.toByteArray()))
        // 合わせて上限を超える。
        val half = ByteArray(UserDictionaryFile.MAX_BYTES / 2 + 1) { 'a'.code.toByte() }
        assertRejected(Failure.TOO_LARGE, zip("other.txt" to half, "dictionary.txt" to half))
    }

    @Test fun 項目の多いzipは目当てが後ろにあっても見つからない扱いにする() {
        val fillers = (1..UserDictionaryFile.MAX_ZIP_ENTRIES).map { "$it.txt" to ByteArray(0) }.toTypedArray()
        assertRejected(Failure.NO_DICTIONARY_IN_ZIP, zip(*fillers, "dictionary.txt" to text.toByteArray()))
        assertEquals(text, read(zip(*fillers.drop(1).toTypedArray(), "dictionary.txt" to text.toByteArray())))
    }

    @Test fun 展開すると上限を超えるzipは断る() {
        // 同じ字の並びは小さく縮むので、zip 自体は上限に収まる。
        val packed = zip("dictionary.txt" to ByteArray(UserDictionaryFile.MAX_BYTES + 1) { 'a'.code.toByte() })
        assertTrue(packed.size < UserDictionaryFile.MAX_BYTES)
        assertRejected(Failure.TOO_LARGE, packed)
    }
}
