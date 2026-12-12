package com.bonustrack02.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LotteryDrawTest {
    private val draw = LotteryDraw(1, LocalDate.of(2002, 12, 7), listOf(1, 2, 3, 4, 5, 6), 7)

    @Test
    fun sixMainNumbersMeetFirstRank() {
        val result = draw.compare(listOf(6, 5, 4, 3, 2, 1))
        assertEquals(1, result.rank)
        assertEquals(draw.numbers.toSet(), result.matchedNumbers)
        assertFalse(result.bonusMatched)
    }

    @Test
    fun bonusDistinguishesSecondAndThirdRanks() {
        val second = draw.compare(listOf(1, 2, 3, 4, 5, 7))
        assertEquals(2, second.rank)
        assertEquals(5, second.matchedNumbers.size)
        assertTrue(second.bonusMatched)
        assertEquals(3, draw.compare(listOf(1, 2, 3, 4, 5, 8)).rank)
    }

    @Test
    fun fourAndThreeMainMatchesMeetFourthAndFifthRanks() {
        assertEquals(4, draw.compare(listOf(1, 2, 3, 4, 8, 9)).rank)
        assertEquals(5, draw.compare(listOf(1, 2, 3, 8, 9, 10)).rank)
    }

    @Test
    fun bonusDoesNotCountAsAMainMatchOrUpgradeOtherRanks() {
        assertEquals(4, draw.compare(listOf(1, 2, 3, 4, 7, 8)).rank)
        assertEquals(5, draw.compare(listOf(1, 2, 3, 7, 8, 9)).rank)
        val result = draw.compare(listOf(1, 2, 7, 8, 9, 10))
        assertEquals(setOf(1, 2), result.matchedNumbers)
        assertTrue(result.bonusMatched)
        assertNull(result.rank)
    }

    @Test
    fun zeroMatchesDoesNotMeetAnyRank() {
        val result = draw.compare(listOf(10, 11, 12, 13, 14, 15))
        assertTrue(result.matchedNumbers.isEmpty())
        assertFalse(result.bonusMatched)
        assertNull(result.rank)
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateMainNumbersAreRejected() {
        draw.copy(numbers = listOf(1, 1, 2, 3, 4, 5))
    }

    @Test(expected = IllegalArgumentException::class)
    fun bonusOverlappingMainNumbersIsRejected() {
        draw.copy(bonusNumber = 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun numberOutsideLottoRangeIsRejected() {
        draw.copy(numbers = listOf(1, 2, 3, 4, 5, 46))
    }
}
