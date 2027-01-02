package dev.hirano00o.fudehakobi.core

/** 変換に使わなかったキーを、アプリへどの道で渡すか。 */
enum class KeyRoute {
    /**
     * 入力欄とのつながりを通して、キーを送る。
     *
     * ソフトキーボードは、Enter や削除、カーソルの移動をこのつながりで送る。そこで受け取る作りのアプリでは、
     * 物理キーボードのキーをそのまま渡しても、Enter や削除、矢印として扱われない。標準の入力欄は、つながりで届いたキーをキーとして
     * 処理するので、キーをそのまま渡したときと同じに動く。修飾キー（Shift+Enter、Ctrl+Backspace、Shift+矢印など）も
     * そのまま伝わる。
     */
    CONNECTION,

    /** キーのまま渡す。 */
    RAW,
    ;

    companion object {
        /**
         * @param key 文字以外のキー。文字のキーなら null
         * @param typed 入力欄に入力の種類がある。ない欄（ターミナルなど）は、キーをそのまま受け取る作り
         * @param connected 入力欄とつながっている
         */
        fun of(key: SpecialKey?, typed: Boolean, connected: Boolean): KeyRoute =
            if (key in VIA_CONNECTION && typed && connected) CONNECTION else RAW

        /** Enter、削除、カーソルの移動。 */
        private val VIA_CONNECTION = setOf(
            SpecialKey.ENTER,
            SpecialKey.BACKSPACE,
            SpecialKey.DELETE,
            SpecialKey.LEFT,
            SpecialKey.RIGHT,
            SpecialKey.UP,
            SpecialKey.DOWN,
        )
    }
}
