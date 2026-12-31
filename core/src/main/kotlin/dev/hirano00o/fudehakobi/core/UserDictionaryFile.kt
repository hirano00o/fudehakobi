package dev.hirano00o.fudehakobi.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/**
 * 取り込む辞書のファイルを、文字列にする。
 *
 * 受け付けるのは、テキスト（UTF-8、または BOM の付いた UTF-16）と、その中に `dictionary.txt` を持つ zip
 * （Gboard の書き出し）。利用者が選んだファイルは信用しない。大きさに上限を置き、文字コードが合わなければ断る。
 */
object UserDictionaryFile {
    /**
     * 読むファイルの大きさの上限。zip では、目当てでない項目も含めて、展開した量の合計の上限でもある。
     * 登録できる語の上限（[UserDictionaryText.MAX_WORDS]）に対して十分に大きい。
     */
    const val MAX_BYTES = 8 * 1024 * 1024

    /** zip の中で見る項目の数の上限。Gboard の書き出しは、項目が 1 つ。 */
    const val MAX_ZIP_ENTRIES = 16

    const val ZIP_ENTRY = "dictionary.txt"

    enum class Failure { TOO_LARGE, NOT_TEXT, NO_DICTIONARY_IN_ZIP }

    private val SKIP_BUFFER_BYTES = 64 * 1024

    class Rejected(val failure: Failure) : IOException(failure.name)

    private val ZIP_MAGIC = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4)
    private val UTF16_LE = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    private val UTF16_BE = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

    /** @throws Rejected 受け付けられないファイル。 @throws IOException 読めなかった。 */
    fun read(input: InputStream): String {
        val bytes = readLimited(input, MAX_BYTES)
        return decode(if (bytes.startsWith(ZIP_MAGIC)) unzip(bytes) else bytes)
    }

    /** [limit] バイトまで読む。超えたら断る。 */
    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        // InputStream.readNBytes は、古い Android にないので使わない。
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(SKIP_BUFFER_BYTES)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return out.toByteArray()
            if (out.size() + read > limit) throw Rejected(Failure.TOO_LARGE)
            out.write(buffer, 0, read)
        }
    }

    private fun unzip(bytes: ByteArray): ByteArray {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            // 目当てでない項目も、次へ進むには展開して読み飛ばすことになる。その量も上限に数える。
            var left = MAX_BYTES
            repeat(MAX_ZIP_ENTRIES) {
                val entry = zip.nextEntry ?: throw Rejected(Failure.NO_DICTIONARY_IN_ZIP)
                // 中身は書き出さないので、名前にフォルダが付いていても害はない。末尾の名前だけを見る。
                if (!entry.isDirectory && entry.name.substringAfterLast('/') == ZIP_ENTRY) return readLimited(zip, left)
                left -= skipLimited(zip, left)
            }
            throw Rejected(Failure.NO_DICTIONARY_IN_ZIP)
        }
    }

    /** いまの項目を終わりまで読み飛ばし、読んだ量を返す。[limit] バイトを超えたら断る。 */
    private fun skipLimited(input: InputStream, limit: Int): Int {
        val buffer = ByteArray(SKIP_BUFFER_BYTES)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return total
            total += read
            if (total > limit) throw Rejected(Failure.TOO_LARGE)
        }
    }

    private fun decode(bytes: ByteArray): String {
        val charset = when {
            bytes.startsWith(UTF16_LE) -> Charsets.UTF_16LE
            bytes.startsWith(UTF16_BE) -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        return try {
            strict(charset).decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            throw Rejected(Failure.NOT_TEXT)
        }
    }

    /** 合わない並びを別の字に置き換えず、失敗にする。置き換えると、壊れた語を登録してしまう。 */
    private fun strict(charset: Charset) = charset.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)

    private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
}
