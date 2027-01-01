package dev.hirano00o.fudehakobi.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * 入力欄の種類。アプリが決めた `inputType` から決まる値で、入力内容ではない。
 *
 * @property direct パスワード欄など、変換してはいけない欄。
 * @property noInputType 入力の種類がない欄（ターミナルなど）。
 * @property raw 端末エミュレーターなど、未確定文字列を表示できない欄。候補欄に代わりに出す。
 * @property secret パスワードなどの欄。見えるパスワードの欄を含む。キーの記録を出さず、学習もしない。
 */
internal data class FieldKind(
    val direct: Boolean,
    val noInputType: Boolean,
    val raw: Boolean,
    val secret: Boolean,
) {
    /**
     * この欄で打った内容を、学習してよいか（変換の履歴、AI 補正の採否、最近使った絵文字）。
     * パスワードなどの欄（[secret]）と、アプリが学習を断った欄では、設定がオンでも学習しない。
     *
     * @param setting 設定画面の「学習する」
     * @param imeOptions アプリが入力欄に付けた指定（[EditorInfo.imeOptions]）
     */
    fun mayLearn(setting: Boolean, imeOptions: Int): Boolean =
        setting && !secret && imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0

    companion object {
        /** 入力欄を選ぶ前の値。どれにも当たらない。 */
        val PLAIN = FieldKind(direct = false, noInputType = false, raw = false, secret = false)

        fun of(type: Int): FieldKind {
            val variation = type and InputType.TYPE_MASK_VARIATION
            val password = when (type and InputType.TYPE_MASK_CLASS) {
                InputType.TYPE_CLASS_TEXT ->
                    variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD

                InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> true

                else -> false
            }
            val visiblePassword = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            val noInputType = type == InputType.TYPE_NULL
            return FieldKind(
                direct = password,
                noInputType = noInputType,
                raw = noInputType || visiblePassword,
                secret = password || visiblePassword,
            )
        }
    }
}
