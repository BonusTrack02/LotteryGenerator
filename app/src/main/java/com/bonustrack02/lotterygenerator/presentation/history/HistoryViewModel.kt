package com.bonustrack02.lotterygenerator.presentation.history

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bonustrack02.domain.model.SortType
import com.bonustrack02.domain.model.LotteryDrawSnapshot
import com.bonustrack02.domain.repository.LotteryDrawRepository
import com.bonustrack02.domain.usecase.DeleteGenerationHistoryUseCase
import com.bonustrack02.domain.usecase.GetAllGenerationHistoryUseCase
import com.bonustrack02.domain.usecase.SaveLotteryTicketImageUseCase
import com.bonustrack02.domain.usecase.ShareLotteryTicketImageUseCase
import com.bonustrack02.lotterygenerator.R
import com.bonustrack02.lotterygenerator.util.ElapsedRealtimeClock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val getAllGenerationHistoryUseCase: GetAllGenerationHistoryUseCase,
    private val deleteGenerationHistoryUseCase: DeleteGenerationHistoryUseCase,
    private val saveLotteryTicketImageUseCase: SaveLotteryTicketImageUseCase,
    private val shareLotteryTicketImageUseCase: ShareLotteryTicketImageUseCase,
    private val lotteryDrawRepository: LotteryDrawRepository,
    private val clock: ElapsedRealtimeClock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState = _uiState.asStateFlow()
    private var drawJob: Job? = null
    private var cooldownJob: Job? = null
    private var refreshAllowedAtMillis = 0L
    private var selectionVersion = 0L

    init {
        loadHistories()
    }

    fun refreshDraws() {
        updateRefreshCooldown()
        val state = _uiState.value
        if (!state.canRefreshDraws) return
        val followLatest = state.selectedRound == null || state.selectedRound == state.latestRound
        val refreshSelectionVersion = selectionVersion
        _uiState.update {
            it.copy(isRefreshingDraws = true, isLoadingDraw = it.selectedDraw == null, hasDrawError = false)
        }
        // Keep latest-result requests independent of round selection so changing rounds
        // cannot cancel a refresh and bypass its cooldown.
        viewModelScope.launch {
            var cooldownSeconds = 5
            try {
                val latest = lotteryDrawRepository.getLatestDraw()
                coroutineContext.ensureActive()
                val latestRound = maxOf(latest.draw.round, _uiState.value.latestRound ?: 0)
                _uiState.update { it.copy(latestRound = latestRound) }
                if (selectionVersion == refreshSelectionVersion) {
                    val round = if (followLatest) latestRound else state.selectedRound
                    val result = if (round == latest.draw.round) latest else lotteryDrawRepository.getDraw(round)
                    coroutineContext.ensureActive()
                    if (selectionVersion == refreshSelectionVersion) {
                        drawJob?.cancel()
                        _uiState.update {
                            it.copy(
                                selectedRound = round,
                                selectedDraw = result.draw,
                                isDrawFromCache = result.isFromCache,
                                isLoadingDraw = false,
                                hasDrawError = false,
                            )
                        }
                    }
                }
                // A cache-only fallback still allows comparison, but checking the server
                // again should be possible after the shorter failure delay.
                cooldownSeconds = if (latest.isFromCache) 5 else 60
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                coroutineContext.ensureActive()
                if (selectionVersion == refreshSelectionVersion) {
                    _uiState.update { it.copy(isLoadingDraw = false, hasDrawError = true) }
                }
            } finally {
                if (coroutineContext.isActive) {
                    startRefreshCooldown(cooldownSeconds)
                    _uiState.update { it.copy(isRefreshingDraws = false) }
                }
            }
        }
    }

    private fun startRefreshCooldown(seconds: Int) {
        cooldownJob?.cancel()
        refreshAllowedAtMillis = clock.nowMillis() + seconds * 1_000L
        updateRefreshCooldown()
        cooldownJob = viewModelScope.launch {
            while (_uiState.value.refreshCooldownSeconds > 0) {
                delay(1_000)
                updateRefreshCooldown()
            }
        }
    }

    private fun updateRefreshCooldown() {
        val remainingMillis = (refreshAllowedAtMillis - clock.nowMillis()).coerceAtLeast(0L)
        val seconds = ((remainingMillis + 999L) / 1_000L).toInt()
        _uiState.update { it.copy(refreshCooldownSeconds = seconds) }
    }

    fun selectRound(round: Int) {
        if (round !in 1..(_uiState.value.latestRound ?: 0)) return
        selectionVersion++
        _uiState.update { it.copy(selectedRound = round) }
        loadDraw { lotteryDrawRepository.getDraw(round) }
    }

    private fun loadDraw(
        request: suspend () -> LotteryDrawSnapshot,
    ) {
        drawJob?.cancel()
        _uiState.update {
            it.copy(isLoadingDraw = true, selectedDraw = null, hasDrawError = false, isDrawFromCache = false)
        }
        drawJob = viewModelScope.launch {
            try {
                val result = request()
                coroutineContext.ensureActive()
                _uiState.update {
                    it.copy(selectedDraw = result.draw, isDrawFromCache = result.isFromCache, isLoadingDraw = false)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                coroutineContext.ensureActive()
                _uiState.update { it.copy(isLoadingDraw = false, hasDrawError = true) }
            }
        }
    }

    fun deleteGenerationHistory(id: Int) {
        viewModelScope.launch {
            deleteGenerationHistoryUseCase(id)
        }
    }

    private fun loadHistories() {
        viewModelScope.launch {
            getAllGenerationHistoryUseCase().collect { originalList ->
                _uiState.update { currentState ->
                    val sortedList = when (currentState.sortType) {
                        SortType.NEWEST -> originalList.sortedByDescending { it.id }
                        SortType.OLDEST -> originalList.sortedBy { it.id }
                    }
                    currentState.copy(histories = sortedList)
                }
            }
        }
    }

    fun updateSortType(sortType: SortType) {
        _uiState.update { currentState ->
            val sortedList = when (sortType) {
                SortType.NEWEST -> currentState.histories.sortedByDescending { it.id }
                SortType.OLDEST -> currentState.histories.sortedBy { it.id }
            }
            currentState.copy(
                sortType = sortType,
                histories = sortedList
            )
        }
    }

    fun onShareClick(historyId: Int) {
        viewModelScope.launch {
            val history = _uiState.value.histories.find { it.id == historyId }

            if (history != null) {
                _uiState.update { it.copy(shareRequest = history) }
            } else {
                showErrorMessage(R.string.history_not_found_error)
            }
        }
    }

    fun processAndShareBitmap(bitmap: Bitmap, chooserTitle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val stream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                val byteArray = stream.toByteArray()
                stream.close()

                val fileName = "${Instant.now().epochSecond}_ticket"
                val uriString = saveLotteryTicketImageUseCase(fileName, byteArray)

                shareLotteryTicketImageUseCase(uriString, chooserTitle)

            } catch (e: Exception) {
                e.printStackTrace()
                showErrorMessage(R.string.share_error)
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    private fun showErrorMessage(@StringRes messageResId: Int) {
        _uiState.update { it.copy(messageResId = messageResId) }
    }

    fun onErrorMessageShown() {
        _uiState.update { it.copy(messageResId = null) }
    }

    fun onShareRequestConsumed() {
        _uiState.update { it.copy(shareRequest = null) }
    }

    fun enterEditMode(id: Int) {
        _uiState.update { it.copy(isEditMode = true, selectedIds = setOf(id)) }
    }

    fun exitEditMode() {
        _uiState.update { it.copy(isEditMode = false, selectedIds = emptySet()) }
    }

    fun toggleSelection(id: Int) {
        _uiState.update { state ->
            val selectedItem = if (state.selectedIds.contains(id)) {
                state.selectedIds - id
            } else {
                state.selectedIds + id
            }
            state.copy(selectedIds = selectedItem)
        }
    }

    fun toggleSelectAll() {
        _uiState.update { state ->
            if (state.selectedIds.size == state.histories.size) {
                state.copy(selectedIds = emptySet())
            } else {
                val allIds = state.histories.map { it.id }.toSet()
                state.copy(selectedIds = allIds)
            }
        }
    }

    fun deleteSelectedItems() {
        val idsToDelete = uiState.value.selectedIds.toList()
        if (idsToDelete.isEmpty()) return

        viewModelScope.launch {
            idsToDelete.forEach { id ->
                deleteGenerationHistoryUseCase(id)
            }

            exitEditMode()
        }
    }
}
