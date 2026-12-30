package dev.hirano00o.hitoiki.core

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyRouteTest {
    private fun route(
        key: SpecialKey?,
        modified: Boolean = false,
        enterAction: Boolean = true,
        typed: Boolean = true,
        connected: Boolean = true,
    ) = KeyRoute.of(key, modified, enterAction, typed, connected)

    @Test fun 動作を割り当てた欄のEnterは動作を実行する() {
        assertEquals(KeyRoute.ACTION, route(SpecialKey.ENTER))
    }

    @Test fun 動作を割り当てていない欄のEnterはキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(SpecialKey.ENTER, enterAction = false))
    }

    @Test fun 修飾キーと一緒のEnterはキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(SpecialKey.ENTER, modified = true))
    }

    @Test fun BackspaceとDeleteはつながりで送る() {
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.BACKSPACE))
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.DELETE))
    }

    @Test fun 削除は動作の割り当てに関係なくつながりで送る() {
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.BACKSPACE, enterAction = false))
    }

    @Test fun 修飾キーと一緒の削除もつながりで送る() {
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.BACKSPACE, modified = true))
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.DELETE, modified = true))
    }

    @Test fun 入力の種類がない欄の削除はキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(SpecialKey.BACKSPACE, typed = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.DELETE, typed = false))
    }

    @Test fun つながっていなければどれもキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(SpecialKey.ENTER, connected = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.BACKSPACE, connected = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.DELETE, connected = false))
    }

    @Test fun ほかのキーはキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(null))
        assertEquals(KeyRoute.RAW, route(SpecialKey.SPACE))
        assertEquals(KeyRoute.RAW, route(SpecialKey.TAB))
        assertEquals(KeyRoute.RAW, route(SpecialKey.LEFT))
        assertEquals(KeyRoute.RAW, route(SpecialKey.ESCAPE))
    }
}
