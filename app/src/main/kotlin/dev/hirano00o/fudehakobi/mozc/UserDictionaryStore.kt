package dev.hirano00o.fudehakobi.mozc

import dev.hirano00o.fudehakobi.core.UserWord
import dev.hirano00o.fudehakobi.core.UserWordPos
import org.mozc.android.inputmethod.japanese.protobuf.ProtoUserDictionaryStorage.UserDictionary
import org.mozc.android.inputmethod.japanese.protobuf.ProtoUserDictionaryStorage.UserDictionaryStorage
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 利用者が登録した語。Mozc のユーザー辞書のファイル（`UserDictionaryStorage` を直列化したもの）に置く。
 * Mozc は、起動のときと [MozcEngine.reloadUserDictionaryIfChanged] のときに、このファイルを読む。
 */
class UserDictionaryStore(private val file: File) {
    /**
     * 登録してある語。ファイルがなければ空。Mozc が読まない語（検査を通らないもの）は返さない。
     *
     * @throws IOException 読めないか、中身が壊れている
     */
    fun load(): List<UserWord> {
        if (!file.exists()) return emptyList()
        return UserDictionaryStorage.parseFrom(file.readBytes()).dictionariesList.flatMap { it.entriesList }
            .mapNotNull { entry ->
                val pos = UserWordPos.entries.first { it.number == entry.pos.number }
                UserWord.of(entry.key, entry.value, pos, entry.comment)
            }
    }

    /** @throws IOException 書けない */
    fun save(words: List<UserWord>) {
        val dictionary = UserDictionary.newBuilder().setName(DICTIONARY_NAME)
        for (word in words) {
            val entry = UserDictionary.Entry.newBuilder().setKey(word.reading).setValue(word.word)
                .setPos(UserDictionary.PosType.forNumber(word.pos.number))
            if (word.comment.isNotEmpty()) entry.comment = word.comment
            dictionary.addEntries(entry)
        }
        val bytes = UserDictionaryStorage.newBuilder().addDictionaries(dictionary).build().toByteArray()
        file.parentFile?.mkdirs()
        // 書いている途中のファイルを Mozc に読ませないように、別の名前で書いてから置き換える。
        val temp = File(file.path + ".tmp")
        try {
            FileOutputStream(temp).use {
                it.write(bytes)
                it.fd.sync()
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            temp.delete()
        }
    }

    private companion object {
        /** Mozc の辞書ツールなどが見分けに使う名前。変換には使われない。 */
        const val DICTIONARY_NAME = "user"
    }
}
