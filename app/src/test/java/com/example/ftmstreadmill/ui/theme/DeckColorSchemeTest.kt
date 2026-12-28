package com.example.ftmstreadmill.ui.theme

import androidx.compose.material3.contentColorFor
import org.junit.Assert.assertEquals
import org.junit.Test

class DeckColorSchemeTest {
    /** Cards and sheets take their text color from their background, so every surface must lead to primary text. */
    @Test fun textOnEverySurfaceIsPrimary() {
        listOf(true, false).forEach { dark ->
            val c = deckColorScheme(dark)
            mapOf(
                "surface" to c.surface,
                "lowest" to c.surfaceContainerLowest,
                "low" to c.surfaceContainerLow,
                "container" to c.surfaceContainer,
                "high" to c.surfaceContainerHigh,
                "highest" to c.surfaceContainerHighest,
            ).forEach { (name, background) ->
                assertEquals("$name dark=$dark", c.onSurface, c.contentColorFor(background))
            }
        }
    }
}
