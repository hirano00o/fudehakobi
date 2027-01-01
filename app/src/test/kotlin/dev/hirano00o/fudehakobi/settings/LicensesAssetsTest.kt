package dev.hirano00o.fudehakobi.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** ライセンスの画面が読む一覧と文面がそろっていること。画面は、一覧にある名前のファイルをそのまま開く。 */
class LicensesAssetsTest {
    private val dir = File("src/main/notices/licenses")
    private val rows = File(dir, "index.tsv").readLines().filter { it.isNotEmpty() }.map { it.split('\t') }

    @Test
    fun `一覧の各行は、ファイル名と名前の 2 列`() {
        assertTrue(rows.isNotEmpty())
        rows.forEach { row ->
            assertEquals(row.toString(), 2, row.size)
            assertTrue(row.toString(), row.all { it.isNotBlank() })
        }
    }

    @Test
    fun `一覧にある文面は、すべてあって空でない`() {
        rows.forEach { (file, _) -> assertTrue(file, File(dir, "$file.txt").readText().isNotBlank()) }
    }

    @Test
    fun `一覧にない文面や、重複した行はない`() {
        val listed = rows.map { it[0] }
        assertEquals(listed.size, listed.toSet().size)
        assertEquals(listed.toSet(), dir.listFiles { f -> f.extension == "txt" }!!.map { it.nameWithoutExtension }.toSet())
    }
}
