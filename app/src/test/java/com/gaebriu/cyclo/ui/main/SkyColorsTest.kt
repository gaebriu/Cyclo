package com.gaebriu.cyclo.ui.main

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** As faixas horárias do brilho do topo (Cyclo 3.2.7): cada uma de [início, fim[. */
class SkyColorsTest {
    private val deepNight = SkyColors(Color(0xFF04051A), Color(0xFF1B155B))
    private val sunrise = SkyColors(Color(0xFF300C3A), Color(0xFFD17F6F))
    private val lagoon = SkyColors(Color(0xFF213566), Color(0xFF67A8CA))
    private val bamboo = SkyColors(Color(0xFF003A44), Color(0xFF88B27E))
    private val dusk = SkyColors(Color(0xFF431238), Color(0xFFD47C73))
    private val twilight = SkyColors(Color(0xFF251144), Color(0xFFAF578B))
    private val night = SkyColors(Color(0xFF0C0F26), Color(0xFF645A8E))

    @Test
    fun bandEdges() {
        assertEquals(deepNight, skyColorsAt(0, 0))
        assertEquals(deepNight, skyColorsAt(5, 29))
        assertEquals(sunrise, skyColorsAt(5, 30))
        assertEquals(sunrise, skyColorsAt(6, 59))
        assertEquals(lagoon, skyColorsAt(7, 0))
        assertEquals(lagoon, skyColorsAt(11, 29))
        assertEquals(bamboo, skyColorsAt(11, 30))
        assertEquals(bamboo, skyColorsAt(16, 29))
        assertEquals(dusk, skyColorsAt(16, 30))
        assertEquals(dusk, skyColorsAt(18, 59))
        assertEquals(twilight, skyColorsAt(19, 0))
        assertEquals(twilight, skyColorsAt(20, 59))
        assertEquals(night, skyColorsAt(21, 0))
        assertEquals(night, skyColorsAt(23, 59))
    }
}
