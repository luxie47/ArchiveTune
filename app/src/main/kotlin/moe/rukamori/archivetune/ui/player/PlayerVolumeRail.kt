/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.EnableHapticFeedbackKey
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
internal fun PlayerVolumeRail(
    controller: DeviceMusicVolumeController,
    contentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    trackHeight: Dp = 128.dp,
) {
    val haptic = LocalHapticFeedback.current
    val (enableHapticFeedback) = rememberPreference(EnableHapticFeedbackKey, true)
    val density = LocalDensity.current

    val systemVolume = controller.volumeFraction.coerceIn(0f, 1f)
    var lastNonZeroVolume by remember {
        mutableFloatStateOf(systemVolume.takeIf { it > 0.01f } ?: 0.5f)
    }
    var isDragging by remember { mutableStateOf(false) }
    var dragVolume by remember { mutableFloatStateOf(systemVolume) }
    var lastSentVolume by remember { mutableFloatStateOf(systemVolume) }

    LaunchedEffect(systemVolume, isDragging) {
        if (!isDragging) {
            dragVolume = systemVolume
            lastSentVolume = systemVolume
        }
        if (systemVolume > 0.01f) {
            lastNonZeroVolume = systemVolume
        }
    }

    val displayedVolume = if (isDragging) dragVolume else systemVolume
    val animatedFill by animateFloatAsState(
        targetValue = displayedVolume,
        animationSpec = tween(durationMillis = if (isDragging) 0 else 120),
        label = "volumeRailFill",
    )
    val isMuted = displayedVolume <= 0.01f
    val volumePercent = (displayedVolume * 100f).roundToInt().coerceIn(0, 100)
    val volumePercentLabel = stringResource(R.string.volume_level_percent, volumePercent)
    val muteActionLabel = stringResource(if (isMuted) R.string.volume_unmute else R.string.volume_mute)

    val isDarkSurface = contentColor.luminance() > 0.5f
    val borderColor = contentColor.copy(alpha = if (isDarkSurface) 0.16f else 0.12f)
    val inactiveTrackColor = contentColor.copy(alpha = if (isDarkSurface) 0.24f else 0.20f)
    val thumbRadiusPx = with(density) { 6.dp.toPx() }
    val trackWidthPx = with(density) { 5.dp.toPx() }

    val latestController by rememberUpdatedState(controller)
    val latestEnableHaptic by rememberUpdatedState(enableHapticFeedback)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        AnimatedVisibility(
            visible = isDragging,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier.border(1.dp, borderColor, CircleShape),
            ) {
                Text(
                    text = volumePercentLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
                Modifier
                    .width(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(containerColor)
                    .border(1.dp, borderColor, RoundedCornerShape(19.dp))
                    .padding(vertical = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .width(30.dp)
                        .height(trackHeight)
                        .semantics {
                            contentDescription = volumePercentLabel
                            stateDescription = volumePercentLabel
                            progressBarRangeInfo = ProgressBarRangeInfo(displayedVolume, 0f..1f)
                            setProgress { target ->
                                val clamped = target.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: return@setProgress false
                                if (clamped > 0.01f) lastNonZeroVolume = clamped
                                latestController.setVolumeFraction(clamped)
                                true
                            }
                        }.pointerInput(thumbRadiusPx) {
                            detectTapGestures { offset ->
                                val usableHeight = (size.height - thumbRadiusPx * 2f).coerceAtLeast(1f)
                                val fraction =
                                    (1f - ((offset.y - thumbRadiusPx) / usableHeight)).coerceIn(0f, 1f)
                                if (fraction > 0.01f) lastNonZeroVolume = fraction
                                dragVolume = fraction
                                lastSentVolume = fraction
                                latestController.setVolumeFraction(fraction)
                            }
                        }.pointerInput(thumbRadiusPx) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    isDragging = true
                                    val usableHeight = (size.height - thumbRadiusPx * 2f).coerceAtLeast(1f)
                                    val fraction =
                                        (1f - ((offset.y - thumbRadiusPx) / usableHeight)).coerceIn(0f, 1f)
                                    dragVolume = fraction
                                    if (fraction > 0.01f) lastNonZeroVolume = fraction
                                    lastSentVolume = fraction
                                    latestController.setVolumeFraction(fraction)
                                },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val usableHeight = (size.height - thumbRadiusPx * 2f).coerceAtLeast(1f)
                                    val fraction =
                                        (1f - ((change.position.y - thumbRadiusPx) / usableHeight)).coerceIn(0f, 1f)
                                    dragVolume = fraction
                                    if (fraction > 0.01f) lastNonZeroVolume = fraction
                                    if (abs(fraction - lastSentVolume) >= 0.01f || fraction == 0f || fraction == 1f) {
                                        lastSentVolume = fraction
                                        latestController.setVolumeFraction(fraction)
                                    }
                                },
                                onDragEnd = {
                                    latestController.setVolumeFraction(dragVolume)
                                    isDragging = false
                                },
                                onDragCancel = {
                                    latestController.setVolumeFraction(dragVolume)
                                    isDragging = false
                                },
                            )
                        },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerX = size.width / 2f
                    val topY = thumbRadiusPx
                    val bottomY = (size.height - thumbRadiusPx).coerceAtLeast(topY + 1f)
                    val usableHeight = bottomY - topY
                    val cornerRadius = CornerRadius(trackWidthPx / 2f, trackWidthPx / 2f)

                    drawRoundRect(
                        color = inactiveTrackColor,
                        topLeft = Offset(centerX - trackWidthPx / 2f, topY),
                        size = Size(trackWidthPx, usableHeight),
                        cornerRadius = cornerRadius,
                    )

                    val clampedFill = animatedFill.coerceIn(0f, 1f)
                    val thumbY = bottomY - usableHeight * clampedFill
                    if (clampedFill > 0.005f) {
                        drawRoundRect(
                            color = contentColor,
                            topLeft = Offset(centerX - trackWidthPx / 2f, thumbY),
                            size = Size(trackWidthPx, (bottomY - thumbY).coerceAtLeast(0f)),
                            cornerRadius = cornerRadius,
                        )
                    }

                    drawCircle(
                        color = contentColor,
                        radius = if (isDragging) thumbRadiusPx * 1.15f else thumbRadiusPx,
                        center = Offset(centerX, thumbY),
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = muteActionLabel,
                            onClick = {
                                if (latestEnableHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                }
                                if (isMuted) {
                                    val restore = lastNonZeroVolume.coerceIn(0.05f, 1f)
                                    dragVolume = restore
                                    lastSentVolume = restore
                                    latestController.setVolumeFraction(restore)
                                } else {
                                    lastNonZeroVolume = displayedVolume.coerceIn(0.05f, 1f)
                                    dragVolume = 0f
                                    lastSentVolume = 0f
                                    latestController.setVolumeFraction(0f)
                                }
                            },
                        ),
            ) {
                Icon(
                    painter = painterResource(if (isMuted) R.drawable.volume_off else R.drawable.volume_up),
                    contentDescription = muteActionLabel,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
