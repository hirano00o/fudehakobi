package dev.hirano00o.fudehakobi.core

import dev.hirano00o.fudehakobi.core.CandidatePlacement.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class CandidatePlacementTest {
    private fun place(x: Int, top: Int, bottom: Int, width: Int = 300, height: Int = 100) =
        CandidatePlacement.place(x, top, bottom, width, height, areaWidth = 1000, areaBottom = 2000, gap = 8)

    @Test fun 文字のすぐ下に置く() {
        assertEquals(Position(200, 548), place(200, 500, 540))
    }

    @Test fun 下端にちょうど収まるなら下に置く() {
        assertEquals(Position(200, 1900), place(200, 1852, 1892))
    }

    @Test fun 下に収まらなければ上に置く() {
        assertEquals(Position(200, 1745), place(200, 1853, 1893))
    }

    @Test fun 右にはみ出すなら左へ寄せる() {
        assertEquals(Position(700, 548), place(900, 500, 540))
    }

    @Test fun 領域より広ければ左端に置く() {
        assertEquals(Position(0, 548), place(200, 500, 540, width = 1200))
    }

    @Test fun 左の外にある文字には左端で合わせる() {
        assertEquals(Position(0, 548), place(-50, 500, 540))
    }

    @Test fun 文字が領域の上の外にあれば上端に置く() {
        assertEquals(Position(200, 0), place(200, -300, -260))
    }

    @Test fun 文字が領域の下の外にあれば下端に収める() {
        assertEquals(Position(200, 1900), place(200, 2100, 2140))
    }

    @Test fun 上にも収まらなければ上端に置く() {
        assertEquals(Position(200, 0), place(200, 50, 1950, height = 100))
    }

    private fun maxHeight(top: Int, bottom: Int) =
        CandidatePlacement.maxHeight(top, bottom, areaBottom = 2000, gap = 8)

    @Test fun 高さの上限は下の空きが広ければ下の空き() {
        assertEquals(1452, maxHeight(500, 540))
    }

    @Test fun 高さの上限は上の空きが広ければ上の空き() {
        assertEquals(1492, maxHeight(1500, 1540))
    }

    @Test fun 文字が領域の上の外にあれば高さの上限は領域の高さ() {
        assertEquals(2000, maxHeight(-300, -260))
    }

    @Test fun 文字が領域の下の外にあれば高さの上限は領域の高さ() {
        assertEquals(2000, maxHeight(2100, 2140))
    }

    @Test fun 文字が領域を覆っていれば高さの上限は0() {
        assertEquals(0, maxHeight(-10, 2010))
    }

    @Test fun 上限までの高さなら文字に重ならない() {
        // 画面の中ほどの文字。下の空き 952、上の空き 992 で、上限は 992。
        val height = maxHeight(1000, 1040)
        assertEquals(992, height)
        assertEquals(Position(200, 0), place(200, 1000, 1040, height = height))
    }
}
