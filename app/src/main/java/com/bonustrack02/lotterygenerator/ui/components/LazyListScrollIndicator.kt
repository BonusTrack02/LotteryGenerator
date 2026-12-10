package com.bonustrack02.lotterygenerator.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollIndicatorState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun LazyListScrollIndicator(
    state: LazyListState,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    if (!state.canScrollBackward && !state.canScrollForward) return
    val indicator = state.scrollIndicatorState ?: return
    val minimumThumbHeight = with(LocalDensity.current) { 32.dp.toPx() }
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Box(modifier) {
        Canvas(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(3.dp)
                .semantics {
                    this.contentDescription = contentDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(indicator.scrollFraction(), 0f..1f)
                }
        ) {
            val barWidth = size.width
            val left = (size.width - barWidth) / 2
            val thumbHeight = indicator.thumbHeight(size.height, minimumThumbHeight)
            val thumbTop = indicator.scrollFraction() * (size.height - thumbHeight)
            val corners = CornerRadius(barWidth / 2)
            drawRoundRect(trackColor, Offset(left, 0f), Size(barWidth, size.height), corners)
            drawRoundRect(thumbColor, Offset(left, thumbTop), Size(barWidth, thumbHeight), corners)
        }
    }
}

private fun ScrollIndicatorState.scrollFraction(): Float =
    (scrollOffset.toFloat() / (contentSize - viewportSize).coerceAtLeast(1)).coerceIn(0f, 1f)

private fun ScrollIndicatorState.thumbHeight(trackHeight: Float, minimum: Float): Float =
    (trackHeight * viewportSize / contentSize.coerceAtLeast(1))
        .coerceIn(minOf(minimum, trackHeight), trackHeight)
