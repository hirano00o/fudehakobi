package dev.hirano00o.fudehakobi.ai

import java.io.File
import java.io.IOException

/**
 * 端末の CPU が、AI 補正のライブラリ（libfudehakobi_ai.so）を動かせるかを調べる。
 *
 * ライブラリは `-march=armv8.2-a+dotprod+i8mm` で作る（native/ai/CMakeLists.txt）。どの命令を使うかは
 * コンパイルのときに決まり、実行時には切り替わらないので、対応しない CPU では、その命令を実行した所で落ちる。
 * ライブラリを読み込む前に、ここで調べる。Android の API は使わない（単体テストで確かめるため）。
 */
internal object CpuFeatures {
    /**
     * /proc/cpuinfo の Features に出る名前。`-march` の指定で、コンパイラが使えるようになる命令に当たるもの。
     * armv8.2-a は atomics（LSE）、asimdrdm、crc32 を含む。asimddp が dotprod。
     */
    val REQUIRED = setOf("atomics", "asimdrdm", "crc32", "asimddp", "i8mm")

    /** この端末で AI 補正を使えるか。読めなければ、使えない扱いにする（落ちるより、補正なしで動くほうを選ぶ）。 */
    val correctorSupported: Boolean by lazy {
        try {
            supportsCorrector(File("/proc/cpuinfo").readText())
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * [cpuinfo]（/proc/cpuinfo の中身）のすべての CPU に、[REQUIRED] がそろっているか。
     * 種類の違う CPU を積む端末では CPU ごとに違うことがあるので、1 つでも欠けていれば false。
     * Features の行が 1 つもなければ false。
     */
    fun supportsCorrector(cpuinfo: String): Boolean {
        val perCpu = cpuinfo.lineSequence()
            .filter { it.substringBefore(':').trim() == "Features" && ':' in it }
            .map { it.substringAfter(':').split(' ', '\t').filter(String::isNotEmpty).toSet() }
            .toList()
        return perCpu.isNotEmpty() && perCpu.all { it.containsAll(REQUIRED) }
    }
}
