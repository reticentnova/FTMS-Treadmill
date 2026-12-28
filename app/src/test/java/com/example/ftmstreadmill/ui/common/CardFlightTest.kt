package com.example.ftmstreadmill.ui.common

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardFlightTest {
    @Test
    fun aTextThatBreaksTheSameWayTravelsLineByLine() {
        assertEquals(listOf(TextRange(0, 20), TextRange(20, 38)), sharedRuns(listOf(20, 38), listOf(20, 38), shared = 38, cutOff = false))
    }

    @Test
    fun aLineThatIsSplitOnOneSideTravelsInTwoPieces() {
        assertEquals(listOf(TextRange(0, 12), TextRange(12, 25)), sharedRuns(listOf(25), listOf(12, 25), shared = 25, cutOff = false))
        // What the card then has on a line of its own would run across the piece that moves up.
        assertEquals(listOf(TextRange(0, 10), TextRange(10, 12)), sharedRuns(listOf(12, 25), listOf(10, 25), shared = 25, cutOff = false))
    }

    @Test
    fun onlyWhatBothSidesShowTravels() {
        // The card cuts the name off after 14 characters; the screen shows all of it.
        val shared = sharedLength("Long hills and recovery", 14, "Long hills and recovery", 23)
        assertEquals(14, shared)
        assertEquals(listOf(TextRange(0, 14)), sharedRuns(listOf(23), listOf(23), shared, cutOff = true))
        // A small card shows only the length.
        assertEquals(6, sharedLength("30 min", 6, "30 min   7 intervals", 20))
        assertEquals(0, sharedLength("", 0, "30 min", 6))
        assertEquals(emptyList<TextRange>(), sharedRuns(emptyList(), listOf(6), shared = 0, cutOff = false))
    }

    @Test
    fun wordsThatWouldCrossOthersStayBehind() {
        // "Long hills and r…" on the card, "Long hills and" and "recovery" on the screen.
        assertEquals(listOf(TextRange(0, 15)), sharedRuns(listOf(23), listOf(15, 23), shared = 16, cutOff = true))
        // The card has no room for a word that is on the screen's first line.
        assertEquals(listOf(TextRange(0, 11)), sharedRuns(listOf(11, 23), listOf(15, 23), shared = 23, cutOff = false))
        // Both break at the same places.
        assertEquals(listOf(TextRange(0, 15), TextRange(15, 20)), sharedRuns(listOf(15, 23), listOf(15, 23), shared = 20, cutOff = true))
    }

    @Test
    fun theCardsOwnThingsAreGoneBeforeTheScreensAppear() {
        assertEquals(1f, cardOnly(gone = 1f), 0f)
        assertEquals(0f, screenOnly(gone = 1f), 0f)
        assertEquals(0f, cardOnly(gone = 0f), 0f)
        assertEquals(1f, screenOnly(gone = 0f), 0f)
        for (i in 0..100) assertTrue(cardOnly(i / 100f) == 0f || screenOnly(i / 100f) == 0f)
    }

    @Test
    fun aWordThatChangesLinesNeverCutsAcrossTheLineAboveIt() {
        assertEquals(0f, alongLine(gone = 0f), 0f)
        assertEquals(1f, acrossLines(gone = 1f), 0f)
        for (i in 0..100) assertTrue(alongLine(i / 100f) == 1f || acrossLines(i / 100f) == 0f)
    }
}
