package dev.hirano00o.fudehakobi.ime

/** 絵文字の一覧の大きさ（ピクセル）。 */
internal data class EmojiPanelSize(val width: Int, val height: Int) {
    companion object {
        const val MARGIN_DP = 16
        private const val HEIGHT_DP = 360

        /** 幅の上限。横向きの画面や、幅の広い画面で、一覧が画面をふさがないようにする。 */
        private const val MAX_WIDTH_DP = 420

        /** 高さの上限（画面の高さに対する割合）。横向きの画面で、一覧が画面をふさがないようにする。 */
        private const val MAX_HEIGHT_PERCENT = 70

        /**
         * 画面の大きさから、一覧の大きさを決める。幅は、左右の余白を除いた画面の幅で、上限まで。
         * 高さは、決まった高さで、画面の高さの一定の割合と [availableHeight] まで。
         *
         * @param availableHeight 一覧を収められる高さ。なければ（0 以下）、null を返す
         */
        fun of(screenWidth: Int, screenHeight: Int, availableHeight: Int, density: Float): EmojiPanelSize? {
            val width = minOf(screenWidth - (MARGIN_DP * density).toInt() * 2, (MAX_WIDTH_DP * density).toInt())
            val height = minOf(
                (HEIGHT_DP * density).toInt(),
                screenHeight * MAX_HEIGHT_PERCENT / 100,
                availableHeight,
            )
            return if (width > 0 && height > 0) EmojiPanelSize(width, height) else null
        }
    }
}
