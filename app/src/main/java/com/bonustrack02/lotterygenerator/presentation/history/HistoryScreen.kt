package com.bonustrack02.lotterygenerator.presentation.history

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bonustrack02.domain.model.GenerationHistory
import com.bonustrack02.domain.model.LotteryDraw
import com.bonustrack02.domain.model.SortType
import com.bonustrack02.lotterygenerator.R
import com.bonustrack02.lotterygenerator.ui.components.LotteryBall
import com.bonustrack02.lotterygenerator.util.ShareUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = hiltViewModel(),
    onNavigateToPurchase: (historyId: Int?) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var previousSortType by remember { mutableStateOf(uiState.sortType) }
    val listState = rememberLazyListState()

    val context = LocalContext.current
    val compositionContext = rememberCompositionContext()
    val shareChooserTitle = stringResource(R.string.share_number_set_title)

    var showBottomSheet by remember { mutableStateOf(false) }
    var selectedHistoryId by remember { mutableStateOf<Int?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(viewModel) {
        viewModel.refreshDraws()
    }

    if (uiState.shareRequest != null) {
        val historyToShare = uiState.shareRequest!!

        LaunchedEffect(historyToShare) {
            val bitmap = ShareUtils.captureComposableAsBitmap(
                context = context,
                compositionContext = compositionContext
            ) {
                GeneratedTicketImage(
                    selectedNumbers = historyToShare.numbers,
                    timestamp = historyToShare.generationTimestamp
                )
            }

            viewModel.processAndShareBitmap(
                bitmap = bitmap,
                chooserTitle = shareChooserTitle
            )

            viewModel.onShareRequestConsumed()
        }
    }

    uiState.messageResId?.let { messageResId ->
        LaunchedEffect(messageResId) {
            Toast.makeText(context, messageResId, Toast.LENGTH_SHORT).show()
            viewModel.onErrorMessageShown()
        }
    }

    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }

    LaunchedEffect(uiState.sortType) {
        if (previousSortType != uiState.sortType) {
            listState.scrollToItem(0)
            previousSortType = uiState.sortType
        }
    }

    BackHandler(enabled = uiState.isEditMode) {
        viewModel.exitEditMode()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            if (uiState.isEditMode) {
                TopAppBar(
                    windowInsets = WindowInsets(0.dp),
                    title = { Text(stringResource(R.string.history_items_selected, uiState.selectedIds.size)) },
                    navigationIcon = {
                        IconButton(
                            onClick = { viewModel.exitEditMode() }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cancel))
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                viewModel.toggleSelectAll()
                            }
                        ) {
                            Text(if (uiState.selectedIds.size == uiState.histories.size) stringResource(R.string.history_deselect_all) else stringResource(R.string.history_select_all))
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (uiState.isEditMode && uiState.selectedIds.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        viewModel.deleteSelectedItems()
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (!uiState.isEditMode) {
                DrawComparisonHeader(
                    uiState = uiState,
                    onSelectRound = viewModel::selectRound,
                    onRefresh = viewModel::refreshDraws,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.my_generation_history), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.sortType == SortType.NEWEST,
                            onClick = { viewModel.updateSortType(SortType.NEWEST) },
                            label = { Text(stringResource(R.string.sort_newest)) },
                            leadingIcon = {
                                if (uiState.sortType == SortType.NEWEST) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )

                        FilterChip(
                            selected = uiState.sortType == SortType.OLDEST,
                            onClick = { viewModel.updateSortType(SortType.OLDEST) },
                            label = { Text(stringResource(R.string.sort_oldest)) },
                            leadingIcon = {
                                if (uiState.sortType == SortType.OLDEST) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                if (uiState.histories.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.history_empty),
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(
                    items = uiState.histories,
                    key = { it.id }
                ) { history ->
                    val isSelected = uiState.selectedIds.contains(history.id)

                    GenerationHistoryItem(
                        history = history,
                        isEditMode = uiState.isEditMode,
                        isSelected = isSelected,
                        comparisonDraw = uiState.selectedDraw,
                        onClick = {
                            if (uiState.isEditMode) {
                                viewModel.toggleSelection(history.id)
                            } else {
                                selectedHistoryId = history.id
                                showBottomSheet = true
                            }
                        },
                        onLongClick = {
                            if (!uiState.isEditMode) {
                                viewModel.enterEditMode(history.id)
                            }
                        },
                        modifier = Modifier.animateItem(
                            fadeOutSpec = tween(durationMillis = 150),
                            placementSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    )
                }
            }
        }
    }

    if (showBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onNavigateToPurchase(selectedHistoryId)
                            showBottomSheet = false
                        }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Web,
                        contentDescription = stringResource(R.string.go_to_purchase),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.go_to_purchase),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedHistoryId?.let { viewModel.onShareClick(it) }
                            showBottomSheet = false
                        }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_number_set_image),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.share_number_set_image),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selectedHistoryId?.let { id ->
                                viewModel.deleteGenerationHistory(id)
                            }
                            showBottomSheet = false
                        }
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.delete),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

@Composable
fun GenerationHistoryItem(
    history: GenerationHistory,
    isEditMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    comparisonDraw: LotteryDraw? = null,
) {
    val locale = LocalLocale.current.platformLocale
    val haptics = LocalHapticFeedback.current
    val cardShape = RoundedCornerShape(12.dp)
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val comparison = remember(history.numbers, comparisonDraw) { comparisonDraw?.compare(history.numbers) }

    Box(modifier = modifier) {
        Card(
            shape = cardShape,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 8.dp)
                .clip(cardShape)
                .combinedClickable(
                    onClick = {
                        onClick()
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                ),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            colors = CardDefaults.cardColors(containerColor = containerColor)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = history.generationTimestamp.toFormattedDateString(locale),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        history.numbers.forEach { number ->
                            val isMainMatch = comparison?.matchedNumbers?.contains(number) == true
                            val isBonusMatch = comparisonDraw?.bonusNumber == number
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                LotteryBall(
                                    number = number,
                                    modifier = if (isBonusMatch) Modifier.size(36.dp).border(
                                        2.dp, MaterialTheme.colorScheme.primary, CircleShape
                                    ) else Modifier.size(36.dp),
                                    isMuted = comparison != null && !isMainMatch && !isBonusMatch,
                                )
                                if (isBonusMatch) {
                                    Text(stringResource(R.string.bonus_number), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    if (comparison != null && comparisonDraw != null) {
                        Text(
                            text = stringResource(
                                if (comparison.bonusMatched) R.string.draw_comparison_with_bonus else R.string.draw_comparison,
                                comparison.matchedNumbers.size,
                            ),
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = comparison.rank?.let { stringResource(R.string.draw_rank_condition, it) }
                                ?: stringResource(R.string.draw_no_rank),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (comparison.rank != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (!isEditMode) {
                        Text(
                            stringResource(R.string.draw_comparison_pending),
                            modifier = Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
