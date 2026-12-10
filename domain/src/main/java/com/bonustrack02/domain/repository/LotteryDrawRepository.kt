package com.bonustrack02.domain.repository

import com.bonustrack02.domain.model.LotteryDrawSnapshot

interface LotteryDrawRepository {
    suspend fun getLatestDraw(): LotteryDrawSnapshot
    suspend fun getDraw(round: Int): LotteryDrawSnapshot
}
