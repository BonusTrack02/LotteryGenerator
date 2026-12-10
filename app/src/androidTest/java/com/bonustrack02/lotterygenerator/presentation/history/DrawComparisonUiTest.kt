package com.bonustrack02.lotterygenerator.presentation.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.bonustrack02.domain.model.GenerationHistory
import com.bonustrack02.domain.model.LotteryDraw
import com.bonustrack02.lotterygenerator.R
import com.bonustrack02.lotterygenerator.ui.theme.LotteryGeneratorTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate

class DrawComparisonUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val latest = LotteryDraw(1250, LocalDate.of(2026, 11, 14), listOf(1, 5, 18, 23, 27, 28), 8)
    private val past = LotteryDraw(1249, LocalDate.of(2026, 11, 7), listOf(2, 11, 16, 25, 34, 35), 14)
    private val histories = listOf(
        GenerationHistory(1, listOf(1, 5, 8, 18, 23, 27), 1794916800),
        GenerationHistory(2, listOf(2, 11, 16, 25, 34, 35), 1794916800),
    )

    @Test
    fun selectingADrawChangesTheComparisonForEveryRecord() {
        var draw by mutableStateOf(latest)
        compose.setContent {
            LotteryGeneratorTheme(dynamicColor = false) {
                Surface {
                    Column(Modifier.width(320.dp)) {
                        DrawComparisonHeader(
                            HistoryUiState(latestRound = latest.round, selectedRound = draw.round, selectedDraw = draw),
                            onSelectRound = { draw = past },
                            onRefresh = {},
                        )
                        histories.forEach { history ->
                            GenerationHistoryItem(history, false, false, {}, {}, comparisonDraw = draw)
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.draw_rank_condition, 2)).assertIsDisplayed()
        saveScreenshot("history-draw-comparison.png")
        compose.onNodeWithText(context.getString(R.string.draw_round, latest.round)).performClick()
        compose.onNodeWithText(context.getString(R.string.search_draw)).performTextInput(past.round.toString())
        compose.onNodeWithText(context.getString(R.string.draw_round, past.round)).performClick()
        compose.onAllNodesWithText("${past.round}", substring = true).assertCountEquals(1)
        compose.onAllNodesWithText("${latest.round}", substring = true).assertCountEquals(0)
        compose.onNodeWithText(context.getString(R.string.draw_rank_condition, 1)).assertIsDisplayed()
    }

    @Test
    fun scrollIndicatorTracksTheListWithoutControlsAndHidesForShortSearchResults() {
        var selectedRound by mutableStateOf(latest.round)
        compose.setContent {
            LotteryGeneratorTheme(dynamicColor = false) {
                DrawComparisonHeader(
                    HistoryUiState(latestRound = latest.round, selectedRound = selectedRound, selectedDraw = latest),
                    onSelectRound = { selectedRound = it },
                    onRefresh = {},
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.draw_round, latest.round)).performClick()
        val scrollIndicator = compose.onNodeWithContentDescription(context.getString(R.string.draw_list_scroll_indicator))
        scrollIndicator.assertIsDisplayed()
        scrollIndicator.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetProgress))
        scrollIndicator.assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        val bitmap = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(context.cacheDir, "draw-picker-scrollbar.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNode(hasScrollAction()).performScrollToIndex(latest.round - 1)
        org.junit.Assert.assertTrue(
            scrollIndicator.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current > 0.9f
        )
        compose.onNodeWithText(context.getString(R.string.draw_round, 1)).assertIsDisplayed().performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, selectedRound) }
        compose.onNodeWithText(context.getString(R.string.draw_round, 1)).performClick()
        compose.onNodeWithText(context.getString(R.string.search_draw)).performTextInput(latest.round.toString())
        scrollIndicator.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.draw_round, latest.round)).assertIsDisplayed().performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(latest.round, selectedRound) }
    }

    @Test
    fun refreshCountdownDisablesBothButtonsAndKeepsRoundSelectionAvailable() {
        var state by mutableStateOf(
            HistoryUiState(
                latestRound = latest.round,
                selectedRound = latest.round,
                selectedDraw = latest,
                refreshCooldownSeconds = 60,
            )
        )
        var refreshRequests = 0
        compose.setContent {
            LotteryGeneratorTheme(dynamicColor = false) {
                Surface {
                    DrawComparisonHeader(
                        state,
                        onSelectRound = { state = state.copy(selectedRound = it, selectedDraw = past) },
                        onRefresh = { refreshRequests++ },
                        modifier = Modifier.width(320.dp),
                    )
                }
            }
        }
        val refresh = compose.onNodeWithContentDescription(context.getString(R.string.refresh_draw))
        refresh.assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.draw_refresh_available_in, 60)).assertIsDisplayed()
        saveScreenshot("history-refresh-cooldown.png")
        compose.runOnIdle { state = state.copy(refreshCooldownSeconds = 59) }
        compose.onNodeWithText(context.getString(R.string.draw_refresh_available_in, 59)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.draw_round, latest.round)).performClick()
        compose.onNodeWithText(context.getString(R.string.search_draw)).performTextInput(past.round.toString())
        compose.onNodeWithText(context.getString(R.string.draw_round, past.round)).performClick()
        compose.onNodeWithText(context.getString(R.string.draw_round, past.round)).assertIsDisplayed()
        refresh.assertIsNotEnabled()

        compose.runOnIdle { state = state.copy(hasDrawError = true, selectedDraw = null, refreshCooldownSeconds = 5) }
        val retry = compose.onNodeWithText(context.getString(R.string.draw_retry))
        retry.assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.draw_refresh_available_in, 5)).assertIsDisplayed()
        compose.runOnIdle { state = state.copy(refreshCooldownSeconds = 0) }
        compose.onNodeWithText(context.getString(R.string.draw_refresh_available_in, 5)).assertDoesNotExist()
        retry.assertIsEnabled().performClick()
        refresh.assertIsEnabled().performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(2, refreshRequests) }
    }

    @Test
    fun unavailableDrawDoesNotShowAnUnmatchedResult() {
        compose.setContent {
            MaterialTheme {
                Column {
                    DrawComparisonHeader(HistoryUiState(hasDrawError = true), {}, {})
                    GenerationHistoryItem(histories.first(), false, false, {}, {})
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.draw_load_error)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.draw_comparison_pending)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.draw_no_rank)).assertDoesNotExist()
    }

    @Test
    fun cachedDrawClearlyShowsThatNewerResultsMayExist() {
        compose.setContent {
            MaterialTheme {
                DrawComparisonHeader(
                    HistoryUiState(latestRound = latest.round, selectedRound = latest.round, selectedDraw = latest, isDrawFromCache = true),
                    {}, {},
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.draw_cached)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.refresh_draw)).assertIsDisplayed()
    }

    private fun saveScreenshot(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(context.cacheDir, name).outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
