package com.bonustrack02.lotterygenerator.presentation.history

import com.bonustrack02.domain.model.GenerationHistory
import com.bonustrack02.domain.model.LotteryDraw
import com.bonustrack02.domain.model.SortType
import androidx.annotation.StringRes

data class HistoryUiState(
    val histories: List<GenerationHistory> = emptyList(),
    val sortType: SortType = SortType.NEWEST,
    val isLoading: Boolean = false,
    @StringRes val messageResId: Int? = null,
    val shareRequest: GenerationHistory? = null,
    val isEditMode: Boolean = false,
    val selectedIds: Set<Int> = emptySet(),
    val latestRound: Int? = null,
    val selectedRound: Int? = null,
    val selectedDraw: LotteryDraw? = null,
    val isLoadingDraw: Boolean = false,
    val isRefreshingDraws: Boolean = false,
    val refreshCooldownSeconds: Int = 0,
    val isDrawFromCache: Boolean = false,
    val hasDrawError: Boolean = false,
) {
    val canRefreshDraws: Boolean
        get() = !isRefreshingDraws && !isLoadingDraw && refreshCooldownSeconds == 0
}
