package com.nuvio.tv.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTextSizeTest {
    @Test
    fun `default leaves the TV size alone`() = assertEquals(0.85f, AppTextSize.scale(0.85f, 100), 0.001f)

    @Test
    fun `size applies on top of the limited TV size`() = assertEquals(1.15f * 1.2f, AppTextSize.scale(2f, 120), 0.001f)
}
