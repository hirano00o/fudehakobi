package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyRouteTest {
    private fun route(key: SpecialKey?, typed: Boolean = true, connected: Boolean = true) =
        KeyRoute.of(key, typed, connected)

    @Test fun EnterとBackspaceとDeleteはつながりで送る() {
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.ENTER))
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.BACKSPACE))
        assertEquals(KeyRoute.CONNECTION, route(SpecialKey.DELETE))
    }

    @Test fun 入力の種類がない欄ではキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(SpecialKey.ENTER, typed = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.BACKSPACE, typed = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.DELETE, typed = false))
    }

    @Test fun つながっていなければキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(SpecialKey.ENTER, connected = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.BACKSPACE, connected = false))
        assertEquals(KeyRoute.RAW, route(SpecialKey.DELETE, connected = false))
    }

    @Test fun ほかのキーはキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(null))
        for (key in SpecialKey.entries - setOf(SpecialKey.ENTER, SpecialKey.BACKSPACE, SpecialKey.DELETE)) {
            assertEquals(key.name, KeyRoute.RAW, route(key))
        }
    }
}
