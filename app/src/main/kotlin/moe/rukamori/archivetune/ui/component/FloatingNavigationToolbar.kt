/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.component

import android.os.SystemClock
import android.view.ViewConfiguration
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarArrangement
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.FloatingBarJunctionCornerRadius
import moe.rukamori.archivetune.constants.FloatingBarOuterCornerRadius
import moe.rukamori.archivetune.constants.FloatingBarStandaloneCornerRadius
import moe.rukamori.archivetune.constants.NavigationBarBackgroundStyle
import moe.rukamori.archivetune.constants.NavigationBarHeight
import moe.rukamori.archivetune.constants.NavigationBarMaxWidth
import moe.rukamori.archivetune.constants.NavigationBarMode
import moe.rukamori.archivetune.profiles.AppProfile
import moe.rukamori.archivetune.ui.screens.Screens

private val NavigationItemsMaxWidth = 360.dp
private val NavigationItemVerticalPadding = 8.dp

@Composable
fun FloatingNavigationToolbar(
    items: List<Screens>,
    pureBlack: Boolean,
    backgroundStyle: NavigationBarBackgroundStyle,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    miniPlayerProximityProvider: () -> Float = { 0f },
    navigationBarMode: NavigationBarMode = NavigationBarMode.CONNECTED,
    isSelected: (Screens) -> Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    onSearchItemDoubleClick: (() -> Unit)? = null,
    activeProfile: AppProfile? = null,
    onProfileClick: (() -> Unit)? = null,
    onProfileDoubleClick: (() -> Unit)? = null,
    onProfileLongClick: (() -> Unit)? = null,
) {
    if (navigationBarMode == NavigationBarMode.APPLE_MUSIC) {
        AppleMusicNavigationToolbar(
            items = items,
            pureBlack = pureBlack,
            hazeState = hazeState,
            modifier = modifier,
            isSelected = isSelected,
            onItemClick = onItemClick,
            onSearchItemDoubleClick = onSearchItemDoubleClick,
            activeProfile = activeProfile,
            onProfileClick = onProfileClick,
            onProfileDoubleClick = onProfileDoubleClick,
            onProfileLongClick = onProfileLongClick,
        )
        return
    }
    val miniPlayerProximity =
        if (navigationBarMode == NavigationBarMode.CONNECTED) miniPlayerProximityProvider() else 0f
    val navigationShape =
        remember(miniPlayerProximity) {
            RoundedCornerShape(
                topStart = lerp(FloatingBarStandaloneCornerRadius.value, FloatingBarJunctionCornerRadius.value, miniPlayerProximity).dp,
                topEnd = lerp(FloatingBarStandaloneCornerRadius.value, FloatingBarJunctionCornerRadius.value, miniPlayerProximity).dp,
                bottomStart = lerp(FloatingBarStandaloneCornerRadius.value, FloatingBarOuterCornerRadius.value, miniPlayerProximity).dp,
                bottomEnd = lerp(FloatingBarStandaloneCornerRadius.value, FloatingBarOuterCornerRadius.value, miniPlayerProximity).dp,
            )
        }
    val navigationContainerColor =
        if (backgroundStyle == NavigationBarBackgroundStyle.THEME) {
            if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer
        } else {
            Color.Transparent
        }
    val motionScheme = MaterialTheme.motionScheme
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = NavigationBarMaxWidth)
                    .fillMaxWidth()
                    .height(NavigationBarHeight),
            shape = navigationShape,
            color = navigationContainerColor,
            tonalElevation = NavigationBarDefaults.Elevation,
            shadowElevation = NavigationBarDefaults.Elevation,
        ) {
            ShortNavigationBar(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface,
                windowInsets = WindowInsets(0, 0, 0, 0),
                arrangement = ShortNavigationBarArrangement.EqualWeight,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (backgroundStyle == NavigationBarBackgroundStyle.GLASS) {
                        FloatingBarGlassBackground(
                            hazeState = hazeState,
                            shape = navigationShape,
                            pureBlack = pureBlack,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (backgroundStyle != NavigationBarBackgroundStyle.THEME) {
                        FloatingBarBlurBackground(
                            hazeState = hazeState,
                            isAcrylic = backgroundStyle == NavigationBarBackgroundStyle.ACRYLIC,
                            pureBlack = pureBlack,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    val showProfileItem =
                        activeProfile != null &&
                            (onProfileClick != null || onProfileDoubleClick != null || onProfileLongClick != null)
                    Row(
                        modifier =
                            Modifier
                                .widthIn(max = if (showProfileItem) NavigationBarMaxWidth else NavigationItemsMaxWidth)
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .padding(vertical = NavigationItemVerticalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEach { screen ->
                            val selected = isSelected(screen)
                            val onClick = rememberNavigationItemClick(
                                screen, selected, onItemClick, onSearchItemDoubleClick,
                            )

                            ShortNavigationBarItem(
                                selected = selected,
                                onClick = onClick,
                                modifier = Modifier.weight(1f),
                                icon = {
                                    Crossfade(
                                        targetState = selected,
                                        animationSpec = motionScheme.fastEffectsSpec(),
                                        label = "navigationItemIcon",
                                    ) { isSelected ->
                                        Icon(
                                            painter =
                                                painterResource(
                                                    if (isSelected) screen.iconIdActive else screen.iconIdInactive,
                                                ),
                                            contentDescription = null,
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(screen.titleId),
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                        if (showProfileItem && activeProfile != null) {
                            val haptic = LocalHapticFeedback.current
                            val profileDesc = stringResource(R.string.profile_button_desc, activeProfile.name)
                            val labelColor =
                                if (pureBlack) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(16.dp))
                                        .combinedClickable(
                                            role = Role.Button,
                                            onClick = { onProfileClick?.invoke() },
                                            onDoubleClick = {
                                                onProfileDoubleClick?.invoke()
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onProfileLongClick?.invoke()
                                            },
                                        ).semantics { contentDescription = profileDesc },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                ProfileAvatar(
                                    profile = activeProfile,
                                    size = 24.dp,
                                    containerColor =
                                        if (pureBlack) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor =
                                        if (pureBlack) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                    borderColor =
                                        if (pureBlack) Color.White.copy(alpha = 0.28f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    borderWidth = 1.dp,
                                    showPersonFallback = true,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = activeProfile.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = labelColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberNavigationItemClick(
    screen: Screens,
    selected: Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    onSearchItemDoubleClick: (() -> Unit)?,
): () -> Unit {
    val lastClickTime = remember(screen) { mutableLongStateOf(0L) }
    val onDoubleClick = if (screen == Screens.Search) onSearchItemDoubleClick else null
    return remember(screen, selected, onItemClick, onDoubleClick) {
        {
            val currentTime = SystemClock.uptimeMillis()
            val isDoubleClick = onDoubleClick != null && lastClickTime.longValue != 0L &&
                currentTime - lastClickTime.longValue <= ViewConfiguration.getDoubleTapTimeout()
            lastClickTime.longValue = if (isDoubleClick) 0L else currentTime
            if (isDoubleClick) {
                onDoubleClick?.invoke()
                Unit
            } else {
                onItemClick(screen, selected)
            }
        }
    }
}
