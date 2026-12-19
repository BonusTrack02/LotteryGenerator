package com.bonustrack02.lotterygenerator.presentation.history

import androidx.lifecycle.ViewModelStore
import com.bonustrack02.domain.model.LotteryDraw
import com.bonustrack02.domain.model.LotteryDrawSnapshot
import com.bonustrack02.domain.repository.LotteryDrawRepository
import com.bonustrack02.domain.usecase.DeleteGenerationHistoryUseCase
import com.bonustrack02.domain.usecase.GetAllGenerationHistoryUseCase
import com.bonustrack02.domain.usecase.SaveLotteryTicketImageUseCase
import com.bonustrack02.domain.usecase.ShareLotteryTicketImageUseCase
import com.bonustrack02.lotterygenerator.util.ElapsedRealtimeClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryRefreshCooldownTest {
    private val scheduler = TestCoroutineScheduler()
    private val store = ViewModelStore()
    private val repository = FakeDrawRepository()
    private var elapsedTimeOffset = 0L
    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher(scheduler))
        val clock = mock(ElapsedRealtimeClock::class.java)
        `when`(clock.nowMillis()).thenAnswer { scheduler.currentTime + elapsedTimeOffset }
        val histories = mock(GetAllGenerationHistoryUseCase::class.java)
        `when`(histories()).thenReturn(flowOf(emptyList()))
        viewModel = HistoryViewModel(
            histories,
            mock(DeleteGenerationHistoryUseCase::class.java),
            mock(SaveLotteryTicketImageUseCase::class.java),
            mock(ShareLotteryTicketImageUseCase::class.java),
            repository,
            clock,
        )
        store.put("history", viewModel)
    }

    @After
    fun tearDown() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun successfulRefreshBlocksRequestsForExactlyOneMinute() = runTest(scheduler) {
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(60, viewModel.uiState.value.refreshCooldownSeconds)
        assertFalse(viewModel.uiState.value.canRefreshDraws)

        viewModel.refreshDraws()
        runCurrent()
        assertEquals(1, repository.latestRequests)
        advanceTimeBy(59_000)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.refreshCooldownSeconds)
        viewModel.refreshDraws()
        assertEquals(1, repository.latestRequests)

        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(viewModel.uiState.value.canRefreshDraws)
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(2, repository.latestRequests)
    }

    @Test
    fun failedRefreshAllowsRetryAfterFiveSeconds() = runTest(scheduler) {
        repository.failure = IllegalStateException("Offline")
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(5, viewModel.uiState.value.refreshCooldownSeconds)
        assertTrue(viewModel.uiState.value.hasDrawError)
        assertFalse(viewModel.uiState.value.isRefreshingDraws)

        advanceTimeBy(4_000)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.refreshCooldownSeconds)
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(1, repository.latestRequests)
        advanceTimeBy(1_000)
        runCurrent()
        repository.failure = null
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(2, repository.latestRequests)
        assertEquals(60, viewModel.uiState.value.refreshCooldownSeconds)
        assertFalse(viewModel.uiState.value.hasDrawError)
    }

    @Test
    fun cacheOnlyFallbackUsesFiveSecondRetryDelay() = runTest(scheduler) {
        repository.latest = repository.latest.copy(isFromCache = true)
        viewModel.refreshDraws()
        runCurrent()

        assertEquals(5, viewModel.uiState.value.refreshCooldownSeconds)
        assertEquals(1250, viewModel.uiState.value.selectedDraw?.round)
        assertTrue(viewModel.uiState.value.isDrawFromCache)
        assertFalse(viewModel.uiState.value.hasDrawError)
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(viewModel.uiState.value.canRefreshDraws)
    }

    @Test
    fun repeatedClicksWhileLoadingProduceOnlyOneRequest() = runTest(scheduler) {
        val pending = CompletableDeferred<LotteryDrawSnapshot>()
        repository.pending = pending
        viewModel.refreshDraws()
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(1, repository.latestRequests)
        assertTrue(viewModel.uiState.value.isRefreshingDraws)
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(1, repository.latestRequests)

        pending.complete(repository.latest)
        runCurrent()
        assertEquals(60, viewModel.uiState.value.refreshCooldownSeconds)
        assertFalse(viewModel.uiState.value.isRefreshingDraws)
    }

    @Test
    fun choosingAPastRoundDuringCooldownDoesNotResetTheTimer() = runTest(scheduler) {
        viewModel.refreshDraws()
        runCurrent()
        advanceTimeBy(10_000)
        runCurrent()
        viewModel.selectRound(1249)
        runCurrent()
        assertEquals(1249, viewModel.uiState.value.selectedDraw?.round)
        assertEquals(50, viewModel.uiState.value.refreshCooldownSeconds)
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(1, repository.latestRequests)
    }

    @Test
    fun refreshWithCachedPastSelectionStillUsesTheSuccessDelay() = runTest(scheduler) {
        viewModel.refreshDraws()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        viewModel.selectRound(1249)
        runCurrent()
        viewModel.refreshDraws()
        runCurrent()

        assertEquals(2, repository.latestRequests)
        assertEquals(1249, viewModel.uiState.value.selectedDraw?.round)
        assertTrue(viewModel.uiState.value.isDrawFromCache)
        assertEquals(60, viewModel.uiState.value.refreshCooldownSeconds)
    }

    @Test
    fun choosingARoundDuringRefreshDoesNotCancelOrBypassTheRequest() = runTest(scheduler) {
        viewModel.refreshDraws()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        val pending = CompletableDeferred<LotteryDrawSnapshot>()
        repository.pending = pending
        viewModel.refreshDraws()
        runCurrent()
        viewModel.selectRound(1249)
        runCurrent()
        viewModel.refreshDraws()
        runCurrent()
        assertEquals(2, repository.latestRequests)
        assertTrue(viewModel.uiState.value.isRefreshingDraws)
        assertEquals(1249, viewModel.uiState.value.selectedDraw?.round)

        pending.complete(repository.latest.copy(draw = repository.latest.draw.copy(round = 1251)))
        runCurrent()
        assertEquals(1251, viewModel.uiState.value.latestRound)
        assertEquals(1249, viewModel.uiState.value.selectedDraw?.round)
        assertEquals(60, viewModel.uiState.value.refreshCooldownSeconds)
    }

    @Test
    fun countdownCatchesUpWhenElapsedTimeAdvancesWhileAppIsIdle() = runTest(scheduler) {
        viewModel.refreshDraws()
        runCurrent()
        elapsedTimeOffset = 60_000
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(0, viewModel.uiState.value.refreshCooldownSeconds)
        assertTrue(viewModel.uiState.value.canRefreshDraws)
    }

    private class FakeDrawRepository : LotteryDrawRepository {
        var latest = LotteryDrawSnapshot(
            LotteryDraw(1250, LocalDate.of(2026, 11, 14), listOf(1, 5, 18, 23, 27, 28), 8),
            isFromCache = false,
        )
        var latestRequests = 0
        var failure: Exception? = null
        var pending: CompletableDeferred<LotteryDrawSnapshot>? = null

        override suspend fun getLatestDraw(): LotteryDrawSnapshot {
            latestRequests++
            failure?.let { throw it }
            return pending?.await() ?: latest
        }

        override suspend fun getDraw(round: Int): LotteryDrawSnapshot =
            latest.copy(draw = latest.draw.copy(round = round), isFromCache = true)
    }
}
