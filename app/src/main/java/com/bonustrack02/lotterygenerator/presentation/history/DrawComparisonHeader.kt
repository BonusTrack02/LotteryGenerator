package com.bonustrack02.lotterygenerator.presentation.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bonustrack02.lotterygenerator.R
import com.bonustrack02.lotterygenerator.ui.components.LotteryBall
import com.bonustrack02.lotterygenerator.ui.components.LazyListScrollIndicator
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawComparisonHeader(
    uiState: HistoryUiState,
    onSelectRound: (Int) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRoundPicker by remember { mutableStateOf(false) }
    val locale = LocalLocale.current.platformLocale
    val drawDateFormatter = remember(locale) {
        DateTimeFormatter.ofPattern(historyDatePattern(locale), locale)
    }
    val refreshDescription = stringResource(R.string.refresh_draw)

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.comparison_draw), style = MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        TextButton(
                            onClick = { showRoundPicker = true },
                            enabled = uiState.latestRound != null,
                        ) {
                            Text(
                                uiState.selectedRound?.let { stringResource(R.string.draw_round, it) }
                                    ?: stringResource(R.string.latest_draw),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = uiState.canRefreshDraws,
                        modifier = Modifier.semantics { contentDescription = refreshDescription },
                    ) {
                        if (uiState.isRefreshingDraws) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                        }
                    }
                }
                Text(
                    text = if (uiState.refreshCooldownSeconds > 0) {
                        stringResource(R.string.draw_refresh_available_in, uiState.refreshCooldownSeconds)
                    } else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.End).width(48.dp).heightIn(min = 16.dp),
                )
            }

            val draw = uiState.selectedDraw
            when {
                uiState.isLoadingDraw -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.draw_loading), style = MaterialTheme.typography.bodyMedium)
                }
                uiState.hasDrawError -> {
                    Text(stringResource(R.string.draw_load_error), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onRefresh, enabled = uiState.canRefreshDraws) {
                        Text(stringResource(R.string.draw_retry))
                    }
                }
                draw != null -> {
                    Text(
                        text = draw.drawDate.format(drawDateFormatter),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val ballSize = minOf(36.dp, (maxWidth - 40.dp) / 7)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top) {
                            draw.numbers.forEach { number ->
                                LotteryBall(number, Modifier.size(ballSize))
                            }
                            Text(
                                "+",
                                modifier = Modifier.heightIn(min = ballSize).padding(top = 6.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                LotteryBall(draw.bonusNumber, Modifier.size(ballSize))
                                Text(stringResource(R.string.bonus_number), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (uiState.isDrawFromCache) {
                        Text(
                            stringResource(
                                if (draw.round < (uiState.latestRound ?: draw.round)) R.string.draw_cached_history
                                else R.string.draw_cached
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                stringResource(R.string.comparison_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    val latestRound = uiState.latestRound
    if (showRoundPicker && latestRound != null) {
        var query by remember { mutableStateOf("") }
        val rounds = remember(latestRound, query) {
            (latestRound downTo 1).filter { query.isEmpty() || it.toString().contains(query) }
        }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (latestRound - (uiState.selectedRound ?: latestRound)).coerceAtLeast(0),
        )
        ModalBottomSheet(
            onDismissRequest = { showRoundPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.select_draw), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.search_draw)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
                Box(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
                    ) {
                        if (rounds.isEmpty()) {
                            item { Text(stringResource(R.string.draw_search_empty), Modifier.padding(vertical = 16.dp)) }
                        }
                        items(rounds, key = { it }) { round ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    onSelectRound(round)
                                    showRoundPicker = false
                                }.padding(vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(stringResource(R.string.draw_round, round), Modifier.weight(1f))
                                if (round == uiState.selectedRound) {
                                    Icon(Icons.Default.Check, contentDescription = stringResource(R.string.selected_draw))
                                }
                            }
                        }
                    }
                    LazyListScrollIndicator(
                        state = listState,
                        contentDescription = stringResource(R.string.draw_list_scroll_indicator),
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}
