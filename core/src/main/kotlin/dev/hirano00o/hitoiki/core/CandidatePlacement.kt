package dev.hirano00o.hitoiki.core

/** 候補欄を、入力中の文字の近くに置く位置を決める。座標は画面の左上が原点。 */
object CandidatePlacement {
    data class Position(val x: Int, val y: Int)

    /**
     * 文字のすぐ下に置く。下に収まらなければ上に置く。上下左右とも、使える領域に収める。
     * 文字が領域の外にあるとき（スクロールで隠れているなど）は、領域の端に寄せる。
     *
     * @param anchorX 文字の左端
     * @param anchorTop 文字の上端
     * @param anchorBottom 文字の下端
     * @param areaWidth 使える領域の幅
     * @param areaBottom 使える領域の下端
     * @param gap 文字との間隔
     */
    fun place(
        anchorX: Int,
        anchorTop: Int,
        anchorBottom: Int,
        width: Int,
        height: Int,
        areaWidth: Int,
        areaBottom: Int,
        gap: Int,
    ): Position {
        val x = anchorX.coerceAtMost(areaWidth - width).coerceAtLeast(0)
        val below = anchorBottom + gap
        val y = if (below + height <= areaBottom) below else anchorTop - gap - height
        return Position(x, y.coerceAtMost(areaBottom - height).coerceAtLeast(0))
    }
}
