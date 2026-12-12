package com.nuvio.tv.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavRailPlacementTest {
    @Test
    fun `four pages sit exactly where Nuvio puts them`() {
        val p = navRailPlacement(540.dp, 4)
        assertEquals(10.dp, p.gap)
        assertEquals(179.dp, p.top)
        assertEquals(42.dp, p.profileTop)
        assertFalse(p.overflows)
    }

    @Test
    fun `our eight pages fit full size with only the gap closing up`() {
        val p = navRailPlacement(540.dp, 8)
        assertEquals(4.dp, p.gap)
        assertEquals(84.dp, p.top)
        assertFalse(p.overflows)
    }

    @Test
    fun `the profile never touches the first page`() {
        for (n in 1..12) {
            val p = navRailPlacement(540.dp, n)
            assertTrue(p.profileTop + 52.dp <= p.top)
        }
    }

    @Test
    fun `more pages than fit are reported`() {
        assertTrue(navRailPlacement(540.dp, 9).overflows)
    }
}
