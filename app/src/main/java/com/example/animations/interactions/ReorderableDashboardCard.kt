package com.example.animations.interactions

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.PrimaryPurple
import kotlin.math.roundToInt

/**
 * Wraps a Home dashboard card with Long-Press Edit Mode, subtle lift/scale + purple glow,
 * vertical drag-and-drop repositioning with spring drop snap, and accessible Move Up / Move Down
 * controls persisted to DataStore.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReorderableDashboardCard(
    cardTitle: String,
    isEditMode: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    hapticsEnabled: Boolean,
    reduceMotion: Boolean,
    onEnterEditMode: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (isHighlighted: Boolean) -> Unit
) {
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }
    var rawDragOffsetY by remember { mutableFloatStateOf(0f) }

    val animatedOffsetY by animateFloatAsState(
        targetValue = if (isDragging) rawDragOffsetY else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "drag_snap_offset"
    )
    val cardScale by animateFloatAsState(
        targetValue = when {
            reduceMotion -> 1f
            isDragging -> 1.035f
            isEditMode -> 1.015f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "card_edit_scale"
    )
    val liftPadding by animateDpAsState(
        targetValue = if (isDragging) 4.dp else 0.dp,
        label = "card_lift"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
            .scale(cardScale)
            .padding(vertical = liftPadding)
            .combinedClickable(
                onClick = {},
                onLongClick = {
                    if (hapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onEnterEditMode()
                }
            )
            .pointerInput(isEditMode, canMoveUp, canMoveDown) {
                if (!isEditMode) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        isDragging = true
                        rawDragOffsetY = 0f
                        if (hapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                    },
                    onDragEnd = {
                        when {
                            rawDragOffsetY < -90f && canMoveUp -> onMoveUp()
                            rawDragOffsetY > 90f && canMoveDown -> onMoveDown()
                        }
                        isDragging = false
                        rawDragOffsetY = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        rawDragOffsetY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        rawDragOffsetY = (rawDragOffsetY + dragAmount.y).coerceIn(-180f, 180f)
                    }
                )
            }
    ) {
        AnimatedVisibility(visible = isEditMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "Reorder $cardTitle",
                        tint = AccentLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = cardTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentLavender
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onMoveUp()
                        },
                        enabled = canMoveUp
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Move $cardTitle up",
                            tint = if (canMoveUp) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onMoveDown()
                        },
                        enabled = canMoveDown
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Move $cardTitle down",
                            tint = if (canMoveDown) PrimaryPurple else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            content(isEditMode || isDragging)
        }
    }
}
