package com.example.ftmstreadmill.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareWidthTest {
    @Test fun equalSharesWhenEveryLabelFits() = assertEquals(listOf(100, 100, 100), shareWidth(300, listOf(40, 90, 60)))

    @Test fun longLabelGrowsAndOthersShareTheRest() = assertEquals(listOf(80, 60), shareWidth(140, listOf(80, 50)))

    @Test fun shrinksInProportionWhenNothingFits() = assertEquals(listOf(50, 50), shareWidth(100, listOf(100, 100)))

    @Test fun roundingLeftoversGoToTheLastOption() = assertEquals(listOf(33, 33, 34), shareWidth(100, listOf(10, 10, 10)))

    @Test fun emptyHasNoWidths() = assertEquals(emptyList<Int>(), shareWidth(100, emptyList()))
}
