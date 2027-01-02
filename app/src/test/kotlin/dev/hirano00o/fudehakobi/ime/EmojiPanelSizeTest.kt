package dev.hirano00o.fudehakobi.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmojiPanelSizeTest {
    /** 1 dp が 2 ピクセルの画面。余白は 16 dp、幅の上限は 420 dp、高さは 360 dp か画面の 7 割まで。 */
    private val density = 2f

    @Test
    fun `縦向きの画面では、左右の余白を除いた幅と、決まった高さにする`() {
        // 400 dp x 900 dp の画面。幅は 400 - 16 * 2 = 368 dp、高さは 360 dp。
        assertEquals(EmojiPanelSize(736, 720), EmojiPanelSize.of(800, 1800, 1700, density))
    }

    @Test
    fun `横向きの画面では、幅を上限で止め、高さを画面の 7 割までにする`() {
        // 900 dp x 400 dp の画面。幅は 420 dp、高さは 400 * 0.7 = 280 dp。
        assertEquals(EmojiPanelSize(840, 560), EmojiPanelSize.of(1800, 800, 760, density))
    }

    @Test
    fun `縦向きの Pixel 9 の既定の表示の大きさでは、上限にかからない`() {
        // 1080 x 2424 ピクセル、1 dp が 2.625 ピクセル。幅は 1080 - 42 * 2 = 996、高さは 360 dp = 945。
        assertEquals(EmojiPanelSize(996, 945), EmojiPanelSize.of(1080, 2424, 2300, 2.625f))
    }

    @Test
    fun `幅が上限ちょうどになる画面では、どちらで決めても同じ幅`() {
        // 452 dp の幅。452 - 32 = 420 dp。
        assertEquals(840, EmojiPanelSize.of(904, 1800, 1700, density)?.width)
    }

    @Test
    fun `使える高さが足りなければ、その高さまで縮める`() {
        assertEquals(EmojiPanelSize(736, 300), EmojiPanelSize.of(800, 1800, 300, density))
    }

    @Test
    fun `使える高さがなければ、出さない`() {
        assertNull(EmojiPanelSize.of(800, 1800, 0, density))
        assertNull(EmojiPanelSize.of(800, 1800, -10, density))
    }
}
