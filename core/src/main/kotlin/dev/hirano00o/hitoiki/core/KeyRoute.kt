package dev.hirano00o.hitoiki.core

/** 変換に使わなかったキーを、アプリへどの道で渡すか。 */
enum class KeyRoute {
    /** 入力欄が Enter に割り当てた動作（送信、完了、検索など）を実行する。ソフトキーボードの Enter と同じ扱い。 */
    ACTION,

    /**
     * 入力欄とのつながりを通して、キーを送る。
     *
     * ソフトキーボードは、削除をこのつながりで送る。そこで削除を受け取る作りのアプリでは、物理キーボードの
     * キーをそのまま渡しても削除として扱われない。標準の入力欄は、つながりで届いたキーをキーとして処理する。
     */
    CONNECTION,

    /** キーのまま渡す。 */
    RAW,
    ;

    companion object {
        /**
         * @param key 文字以外のキー。文字のキーなら null
         * @param modified Shift、Ctrl などと一緒に押した
         * @param enterAction 入力欄が Enter に動作を割り当てている
         * @param typed 入力欄に入力の種類がある。ない欄（ターミナルなど）は、キーをそのまま受け取る作り
         * @param connected 入力欄とつながっている
         */
        fun of(key: SpecialKey?, modified: Boolean, enterAction: Boolean, typed: Boolean, connected: Boolean): KeyRoute = when {
            !connected -> RAW

            // Shift+Enter などは、アプリが別の意味（改行など）に使う。
            key == SpecialKey.ENTER -> if (enterAction && !modified) ACTION else RAW

            // 修飾キーは、つながりで送ってもそのまま伝わる（Ctrl+Backspace など）。
            key == SpecialKey.BACKSPACE || key == SpecialKey.DELETE -> if (typed) CONNECTION else RAW

            else -> RAW
        }
    }
}
