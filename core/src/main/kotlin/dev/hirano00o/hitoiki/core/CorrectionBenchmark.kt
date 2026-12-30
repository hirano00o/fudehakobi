package dev.hirano00o.hitoiki.core

/**
 * AI 補正の速度を、決まった例文で測る。利用者が入力した内容は使わない。
 * 例文は native/ai/bench.cc と同じ。
 */
object CorrectionBenchmark {
    data class Case(val katakanaReading: String, val leftContext: String)

    /** [caseP50Ms] は [CASES] の順。[failures] は、[runs] 回のうち変換できなかった回数。 */
    data class Result(
        val threads: Int,
        val loadMs: Long,
        val caseP50Ms: List<Long>,
        val p50Ms: Long,
        val p95Ms: Long,
        val maxMs: Long,
        val failures: Int,
        val runs: Int,
    )

    val CASES = listOf(
        Case("セイドガタカイ", ""),
        Case("ニノリマス", "駅前からバス"),
        Case("ニノリマス", "この記事は来月の雑誌"),
        Case("キョウハイイテンキデス", ""),
        Case("ジドウデヘンカンスルノデウチツヅケラレマス", "キーボードから手を離さずに、"),
    )

    /** 1 回目は遅いので、数えずに捨てる。 */
    private val WARM_UP = Case("アタタメ", "")

    /**
     * [CASES] をそれぞれ [repeat] 回変換して、かかった時間をまとめる。
     * [convert] は、変換できなければ null を返す。[stopped] が true になったら、途中でやめて null を返す。
     */
    fun measure(
        threads: Int,
        loadMs: Long,
        repeat: Int,
        nanoTime: () -> Long,
        stopped: () -> Boolean,
        convert: (Case) -> String?,
    ): Result? {
        convert(WARM_UP)
        val all = mutableListOf<Long>()
        var failures = 0
        val caseP50Ms = CASES.map { case ->
            val times = List(repeat) {
                if (stopped()) return null
                val start = nanoTime()
                if (convert(case) == null) failures++
                (nanoTime() - start) / 1_000_000
            }.sorted()
            all += times
            percentile(times, 50)
        }
        if (stopped()) return null
        all.sort()
        return Result(threads, loadMs, caseP50Ms, percentile(all, 50), percentile(all, 95), all.last(), failures, all.size)
    }

    /** 画面に出す 2 行。 */
    fun format(result: Result): String {
        val cases = CASES.zip(result.caseP50Ms).joinToString("、") { (case, ms) ->
            val context = if (case.leftContext.isEmpty()) "" else "＋文脈 ${case.leftContext.length}"
            "読み ${case.katakanaReading.length} 文字$context: $ms ms"
        }
        return "${result.threads} スレッド: p50 ${result.p50Ms} ms / p95 ${result.p95Ms} ms / 最大 ${result.maxMs} ms、" +
            "失敗 ${result.failures}/${result.runs}、読み込み ${result.loadMs} ms\n  例文ごとの p50: $cases"
    }

    /** 小さい順に並んだ [sorted] の、[percent] パーセントの位置の値。native/ai/bench.cc と同じ求め方。 */
    private fun percentile(sorted: List<Long>, percent: Int): Long =
        if (percent == 50) sorted[sorted.size / 2] else sorted[(sorted.size - 1) * percent / 100]
}
