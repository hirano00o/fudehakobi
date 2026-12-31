package dev.hirano00o.fudehakobi.core

enum class SpecialKey {
    SPACE, ENTER, BACKSPACE, DELETE, ESCAPE, TAB,
    LEFT, RIGHT, UP, DOWN, HOME, END, PAGE_UP, PAGE_DOWN,
    F6, F7, F8, F9, F10,
}

/** 1 打鍵。[char] は印字可能な ASCII、[special] はそれ以外。どちらか一方だけが入る。 */
data class ImeKey(
    val char: Char? = null,
    val special: SpecialKey? = null,
    val shift: Boolean = false,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
) {
    init {
        require((char == null) != (special == null)) { "char と special はどちらか一方だけを指定する" }
    }

    companion object {
        fun of(c: Char) = ImeKey(char = c)
        fun of(k: SpecialKey, shift: Boolean = false, ctrl: Boolean = false) =
            ImeKey(special = k, shift = shift, ctrl = ctrl)
    }
}

data class Segment(val value: String, val reading: String, val highlighted: Boolean = false)

data class Candidate(val id: Int, val value: String, val description: String = "")

/** 変換エンジン（Mozc）の 1 回分の応答。 */
data class EngineOutput(
    val consumed: Boolean = false,
    val committed: String = "",
    val segments: List<Segment> = emptyList(),
    val cursor: Int = 0,
    val candidates: List<Candidate> = emptyList(),
    val focusedCandidate: Int? = null,
    /**
     * 英数の入力の状態か。Mozc は大文字を打つと一時的に半角英数へ切り替わり、その間の Space は
     * 変換ではなく空白になる。
     */
    val alphanumeric: Boolean = false,
) {
    val text: String get() = segments.joinToString("") { it.value }
    val reading: String get() = segments.joinToString("") { it.reading }

    /** Mozc は変換状態のときだけ注目文節を強調する。入力中（かな）の状態には強調がない。 */
    val converting: Boolean get() = segments.any { it.highlighted }
}

/**
 * かな漢字変換エンジン。状態を持ち、呼び出しは 1 スレッドから行う。
 *
 * キー割り当ては Mozc の MS-IME キーマップを前提とする。特に次の 2 点に依存する。
 *  - 入力中の SPACE で変換を始める
 *  - 変換中の ESCAPE で、打ちかけのローマ字も含めて入力中の状態へ戻る
 */
interface ConversionEngine {
    fun sendKey(key: ImeKey): EngineOutput
    fun selectCandidate(id: Int): EngineOutput
    fun reset()

    /** 自分で確定した文字列を変換履歴に加える。未対応なら何もしない。 */
    fun learn(reading: String, text: String) {}
}

data class CorrectionRequest(val id: Long, val reading: String, val leftContext: String)

/** ローカル AI 補正。結果は [LiveConversionController.onCorrection] へ、同じスレッドで返す。 */
interface Corrector {
    fun request(request: CorrectionRequest)
    fun cancel()
}

/** 遅延実行。Android では Handler、テストでは手動の時計を使う。 */
interface Timer {
    fun schedule(delayMs: Long, action: () -> Unit)
    fun cancel()
}
