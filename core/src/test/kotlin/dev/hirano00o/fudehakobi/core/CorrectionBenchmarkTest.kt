package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CorrectionBenchmarkTest {
    /** 変換のたびに、[costsMs] の順に時間が進む時計。 */
    private class Clock(private val costsMs: List<Long>) {
        var now = 0L
        var calls = 0
        fun convert(): String {
            now += costsMs[calls++ % costsMs.size] * 1_000_000
            return "変換結果"
        }
    }

    private fun measure(
        repeat: Int = 2,
        clock: Clock = Clock(listOf(10)),
        stopped: () -> Boolean = { false },
        convert: (CorrectionBenchmark.Case) -> String? = { clock.convert() },
    ) = CorrectionBenchmark.measure(threads = 3, loadMs = 7, repeat, { clock.now }, stopped, convert)

    @Test fun 例文ごとに繰り返して全部の回数を数える() {
        val result = measure(repeat = 2)!!
        assertEquals(3, result.threads)
        assertEquals(7, result.loadMs)
        assertEquals(CorrectionBenchmark.CASES.size * 2, result.runs)
        assertEquals(List(CorrectionBenchmark.CASES.size) { 10L }, result.caseP50Ms)
        assertEquals(0, result.failures)
    }

    @Test fun 最初の1回は時間に数えない() {
        // 最初の 1 回だけ 1000 ms、あとは 10 ms。
        val clock = Clock(listOf(1000L) + List(100) { 10L })
        val result = measure(repeat = 2, clock = clock)!!
        assertEquals(10, result.maxMs)
        assertEquals(CorrectionBenchmark.CASES.size * 2 + 1, clock.calls)
    }

    @Test fun 中央値と95パーセントと最大を求める() {
        // 温めの 1 回の後、5 つの例文を 4 回ずつで 20 回。1〜20 ms が 1 回ずつ。
        val clock = Clock(listOf(999L) + (1L..20L).toList())
        val result = measure(repeat = 4, clock = clock)!!
        assertEquals(11, result.p50Ms)
        assertEquals(19, result.p95Ms)
        assertEquals(20, result.maxMs)
        // 1 つ目の例文は 1〜4 ms。
        assertEquals(3, result.caseP50Ms.first())
    }

    @Test fun 変換できなかった回を数える() {
        val clock = Clock(listOf(10))
        var n = 0
        val result = measure(repeat = 2, clock = clock) { if (n++ % 2 == 1) null else clock.convert() }!!
        assertEquals(CorrectionBenchmark.CASES.size, result.failures)
        assertEquals(CorrectionBenchmark.CASES.size * 2, result.runs)
    }

    @Test fun 止められたら結果を返さない() {
        val clock = Clock(listOf(10))
        assertNull(measure(clock = clock, stopped = { clock.calls > 3 }))
        // 温めの 1 回と、止まるまでの 3 回。
        assertEquals(4, clock.calls)
    }

    @Test fun 最後の変換の後に止められても結果を返さない() {
        val clock = Clock(listOf(10))
        assertNull(measure(repeat = 1, clock = clock, stopped = { clock.calls > CorrectionBenchmark.CASES.size }))
    }

    @Test fun 結果を2行にまとめる() {
        val text = CorrectionBenchmark.format(
            CorrectionBenchmark.Result(4, 300, listOf(1, 2, 3, 4, 5), p50Ms = 120, p95Ms = 180, maxMs = 200, failures = 1, runs = 50),
        )
        assertEquals(
            "4 スレッド: p50 120 ms / p95 180 ms / 最大 200 ms、失敗 1/50、読み込み 300 ms\n" +
                "  例文ごとの p50: 読み 7 文字: 1 ms、読み 5 文字＋文脈 6: 2 ms、読み 5 文字＋文脈 10: 3 ms、" +
                "読み 11 文字: 4 ms、読み 21 文字＋文脈 14: 5 ms",
            text,
        )
    }
}
