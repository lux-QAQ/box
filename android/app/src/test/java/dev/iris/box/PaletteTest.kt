package dev.iris.box

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class PaletteTest {
    @Test
    fun lightAndDarkTextContrast() {
        fun checkContrast(text: Color, surface: Color) {
            val a = text.luminance()
            val b = surface.luminance()
            assertTrue((maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 4.5f)
        }
        for (ink in Ink.entries) for (night in listOf(false, true)) {
            val c = tones(ink.ordinal, night)
            checkContrast(c.onSurface, c.surface)
            checkContrast(c.onSurfaceVariant, c.surfaceContainerHigh)
            checkContrast(c.onPrimary, c.primary)
            checkContrast(c.onPrimaryContainer, c.primaryContainer)
            checkContrast(c.onPrimaryContainer, c.surfaceContainerHigh)
            checkContrast(c.primary, c.surfaceContainerLowest)
        }
        assertEquals(Ink.Pine.light, tones(defaultPalette, false))
        assertEquals(Ink.Pine.dark, tones(-1, true))
    }
}
