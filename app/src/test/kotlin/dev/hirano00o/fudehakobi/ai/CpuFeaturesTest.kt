package dev.hirano00o.fudehakobi.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CpuFeaturesTest {
    private val base = "fp asimd evtstrm aes pmull sha1 sha2 crc32 atomics fphp asimdhp cpuid asimdrdm"

    private fun cpu(index: Int, features: String) = """
        processor	: $index
        BogoMIPS	: 49.15
        Features	: $features
        CPU implementer	: 0x41
        CPU architecture: 8

    """.trimIndent()

    @Test
    fun 必要な命令がすべての_CPU_にあれば使える() {
        val info = cpu(0, "$base asimddp sve2 svei8mm i8mm bf16") + cpu(1, "$base lrcpc asimddp i8mm")
        assertTrue(CpuFeatures.supportsCorrector(info))
    }

    @Test
    fun i8mm_がなければ使えない() {
        assertFalse(CpuFeatures.supportsCorrector(cpu(0, "$base asimddp")))
    }

    @Test
    fun 名前の一部が同じだけでは_あるとみなさない() {
        // svei8mm は SVE の命令で、i8mm とは別。
        assertFalse(CpuFeatures.supportsCorrector(cpu(0, "$base asimddp sve2 svei8mm")))
    }

    @Test
    fun dotprod_がなければ使えない() {
        assertFalse(CpuFeatures.supportsCorrector(cpu(0, "$base i8mm")))
    }

    @Test
    fun armv8_2_より前の_CPU_では使えない() {
        assertFalse(CpuFeatures.supportsCorrector(cpu(0, "fp asimd evtstrm aes pmull sha1 sha2 crc32 cpuid")))
    }

    @Test
    fun 必要な命令が_1_つ欠けるごとに使えない() {
        val all = "fp asimd " + CpuFeatures.REQUIRED.joinToString(" ")
        assertTrue(CpuFeatures.supportsCorrector(cpu(0, all)))
        for (missing in CpuFeatures.REQUIRED) {
            val rest = "fp asimd " + (CpuFeatures.REQUIRED - missing).joinToString(" ")
            assertFalse(missing, CpuFeatures.supportsCorrector(cpu(0, rest)))
        }
    }

    @Test
    fun 一部の_CPU_にだけ欠けていても使えない() {
        val info = cpu(0, "$base asimddp i8mm") + cpu(1, "$base asimddp")
        assertFalse(CpuFeatures.supportsCorrector(info))
    }

    @Test
    fun Features_の行がなければ使えない() {
        assertFalse(CpuFeatures.supportsCorrector(""))
        assertFalse(CpuFeatures.supportsCorrector("processor\t: 0\nflags\t\t: fpu vme sse2\n"))
    }

    @Test
    fun 行末の空白や区切りの違いを許す() {
        assertTrue(CpuFeatures.supportsCorrector("Features: $base\tasimddp  i8mm \n"))
    }
}
