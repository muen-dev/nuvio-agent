package com.nuvio.tv

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernMenuPlacementTest {
    @Test
    fun `few pages keep Nuvio's spacing`() {
        val p = modernMenuPlacement(400.dp, 5)
        assertEquals(10f, p.itemPadding.value, 0.01f)
        assertEquals(6f, p.gap.value, 0.01f)
        assertEquals(12f, p.raise.value, 0.01f)
    }

    @Test
    fun `eight pages fill the room without shrinking`() {
        val p = modernMenuPlacement(400.dp, 8)
        val height = (34f + p.itemPadding.value * 2) * 8 + p.gap.value * 7
        assertFalse(p.overflows)
        assertEquals(400f, height, 0.1f)
    }

    @Test
    fun `too many pages overflow`() = assertTrue(modernMenuPlacement(400.dp, 11).overflows)
}
