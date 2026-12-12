package com.bonustrack02.domain.model

import java.time.LocalDate

data class LotteryDraw(
    val round: Int,
    val drawDate: LocalDate,
    val numbers: List<Int>,
    val bonusNumber: Int,
) {
    init {
        require(round > 0)
        require(numbers.size == 6 && numbers.toSet().size == 6)
        require(numbers.all { it in 1..45 })
        require(bonusNumber in 1..45 && bonusNumber !in numbers)
    }

    fun compare(ticketNumbers: List<Int>): DrawComparison {
        val matches = ticketNumbers.toSet().intersect(numbers.toSet())
        val bonusMatched = bonusNumber in ticketNumbers
        val rank = when (matches.size) {
            6 -> 1
            5 -> if (bonusMatched) 2 else 3
            4 -> 4
            3 -> 5
            else -> null
        }
        return DrawComparison(matches, bonusMatched, rank)
    }
}

data class DrawComparison(
    val matchedNumbers: Set<Int>,
    val bonusMatched: Boolean,
    val rank: Int?,
)

data class LotteryDrawSnapshot(
    val draw: LotteryDraw,
    val isFromCache: Boolean,
)
