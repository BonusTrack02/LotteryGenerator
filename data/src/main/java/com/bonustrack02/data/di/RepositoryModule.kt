package com.bonustrack02.data.di

import com.bonustrack02.data.repository.AlarmRepositoryImpl
import com.bonustrack02.data.repository.LotteryDrawRepositoryImpl
import com.bonustrack02.domain.repository.AlarmRepository
import com.bonustrack02.domain.repository.LotteryDrawRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindLotteryDrawRepository(
        lotteryDrawRepositoryImpl: LotteryDrawRepositoryImpl
    ): LotteryDrawRepository

    @Binds
    @Singleton
    abstract fun bindAlarmRepository(
        alarmRepositoryImpl: AlarmRepositoryImpl
    ): AlarmRepository
}
