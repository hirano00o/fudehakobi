package dev.hirano00o.fudehakobi.ime

import android.os.Handler
import dev.hirano00o.fudehakobi.core.Timer

/** [Handler] のスレッドで、時間を置いて 1 つの処理を動かす。予約し直すと、前の予約は取り消す。 */
internal class HandlerTimer(private val handler: Handler) : Timer {
    private var scheduled: Runnable? = null

    override fun schedule(delayMs: Long, action: () -> Unit) {
        cancel()
        scheduled = Runnable {
            scheduled = null
            action()
        }.also { handler.postDelayed(it, delayMs) }
    }

    override fun cancel() {
        scheduled?.let(handler::removeCallbacks)
        scheduled = null
    }
}
