package dev.hirano00o.fudehakobi.mozc

import android.content.Context
import android.util.Log
import com.google.android.apps.inputmethod.libs.mozc.session.MozcJni
import dev.hirano00o.fudehakobi.Assets
import dev.hirano00o.fudehakobi.core.Candidate
import dev.hirano00o.fudehakobi.core.ConversionEngine
import dev.hirano00o.fudehakobi.core.EngineOutput
import dev.hirano00o.fudehakobi.core.ImeKey
import dev.hirano00o.fudehakobi.core.Segment
import dev.hirano00o.fudehakobi.core.SpecialKey
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Command
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.CompositionMode
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Input
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.KeyEvent
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Output
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Preedit
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.SessionCommand
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.UserHistoryData
import org.mozc.android.inputmethod.japanese.protobuf.ProtoConfig.Config
import java.io.File
import org.mozc.android.inputmethod.japanese.protobuf.ProtoCommands.Context as MozcContext

/** 本家 Mozc（無改造の libmozc.so）を呼ぶ。1 スレッドから使う。 */
class MozcEngine private constructor(private val userDictionary: File) : ConversionEngine {
    private var sessionId = 0L

    /** 入力を始める位置の直前にある文字列。語のつながりの評価に使われる。 */
    var precedingText: String = ""

    /** false のとき、Mozc の学習を止める。 */
    var learning: Boolean = true

    var fullWidthSpace: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            applyConfig()
        }

    override fun sendKey(key: ImeKey): EngineOutput {
        val event = KeyEvent.newBuilder()
        key.char?.let { event.keyCode = it.code }
        key.special?.let { event.specialKey = SPECIAL_KEYS.getValue(it) }
        if (key.shift && key.special != null) event.addModifierKeys(KeyEvent.ModifierKey.SHIFT)
        if (key.ctrl) event.addModifierKeys(KeyEvent.ModifierKey.CTRL)
        if (key.alt) event.addModifierKeys(KeyEvent.ModifierKey.ALT)
        // 文字のキーは種類だけを出す。どの文字かは出さない。
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "key=${key.special ?: "char"}")
        return convert(evalInSession(Input.newBuilder().setType(Input.CommandType.SEND_KEY).setKey(event)))
    }

    override fun selectCandidate(id: Int): EngineOutput = convert(
        evalInSession(
            Input.newBuilder().setType(Input.CommandType.SEND_COMMAND).setCommand(
                SessionCommand.newBuilder().setType(SessionCommand.CommandType.SUBMIT_CANDIDATE).setId(id),
            ),
        ),
    )

    override fun reset() {
        if (sessionId == 0L) return
        for (type in listOf(SessionCommand.CommandType.REVERT, SessionCommand.CommandType.RESET_CONTEXT)) {
            evalInSession(
                Input.newBuilder().setType(Input.CommandType.SEND_COMMAND)
                    .setCommand(SessionCommand.newBuilder().setType(type)),
            )
        }
    }

    override fun learn(reading: String, text: String) {
        if (!learning) return
        eval(
            Input.newBuilder().setType(Input.CommandType.ADD_USER_HISTORY).setContext(context())
                .setUserHistoryData(UserHistoryData.newBuilder().setKey(reading).setValue(text)),
        )
    }

    /** 学習内容をファイルへ書き出す。 */
    fun sync() {
        eval(Input.newBuilder().setType(Input.CommandType.SYNC_DATA))
    }

    /**
     * 設定画面が利用者の辞書のファイルを書き換えていたら、Mozc に読み直させる。
     * 読み直しは、学習内容もファイルから読む。まだ書き出していない学習を失わないように、先に書き出す。
     */
    fun reloadUserDictionaryIfChanged() {
        val modified = userDictionary.lastModified()
        if (modified == userDictionaryModified) return
        userDictionaryModified = modified
        sync()
        eval(Input.newBuilder().setType(Input.CommandType.RELOAD))
    }

    fun clearHistory() {
        eval(Input.newBuilder().setType(Input.CommandType.CLEAR_USER_HISTORY))
        eval(Input.newBuilder().setType(Input.CommandType.CLEAR_USER_PREDICTION))
        sync()
    }

    private fun applyConfig() {
        val current = eval(Input.newBuilder().setType(Input.CommandType.GET_CONFIG)).config
        val config = current.toBuilder()
            // core の状態遷移は MS-IME キーマップを前提にしている。
            .setSessionKeymap(Config.SessionKeymap.MSIME)
            .setPreeditMethod(Config.PreeditMethod.ROMAN)
            // 絵文字への変換は、Android 向けの Mozc では既定でオフ。顔文字は既定でオンだが、合わせて明示する。
            .setUseEmojiConversion(true)
            .setUseEmoticonConversion(true)
            .setSpaceCharacterForm(
                if (fullWidthSpace) {
                    Config.FundamentalCharacterForm.FUNDAMENTAL_INPUT_MODE
                } else {
                    Config.FundamentalCharacterForm.FUNDAMENTAL_HALF_WIDTH
                },
            )
        eval(Input.newBuilder().setType(Input.CommandType.SET_CONFIG).setConfig(config))
    }

    private fun context(): MozcContext = MozcContext.newBuilder()
        .setPrecedingText(precedingText)
        .setHistoryLearningLevel(
            if (learning) Config.HistoryLearningLevel.DEFAULT_HISTORY else Config.HistoryLearningLevel.READ_ONLY,
        )
        .build()

    private fun evalInSession(input: Input.Builder): Output {
        ensureSession()
        val out = eval(input.setId(sessionId).setContext(context()))
        if (out.errorCode != Output.ErrorCode.SESSION_FAILURE) return out
        // Mozc は古いセッションを捨てることがある。作り直して 1 回だけやり直す。
        sessionId = 0L
        ensureSession()
        return eval(input.setId(sessionId))
    }

    private fun ensureSession() {
        if (sessionId != 0L) return
        sessionId = eval(Input.newBuilder().setType(Input.CommandType.CREATE_SESSION)).id
    }

    private fun eval(input: Input.Builder): Output {
        val command = Command.newBuilder().setInput(input).setOutput(Output.getDefaultInstance()).build()
        return Command.parseFrom(MozcJni.evalCommand(command.toByteArray())).output
    }

    private fun convert(out: Output): EngineOutput {
        // 候補欄の不具合を調べるための記録。件数だけを出し、入力内容は出さない。
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(
                TAG,
                "output segments=${out.preedit.segmentCount} window=${out.hasCandidateWindow()} " +
                    "windowCandidates=${out.candidateWindow.candidateCount} category=${out.candidateWindow.category} " +
                    "allCandidates=${out.allCandidateWords.candidatesCount}",
            )
        }
        return toEngineOutput(out)
    }

    private fun toEngineOutput(out: Output): EngineOutput = EngineOutput(
        consumed = out.consumed,
        committed = if (out.hasResult()) out.result.value else "",
        segments = out.preedit.segmentList.map {
            Segment(
                value = it.value,
                reading = if (it.hasKey()) it.key else it.value,
                highlighted = it.annotation == Preedit.Segment.Annotation.HIGHLIGHT,
            )
        },
        cursor = toUtf16Offset(out.preedit),
        candidates = out.candidateWindow.candidateList.map {
            Candidate(it.id, it.value, it.annotation.description)
        },
        focusedCandidate = if (out.candidateWindow.hasFocusedIndex()) {
            out.candidateWindow.candidateList.firstOrNull { it.index == out.candidateWindow.focusedIndex }?.id
        } else {
            null
        },
        // Output.mode は廃止予定なので、status の方を読む。値は同じ。
        alphanumeric = out.status.mode == CompositionMode.HALF_ASCII || out.status.mode == CompositionMode.FULL_ASCII,
    )

    /** Mozc のカーソルは文字（コードポイント）数。Kotlin の文字列は UTF-16 単位で数える。 */
    private fun toUtf16Offset(preedit: Preedit): Int {
        val text = preedit.segmentList.joinToString("") { it.value }
        val points = text.codePointCount(0, text.length)
        return text.offsetByCodePoints(0, preedit.cursor.coerceIn(0, points))
    }

    companion object {
        private const val TAG = "MozcEngine"
        private const val DATA = "mozc.data"
        private const val PROFILE = "mozc"
        private var loaded = false

        /** Mozc が最後に読んだときの、利用者の辞書のファイルの更新時刻。ファイルがなければ 0。 */
        private var userDictionaryModified = 0L

        /** 利用者の辞書のファイル。Mozc は、設定の置き場所にあるこの名前のファイルを読む。 */
        fun userDictionaryFile(context: Context) = File(File(context.noBackupFilesDir, PROFILE), "user_dictionary.db")

        /** ネイティブライブラリか辞書がなければ null。 */
        fun create(context: Context): MozcEngine? {
            if (!loaded) {
                val data = Assets.extract(context, DATA)
                if (data == null) {
                    Log.e(TAG, "$DATA が同梱されていない。scripts/build_mozc.sh を実行してビルドし直す")
                    return null
                }
                val profile = File(context.noBackupFilesDir, PROFILE).apply { mkdirs() }
                // Mozc は起動のときに辞書を読む。その前の時刻を覚えておけば、読み直しを取りこぼさない。
                userDictionaryModified = userDictionaryFile(context).lastModified()
                loaded = try {
                    MozcJni.initialize() && MozcJni.onPostLoad(profile.path, data.path)
                } catch (e: UnsatisfiedLinkError) {
                    Log.e(TAG, "libmozc.so を読み込めない", e)
                    false
                }
                if (!loaded) return null
            }
            return MozcEngine(userDictionaryFile(context)).apply { applyConfig() }
        }

        private val SPECIAL_KEYS = mapOf(
            SpecialKey.SPACE to KeyEvent.SpecialKey.SPACE,
            SpecialKey.ENTER to KeyEvent.SpecialKey.ENTER,
            SpecialKey.BACKSPACE to KeyEvent.SpecialKey.BACKSPACE,
            SpecialKey.DELETE to KeyEvent.SpecialKey.DEL,
            SpecialKey.ESCAPE to KeyEvent.SpecialKey.ESCAPE,
            SpecialKey.TAB to KeyEvent.SpecialKey.TAB,
            SpecialKey.LEFT to KeyEvent.SpecialKey.LEFT,
            SpecialKey.RIGHT to KeyEvent.SpecialKey.RIGHT,
            SpecialKey.UP to KeyEvent.SpecialKey.UP,
            SpecialKey.DOWN to KeyEvent.SpecialKey.DOWN,
            SpecialKey.HOME to KeyEvent.SpecialKey.HOME,
            SpecialKey.END to KeyEvent.SpecialKey.END,
            SpecialKey.PAGE_UP to KeyEvent.SpecialKey.PAGE_UP,
            SpecialKey.PAGE_DOWN to KeyEvent.SpecialKey.PAGE_DOWN,
            SpecialKey.F6 to KeyEvent.SpecialKey.F6,
            SpecialKey.F7 to KeyEvent.SpecialKey.F7,
            SpecialKey.F8 to KeyEvent.SpecialKey.F8,
            SpecialKey.F9 to KeyEvent.SpecialKey.F9,
            SpecialKey.F10 to KeyEvent.SpecialKey.F10,
        )
    }
}
