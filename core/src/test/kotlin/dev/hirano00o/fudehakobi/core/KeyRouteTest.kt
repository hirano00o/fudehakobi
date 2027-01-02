package dev.hirano00o.fudehakobi.core

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyRouteTest {
    private val viaConnection = setOf(
        SpecialKey.ENTER,
        SpecialKey.BACKSPACE,
        SpecialKey.DELETE,
        SpecialKey.LEFT,
        SpecialKey.RIGHT,
        SpecialKey.UP,
        SpecialKey.DOWN,
    )

    private fun route(key: SpecialKey?, typed: Boolean = true, connected: Boolean = true) =
        KeyRoute.of(key, typed, connected)

    @Test fun Enterと削除と矢印はつながりで送る() {
        for (key in viaConnection) assertEquals(key.name, KeyRoute.CONNECTION, route(key))
    }

    @Test fun 入力の種類がない欄ではキーのまま渡す() {
        for (key in viaConnection) assertEquals(key.name, KeyRoute.RAW, route(key, typed = false))
    }

    @Test fun つながっていなければキーのまま渡す() {
        for (key in viaConnection) assertEquals(key.name, KeyRoute.RAW, route(key, connected = false))
    }

    @Test fun ほかのキーはキーのまま渡す() {
        assertEquals(KeyRoute.RAW, route(null))
        for (key in SpecialKey.entries - viaConnection) {
            assertEquals(key.name, KeyRoute.RAW, route(key))
        }
    }
}
