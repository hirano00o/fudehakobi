package dev.hirano00o.fudehakobi.core

import java.text.Normalizer

/**
 * 利用者が辞書に登録する語の品詞。番号と名前は、Mozc の定義
 * （`protocol/user_dictionary_storage.proto` の `PosType`）と同じ。名前は、書き出しと取り込みの 3 列目に使う。
 */
enum class UserWordPos(val number: Int, val label: String) {
    NO_POS(0, "品詞なし"),
    NOUN(1, "名詞"),
    ABBREVIATION(2, "短縮よみ"),
    SUGGESTION_ONLY(3, "サジェストのみ"),
    PROPER_NOUN(4, "固有名詞"),
    PERSONAL_NAME(5, "人名"),
    FAMILY_NAME(6, "姓"),
    FIRST_NAME(7, "名"),
    ORGANIZATION_NAME(8, "組織"),
    PLACE_NAME(9, "地名"),
    SA_IRREGULAR_CONJUGATION_NOUN(10, "名詞サ変"),
    ADJECTIVE_VERBAL_NOUN(11, "名詞形動"),
    NUMBER(12, "数"),
    ALPHABET(13, "アルファベット"),
    SYMBOL(14, "記号"),
    EMOTICON(15, "顔文字"),
    ADVERB(16, "副詞"),
    PRENOUN_ADJECTIVAL(17, "連体詞"),
    CONJUNCTION(18, "接続詞"),
    INTERJECTION(19, "感動詞"),
    PREFIX(20, "接頭語"),
    COUNTER_SUFFIX(21, "助数詞"),
    GENERIC_SUFFIX(22, "接尾一般"),
    PERSON_NAME_SUFFIX(23, "接尾人名"),
    PLACE_NAME_SUFFIX(24, "接尾地名"),
    WA_GROUP1_VERB(25, "動詞ワ行五段"),
    KA_GROUP1_VERB(26, "動詞カ行五段"),
    SA_GROUP1_VERB(27, "動詞サ行五段"),
    TA_GROUP1_VERB(28, "動詞タ行五段"),
    NA_GROUP1_VERB(29, "動詞ナ行五段"),
    MA_GROUP1_VERB(30, "動詞マ行五段"),
    RA_GROUP1_VERB(31, "動詞ラ行五段"),
    GA_GROUP1_VERB(32, "動詞ガ行五段"),
    BA_GROUP1_VERB(33, "動詞バ行五段"),
    HA_GROUP1_VERB(34, "動詞ハ行四段"),
    GROUP2_VERB(35, "動詞一段"),
    KURU_GROUP3_VERB(36, "動詞カ変"),
    SURU_GROUP3_VERB(37, "動詞サ変"),
    ZURU_GROUP3_VERB(38, "動詞ザ変"),
    RU_GROUP3_VERB(39, "動詞ラ変"),
    ADJECTIVE(40, "形容詞"),
    SENTENCE_ENDING_PARTICLE(41, "終助詞"),
    PUNCTUATION(42, "句読点"),
    FREE_STANDING_WORD(43, "独立語"),
    SUPPRESSION_WORD(44, "抑制単語"),
    ;

    companion object {
        private val byLabel = entries.associateBy { it.label }

        fun ofLabel(label: String): UserWordPos? = byLabel[label]
    }
}

/**
 * 利用者が辞書に登録する語。[of] で作る。作れたものは、Mozc が読み込みのときに行う検査を通る形になっている。
 */
@ConsistentCopyVisibility
data class UserWord private constructor(
    val reading: String,
    val word: String,
    val pos: UserWordPos,
    val comment: String,
) {
    companion object {
        /** Mozc が 1 つの項目に許す長さ（UTF-8 のバイト数）。 */
        private const val MAX_BYTES = 300
        private val LINE_BREAK_OR_TAB = Regex("[\t\n\r]")

        /**
         * 読みをひらがなと半角の英数記号にそろえて、語を作る。登録できない語（読みか単語が空、長すぎる、
         * 読みにひらがなと英数記号のほかの字がある、タブか改行を含む、文字として壊れている）なら null。
         */
        fun of(reading: String, word: String, pos: UserWordPos = UserWordPos.NOUN, comment: String = ""): UserWord? {
            val normalized = normalizeReading(reading)
            if (normalized.isEmpty() || word.isEmpty()) return null
            if (!normalized.all(::isReadingChar)) return null
            if (listOf(normalized, word, comment).any { !fits(it) }) return null
            return UserWord(normalized, word, pos, comment)
        }

        /** [added] のうち、読み、単語、品詞が同じ語がまだないものだけを、[existing] の後ろに足す。 */
        fun merge(existing: List<UserWord>, added: List<UserWord>): List<UserWord> {
            val seen = existing.mapTo(HashSet()) { Triple(it.reading, it.word, it.pos) }
            return existing + added.filter { seen.add(Triple(it.reading, it.word, it.pos)) }
        }

        private fun fits(s: String) =
            s.toByteArray(Charsets.UTF_8).size <= MAX_BYTES && !LINE_BREAK_OR_TAB.containsMatchIn(s) && !hasLoneSurrogate(s)

        /** 対になっていないサロゲートがあると、UTF-8 にできない。Mozc は UTF-8 として正しくない語を読まない。 */
        private fun hasLoneSurrogate(s: String): Boolean {
            var i = 0
            while (i < s.length) {
                val code = s.codePointAt(i)
                if (code in Char.MIN_SURROGATE.code..Char.MAX_SURROGATE.code) return true
                i += Character.charCount(code)
            }
            return false
        }

        /** 全角の英数記号を半角に、半角カタカナを全角に、カタカナをひらがなにする。 */
        private fun normalizeReading(reading: String): String =
            HALF_AND_FULL_WIDTH_FORMS.replace(reading) { Normalizer.normalize(it.value, Normalizer.Form.NFKC) }
                .map { c -> if (c in 'ァ'..'ヶ') c - KATAKANA_TO_HIRAGANA else c }
                .joinToString("")

        /** 全角の英数記号と半角カタカナのある範囲。ここだけを NFKC にかける（濁点だけの字などを変えないため）。 */
        private val HALF_AND_FULL_WIDTH_FORMS = Regex("[\uFF00-\uFFEF]+")
        private const val KATAKANA_TO_HIRAGANA = 'ァ' - 'ぁ'

        /** Mozc が読みに許す字: 空白を除く ASCII、ひらがな、濁点と半濁点、中黒と長音、句読点、かぎかっこ、波ダッシュ。 */
        private fun isReadingChar(c: Char) =
            c in '!'..'~' || c in 'ぁ'..'ゖ' || c in '゛'..'゜' || c in '・'..'ー' || c in '、'..'。' || c in '「'..'』' || c == '〜'
    }
}

/**
 * 辞書の取り込みと書き出しに使う、タブ区切りの文字列。
 *
 * 書き出しは Google 日本語入力（Mozc）の形式（読み、単語、品詞、コメント）。取り込みは、その形式と、
 * Gboard の単語リストの形式（読み、単語、言語。先頭の行が `# Gboard Dictionary version:1`）を読む。
 *
 * `#` で始まる行はコメントとして飛ばす（Mozc の取り込みと同じ）。そのため、読みが `#` で始まる語は、
 * 書き出せても取り込めない。
 */
object UserDictionaryText {
    /**
     * @property words 読めた語。読み、単語、品詞が同じ語は、最初の 1 つだけ（Mozc も読み込みのときにまとめる）
     * @property skipped 列が足りないか、登録できない語だったので、飛ばした行の数
     * @property posReplaced 品詞が分からなかったので、名詞にした語の数
     * @property tooMany 語が [MAX_WORDS] を超えたので、途中で読むのをやめた。[words] は途中までの分
     */
    data class Imported(val words: List<UserWord>, val skipped: Int, val posReplaced: Int, val tooMany: Boolean = false)

    /** 辞書に持てる語の数の上限。一覧をそのまま画面に出すので、多すぎる登録と取り込みを断る。 */
    const val MAX_WORDS = 50_000

    private const val GBOARD_HEADER = "# gboard dictionary version:1"
    private const val BOM = '\uFEFF'

    fun parse(text: String): Imported {
        val lines = text.trimStart(BOM).lineSequence().map { it.trimEnd('\r') }.filter { it.isNotEmpty() }.toList()
        val gboard = lines.firstOrNull()?.lowercase()?.startsWith(GBOARD_HEADER) == true
        // 読み、単語、品詞が同じ語は、最初の 1 つだけを残す。
        val words = LinkedHashMap<Triple<String, String, UserWordPos>, UserWord>()
        var skipped = 0
        var posReplaced = 0
        for (line in lines) {
            if (line.startsWith("#")) continue
            val columns = line.split('\t')
            if (columns.size < 3) {
                skipped++
                continue
            }
            // 「人名:ja」のように、品詞に言語が付いていることがある。
            val pos = if (gboard) UserWordPos.NO_POS else UserWordPos.ofLabel(columns[2].substringBefore(':'))
            val word = UserWord.of(columns[0], columns[1], pos ?: UserWordPos.NOUN, columns.getOrElse(3) { "" })
            if (word == null) {
                skipped++
                continue
            }
            if (pos == null) posReplaced++
            words.putIfAbsent(Triple(word.reading, word.word, word.pos), word)
            // 大きなファイルの全部を語にしない。上限を超えた時点でやめる。
            if (words.size > MAX_WORDS) return Imported(words.values.take(MAX_WORDS), skipped, posReplaced, tooMany = true)
        }
        return Imported(words.values.toList(), skipped, posReplaced)
    }

    fun format(words: List<UserWord>): String =
        words.joinToString("") { "${it.reading}\t${it.word}\t${it.pos.label}\t${it.comment}\n" }
}
