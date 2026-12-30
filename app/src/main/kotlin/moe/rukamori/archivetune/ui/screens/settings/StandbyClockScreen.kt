/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)

package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AodClockStyle
import moe.rukamori.archivetune.constants.AodClockStyleKey
import moe.rukamori.archivetune.constants.AodShowCalendarKey
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.ui.player.AodClockWidget
import moe.rukamori.archivetune.ui.utils.appBarScrollBehavior
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.utils.rememberPreference

private val FeaturedStandbyClockStyles =
    listOf(
        AodClockStyle.FLIP_CLOCK,
        AodClockStyle.BOLD_RADIAL_ANALOG,
        AodClockStyle.COOKIE_ANALOG_CALENDAR,
        AodClockStyle.MINIMAL_TICK_ROMAN,
        AodClockStyle.HOMEPOD_AMBIENT_RING,
        AodClockStyle.DESK_CALENDAR_FLIP,
    )

private val LegacyStandbyClockStyles =
    listOf(
        AodClockStyle.BOLD_DIGITAL,
        AodClockStyle.MINIMAL,
        AodClockStyle.ELEGANT_THIN,
        AodClockStyle.PIXEL_STACKED,
    )

@Composable
fun StandbyClockScreen(navController: NavController) {
    val scrollBehavior = appBarScrollBehavior()
    val (selectedStyle, onStyleSelected) =
        rememberEnumPreference(
            AodClockStyleKey,
            defaultValue = AodClockStyle.FLIP_CLOCK,
        )
    val (showCalendar, onShowCalendarChange) =
        rememberPreference(
            AodShowCalendarKey,
            defaultValue = true,
        )
    val previewAccent = MaterialTheme.colorScheme.primary

    Scaffold(
        modifier =
            Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.standby_clock_title),
                        fontWeight = FontWeight.Bold,
                    )
                },
                subtitle = {
                    Text(
                        text = stringResource(R.string.standby_clock_desc),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.back_button_desc),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors =
                    TopAppBarDefaults.largeTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    ).selectableGroup(),
            contentPadding =
                PaddingValues(
                    vertical = 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "standby_show_calendar") {
                SwitchPreference(
                    title = { Text(stringResource(R.string.aod_show_calendar)) },
                    description = stringResource(R.string.aod_show_calendar_desc),
                    icon = { Icon(painterResource(R.drawable.calendar_today), null) },
                    checked = showCalendar,
                    onCheckedChange = onShowCalendarChange,
                )
            }

            items(
                items = FeaturedStandbyClockStyles,
                key = { it.name },
            ) { style ->
                FeaturedClockStyleCard(
                    style = style,
                    selected = style == selectedStyle,
                    accentColor = previewAccent,
                    showCalendar = showCalendar,
                    onClick = { onStyleSelected(style) },
                    modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                )
            }

            item(key = "legacy_header") {
                Text(
                    text = stringResource(R.string.aod_customize_clock_style),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier.padding(
                            start = SettingsDimensions.ScreenHorizontalPadding + 6.dp,
                            end = SettingsDimensions.ScreenHorizontalPadding,
                            top = 8.dp,
                        ),
                )
            }

            items(
                items = LegacyStandbyClockStyles,
                key = { it.name },
            ) { style ->
                LegacyClockStyleRow(
                    style = style,
                    selected = style == selectedStyle,
                    accentColor = previewAccent,
                    onClick = { onStyleSelected(style) },
                    modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(SettingsDimensions.ScreenBottomPadding))
            }
        }
    }
}

@Composable
private fun FeaturedClockStyleCard(
    style: AodClockStyle,
    selected: Boolean,
    accentColor: Color,
    showCalendar: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
    val borderWidth = if (selected) 2.dp else 1.dp

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.RadioButton,
                ),
        shape = MaterialTheme.shapes.extraLarge,
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
            ),
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(168.dp)
                        .background(Color.Black)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                AodClockWidget(
                    showClock = true,
                    clockStyle = style,
                    showBattery = false,
                    accentColor = accentColor,
                    compactLandscape = true,
                    showCalendar = showCalendar,
                    isPreview = true,
                    modifier = Modifier.fillMaxSize(),
                )
                if (selected) {
                    SelectedCheckBadge(
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(2.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = style.displayTitle(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val description = style.displayDescription()
                    if (description != null) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacyClockStyleRow(
    style: AodClockStyle,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
    val borderWidth = if (selected) 2.dp else 1.dp

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .selectable(
                    selected = selected,
                    onClick = onClick,
                    role = Role.RadioButton,
                ),
        shape = MaterialTheme.shapes.large,
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
            ),
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(width = 112.dp, height = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                AodClockWidget(
                    showClock = true,
                    clockStyle = style,
                    showBattery = false,
                    accentColor = accentColor,
                    compactLandscape = false,
                    showCalendar = false,
                    isPreview = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = style.displayTitle(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                SelectedCheckBadge(modifier = Modifier.padding(end = 4.dp))
            }
        }
    }
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.size(26.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.check),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun AodClockStyle.displayTitle(): String =
    when (this) {
        AodClockStyle.BOLD_DIGITAL -> stringResource(R.string.aod_clock_bold_digital)
        AodClockStyle.MINIMAL -> stringResource(R.string.aod_clock_minimal)
        AodClockStyle.ELEGANT_THIN -> stringResource(R.string.aod_clock_elegant_thin)
        AodClockStyle.PIXEL_STACKED -> stringResource(R.string.aod_clock_pixel_stacked)
        AodClockStyle.FLIP_CLOCK -> stringResource(R.string.aod_clock_flip_clock)
        AodClockStyle.BOLD_RADIAL_ANALOG -> stringResource(R.string.aod_clock_bold_radial_analog)
        AodClockStyle.COOKIE_ANALOG_CALENDAR -> stringResource(R.string.aod_clock_cookie_analog_calendar)
        AodClockStyle.MINIMAL_TICK_ROMAN -> stringResource(R.string.aod_clock_minimal_tick_roman)
        AodClockStyle.HOMEPOD_AMBIENT_RING -> stringResource(R.string.aod_clock_homepod_ambient_ring)
        AodClockStyle.DESK_CALENDAR_FLIP -> stringResource(R.string.aod_clock_desk_calendar_flip)
    }

@Composable
private fun AodClockStyle.displayDescription(): String? =
    when (this) {
        AodClockStyle.FLIP_CLOCK -> stringResource(R.string.aod_clock_flip_clock_desc)
        AodClockStyle.BOLD_RADIAL_ANALOG -> stringResource(R.string.aod_clock_bold_radial_analog_desc)
        AodClockStyle.COOKIE_ANALOG_CALENDAR -> stringResource(R.string.aod_clock_cookie_analog_calendar_desc)
        AodClockStyle.MINIMAL_TICK_ROMAN -> stringResource(R.string.aod_clock_minimal_tick_roman_desc)
        AodClockStyle.HOMEPOD_AMBIENT_RING -> stringResource(R.string.aod_clock_homepod_ambient_ring_desc)
        AodClockStyle.DESK_CALENDAR_FLIP -> stringResource(R.string.aod_clock_desk_calendar_flip_desc)
        AodClockStyle.BOLD_DIGITAL,
        AodClockStyle.MINIMAL,
        AodClockStyle.ELEGANT_THIN,
        AodClockStyle.PIXEL_STACKED,
        -> null
    }
