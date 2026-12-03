package com.sidd.upnext.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextContrastTest {
    private val light = 0xF6F6F7
    private val dark = 0x1F1F21

    @Test
    fun calendarColorsReadInBothModes() {
        for(color in listOf(0x9FC6E7, 0x039BE5, 0x33B679, 0xF6BF26, 0xD50000, 0x1A237E)) {
            val onLight = TextContrast.readable(color, light)
            val onDark = TextContrast.readable(color, dark)
            assertTrue("%06X on light".format(color), TextContrast.ratio(onLight, light) >= 4.5)
            assertTrue("%06X on dark".format(color), TextContrast.ratio(onDark, dark) >= 4.5)
            assertTrue("%06X only darkens on light".format(color), TextContrast.luminance(onLight) <= TextContrast.luminance(color))
            assertTrue("%06X only lightens on dark".format(color), TextContrast.luminance(onDark) >= TextContrast.luminance(color))
        }
    }

    @Test
    fun colorsThatAlreadyReadAreLeftAlone() {
        assertEquals("a pale blue reads on dark", 0x9FC6E7, TextContrast.readable(0xFF9FC6E7.toInt(), dark))
        assertTrue("but is darkened on light", TextContrast.readable(0x9FC6E7, light) != 0x9FC6E7)
        assertEquals(0x1C1C1E, TextContrast.readable(0x1C1C1E, light))
    }
}
