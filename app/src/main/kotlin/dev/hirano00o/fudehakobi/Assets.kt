package dev.hirano00o.fudehakobi

import android.content.Context
import java.io.File
import java.io.IOException

/** ネイティブ側はファイルのパスを要求するので、同梱した資産をアプリ専用領域へ書き出す。 */
internal object Assets {
    /** 資産が同梱されていないか、書き出せなければ null。アプリを更新したときは書き直す。 */
    fun extract(context: Context, name: String): File? {
        val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val dir = File(context.noBackupFilesDir, "assets").apply { mkdirs() }
        val target = File(dir, "$updated-$name")
        if (target.exists()) return target
        val tmp = File(dir, "$name.tmp")
        return try {
            context.assets.open(name).use { input -> tmp.outputStream().use { input.copyTo(it) } }
            if (!tmp.renameTo(target)) throw IOException("rename failed: $target")
            dir.listFiles()?.filter { it.name.endsWith("-$name") && it != target }?.forEach { it.delete() }
            target
        } catch (_: IOException) {
            tmp.delete()
            null
        }
    }
}
