package dev.hirano00o.fudehakobi.core

import java.io.File
import java.io.IOException

/**
 * AI 補正の採否。キーは「読み・Mozc の変換結果・AI の補正結果」の組。
 *
 * 平文の TSV でアプリ専用領域に置く。入力内容そのものなので、バックアップ対象から外すこと。
 */
class FeedbackStore(
    private val file: File?,
    private val capacity: Int = 2000,
    private val now: () -> Long = System::currentTimeMillis,
) {
    data class Key(val reading: String, val mozcText: String, val aiText: String)
    data class Counts(var accepted: Int = 0, var rejected: Int = 0, var updatedAt: Long = 0)

    private val entries = HashMap<Key, Counts>()

    init {
        load()
    }

    fun counts(key: Key): Counts = entries[key]?.copy() ?: Counts()

    fun accept(key: Key) = update(key) { it.accepted++ }

    fun reject(key: Key) = update(key) { it.rejected++ }

    /** 直前の採用を取り消す。却下としては数えない。 */
    fun undoAccept(key: Key) = update(key) { if (it.accepted > 0) it.accepted-- }

    /** 2 回以上却下され、却下が採用を上回る補正は出さない。 */
    fun isBlocked(key: Key): Boolean =
        entries[key]?.let { it.rejected >= MIN_EVIDENCE && it.rejected > it.accepted } ?: false

    /** 2 回以上採用され、却下より多い補正があれば、推論を待たずに使う。 */
    fun preferred(reading: String, mozcText: String): String? =
        entries.entries
            .filter { (k, c) ->
                k.reading == reading && k.mozcText == mozcText &&
                    c.accepted >= MIN_EVIDENCE && c.accepted > c.rejected
            }
            .maxWithOrNull(compareBy({ it.value.accepted - it.value.rejected }, { it.value.updatedAt }))
            ?.key?.aiText

    fun clear() {
        entries.clear()
        save()
    }

    private fun update(key: Key, change: (Counts) -> Unit) {
        val c = entries.getOrPut(key) { Counts() }
        change(c)
        c.updatedAt = now()
        if (c.accepted == 0 && c.rejected == 0) entries.remove(key)
        if (entries.size > capacity) {
            entries.entries.sortedBy { it.value.updatedAt }.take(entries.size - capacity)
                .map { it.key }.forEach(entries::remove)
        }
        save()
    }

    private fun load() {
        val f = file ?: return
        if (!f.exists()) return
        f.forEachLine { line ->
            val p = line.split('\t')
            if (p.size != 6) return@forEachLine
            val accepted = p[3].toIntOrNull() ?: return@forEachLine
            val rejected = p[4].toIntOrNull() ?: return@forEachLine
            val at = p[5].toLongOrNull() ?: return@forEachLine
            entries[Key(p[0], p[1], p[2])] = Counts(accepted, rejected, at)
        }
    }

    private fun save() {
        val f = file ?: return
        val tmp = File(f.path + ".tmp")
        try {
            tmp.bufferedWriter().use { w ->
                for ((k, c) in entries) {
                    if (listOf(k.reading, k.mozcText, k.aiText).any { s -> s.any { it == '\t' || it == '\n' || it == '\r' } }) continue
                    w.write("${k.reading}\t${k.mozcText}\t${k.aiText}\t${c.accepted}\t${c.rejected}\t${c.updatedAt}\n")
                }
            }
            if (!tmp.renameTo(f)) throw IOException("rename failed: $f")
        } catch (_: IOException) {
            // 学習が保存できなくても入力は続けられるようにする。
            tmp.delete()
        }
    }

    private companion object {
        const val MIN_EVIDENCE = 2
    }
}
