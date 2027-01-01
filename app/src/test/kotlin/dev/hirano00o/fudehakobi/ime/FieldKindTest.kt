package dev.hirano00o.fudehakobi.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class FieldKindTest {
    /** 変換して、未確定文字列を入力欄に出し、キーの記録も出す欄。 */
    private val plain = FieldKind(direct = false, noInputType = false, raw = false, secret = false)

    /** 変換せず、キーをアプリへ渡す欄。キーの記録を出さない。 */
    private val direct = FieldKind(direct = true, noInputType = false, raw = false, secret = true)

    private fun text(variation: Int, flags: Int = 0) = InputType.TYPE_CLASS_TEXT or variation or flags

    @Test
    fun `入力欄を選ぶ前は、ふつうの欄として扱う`() {
        assertEquals(plain, FieldKind.PLAIN)
    }

    @Test
    fun `ふつうの文字の欄では変換する`() {
        assertEquals(plain, FieldKind.of(InputType.TYPE_CLASS_TEXT))
    }

    @Test
    fun `パスワードではない文字の欄は、種類が違ってもふつうの欄`() {
        val variations = listOf(
            InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_PERSON_NAME,
            InputType.TYPE_TEXT_VARIATION_FILTER,
            InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        )
        for (variation in variations) assertEquals(plain, FieldKind.of(text(variation)))
    }

    @Test
    fun `複数行や候補なしの印が付いても、ふつうの欄のまま`() {
        val flags = InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        assertEquals(plain, FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_NORMAL, flags)))
    }

    @Test
    fun `パスワードの欄では変換せず、キーの記録も出さない`() {
        assertEquals(direct, FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_PASSWORD)))
        assertEquals(direct, FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)))
    }

    @Test
    fun `パスワードの欄は、ほかの印が付いてもパスワードの欄`() {
        val type = text(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        assertEquals(direct, FieldKind.of(type))
    }

    @Test
    fun `見えるパスワードの欄は、変換はするが、未確定文字列を候補欄に出し、キーの記録を出さない`() {
        val expected = FieldKind(direct = false, noInputType = false, raw = true, secret = true)
        assertEquals(expected, FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)))
    }

    @Test
    fun `数字の欄は、パスワードでもそうでなくても変換しない`() {
        assertEquals(direct, FieldKind.of(InputType.TYPE_CLASS_NUMBER))
        assertEquals(direct, FieldKind.of(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(
            direct,
            FieldKind.of(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED),
        )
    }

    @Test
    fun `電話番号と日時の欄では変換しない`() {
        assertEquals(direct, FieldKind.of(InputType.TYPE_CLASS_PHONE))
        assertEquals(direct, FieldKind.of(InputType.TYPE_CLASS_DATETIME))
        assertEquals(direct, FieldKind.of(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE))
        assertEquals(direct, FieldKind.of(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME))
    }

    @Test
    fun `入力の種類がない欄は、変換はするが、未確定文字列を候補欄に出す`() {
        val expected = FieldKind(direct = false, noInputType = true, raw = true, secret = false)
        assertEquals(expected, FieldKind.of(InputType.TYPE_NULL))
    }

    @Test
    fun `種類がなく印だけが付いた欄は、入力の種類がない欄ではなく、ふつうの欄`() {
        assertEquals(plain, FieldKind.of(InputType.TYPE_TEXT_FLAG_MULTI_LINE))
    }

    @Test
    fun `見えるパスワードと同じ値の種類でも、文字の欄でなければ見えるパスワードにしない`() {
        // 種類の値は、欄の分類（文字、数字、日時）ごとに意味が違う。
        val unknownClass = 0x5 or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        assertEquals(plain, FieldKind.of(unknownClass))
        assertEquals(plain, FieldKind.of(0x5 or InputType.TYPE_TEXT_VARIATION_PASSWORD))
    }

    @Test
    fun `ふつうの欄では、設定がオンなら学習する`() {
        assertEquals(true, FieldKind.of(InputType.TYPE_CLASS_TEXT).mayLearn(setting = true, imeOptions = 0))
        assertEquals(false, FieldKind.of(InputType.TYPE_CLASS_TEXT).mayLearn(setting = false, imeOptions = 0))
    }

    @Test
    fun `アプリが学習を断った欄では学習しない`() {
        val options = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        assertEquals(false, FieldKind.of(InputType.TYPE_CLASS_TEXT).mayLearn(setting = true, imeOptions = options))
        assertEquals(true, FieldKind.of(InputType.TYPE_CLASS_TEXT).mayLearn(setting = true, imeOptions = EditorInfo.IME_ACTION_DONE))
    }

    @Test
    fun `見えるパスワードの欄では、変換はするが学習しない`() {
        val visible = FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertEquals(false, visible.direct)
        assertEquals(false, visible.mayLearn(setting = true, imeOptions = 0))
    }

    @Test
    fun `伏せ字のパスワードと数字の欄でも学習しない`() {
        assertEquals(false, FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_PASSWORD)).mayLearn(setting = true, imeOptions = 0))
        assertEquals(false, FieldKind.of(text(InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)).mayLearn(setting = true, imeOptions = 0))
        assertEquals(false, FieldKind.of(InputType.TYPE_CLASS_NUMBER).mayLearn(setting = true, imeOptions = 0))
    }

    @Test
    fun `入力の種類がない欄では、設定がオンなら学習する`() {
        assertEquals(true, FieldKind.of(InputType.TYPE_NULL).mayLearn(setting = true, imeOptions = 0))
    }
}
