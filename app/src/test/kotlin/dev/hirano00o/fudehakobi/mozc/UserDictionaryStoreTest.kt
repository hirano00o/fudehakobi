package dev.hirano00o.fudehakobi.mozc

import dev.hirano00o.fudehakobi.core.UserWord
import dev.hirano00o.fudehakobi.core.UserWordPos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mozc.android.inputmethod.japanese.protobuf.ProtoUserDictionaryStorage.UserDictionary
import org.mozc.android.inputmethod.japanese.protobuf.ProtoUserDictionaryStorage.UserDictionaryStorage
import java.io.File
import java.io.IOException

class UserDictionaryStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "mozc/user_dictionary.db") }
    private val store by lazy { UserDictionaryStore(file) }

    private fun word(reading: String, word: String, pos: UserWordPos = UserWordPos.NOUN, comment: String = "") =
        UserWord.of(reading, word, pos, comment)!!

    @Test fun ファイルがなければ空() {
        assertEquals(emptyList<UserWord>(), store.load())
    }

    @Test fun 保存したものを読むと元に戻る() {
        val words = listOf(
            word("せいせいえーあい", "生成AI", UserWordPos.PROPER_NOUN, "新語"),
            word("かお", "(^_^)", UserWordPos.EMOTICON),
            word("よろ", "よろしく", UserWordPos.NO_POS),
        )

        store.save(words)

        assertEquals(words, store.load())
    }

    @Test fun 保存は前の内容を置き換えて一時ファイルを残さない() {
        store.save(listOf(word("あ", "亜"), word("い", "井")))
        store.save(listOf(word("う", "宇")))

        assertEquals(listOf(word("う", "宇")), store.load())
        assertEquals(listOf(file.name), file.parentFile!!.list()!!.toList())
    }

    @Test fun Mozcが読む形式で1つの辞書に書く() {
        store.save(listOf(word("あ", "亜", UserWordPos.PERSONAL_NAME, "メモ"), word("い", "井")))

        val storage = UserDictionaryStorage.parseFrom(file.readBytes())
        assertEquals(1, storage.dictionariesCount)
        val entries = storage.getDictionaries(0).entriesList
        assertEquals(listOf("あ", "い"), entries.map { it.key })
        assertEquals(listOf("亜", "井"), entries.map { it.value })
        assertEquals(listOf(UserDictionary.PosType.PERSONAL_NAME, UserDictionary.PosType.NOUN), entries.map { it.pos })
        assertEquals(listOf(true, false), entries.map { it.hasComment() })
        assertEquals("メモ", entries[0].comment)
    }

    @Test fun 壊れたファイルは空として扱わず例外にする() {
        file.parentFile!!.mkdirs()
        // 長さだけがあって、中身が足りない。
        file.writeBytes(byteArrayOf(0x12, 0x7F))

        assertThrows(IOException::class.java) { store.load() }
    }

    @Test fun ファイルにある登録できない語は飛ばし複数の辞書はまとめる() {
        fun entry(key: String, value: String) = UserDictionary.Entry.newBuilder().setKey(key).setValue(value)
        val storage = UserDictionaryStorage.newBuilder()
            .addDictionaries(UserDictionary.newBuilder().addEntries(entry("漢字", "亜")).addEntries(entry("あ", "亜")))
            .addDictionaries(UserDictionary.newBuilder().addEntries(entry("い", "井")))
        file.parentFile!!.mkdirs()
        file.writeBytes(storage.build().toByteArray())

        assertEquals(listOf(word("あ", "亜"), word("い", "井")), store.load())
    }

    @Test fun 品詞の番号はMozcの定義と1対1() {
        assertEquals(UserDictionary.PosType.values().map { it.number }, UserWordPos.entries.map { it.number })
        assertEquals(UserDictionary.PosType.values().map { it.name }, UserWordPos.entries.map { it.name })
    }
}
