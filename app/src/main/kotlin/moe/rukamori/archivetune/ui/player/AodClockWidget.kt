/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JavaTimeTextStyle
import java.time.temporal.WeekFields
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.AodClockStyle

private val FlipTileTop = Color(0xFF1D1D20)
private val FlipTileBase = Color(0xFF161618)
private val FlipTileBottom = Color(0xFF121214)
private val FlipTileBorder = Color.White.copy(alpha = 0.08f)
private val FlipCreaseColor = Color(0xFF070709)
private val FlipCreaseHighlight = Color.White.copy(alpha = 0.06f)
private val CalendarPanelColor = Color(0xFF101012)
private val CalendarPanelBorder = Color.White.copy(alpha = 0.08f)
private val CookieDialFill = Color(0xFF151517)
private val RadialCreamEnd = Color(0xFFF6EFE4)
private val RadialIvoryEnd = Color(0xFFE5DED3)

private val AodClockStyle.hasSecondHand: Boolean
    get() =
        this == AodClockStyle.COOKIE_ANALOG_CALENDAR ||
            this == AodClockStyle.MINIMAL_TICK_ROMAN

@Immutable
private data class ClockSnapshot(
    val hour24: Int,
    val hour12: Int,
    val minute: Int,
    val second: Int,
    val hourTile: String,
    val minuteTile: String,
    val amPm: String,
    val formattedTime: String,
    val formattedDate: String,
    val monthYearPill: String,
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
)

private fun readClockSnapshot(
    context: Context,
    clockStyle: AodClockStyle,
): ClockSnapshot {
    val now = Date()
    val locale = Locale.getDefault()
    val calendar = Calendar.getInstance(locale).apply { time = now }
    val is24Hour = DateFormat.is24HourFormat(context)
    val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
    val hour12 = calendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
    val minute = calendar.get(Calendar.MINUTE)
    val second = calendar.get(Calendar.SECOND)
    val timePattern =
        when (clockStyle) {
            AodClockStyle.BOLD_DIGITAL,
            AodClockStyle.MINIMAL,
            AodClockStyle.ELEGANT_THIN,
            -> if (is24Hour) "HH:mm" else "h:mm a"

            AodClockStyle.PIXEL_STACKED,
            AodClockStyle.FLIP_CLOCK,
            AodClockStyle.BOLD_RADIAL_ANALOG,
            AodClockStyle.COOKIE_ANALOG_CALENDAR,
            AodClockStyle.MINIMAL_TICK_ROMAN,
            AodClockStyle.HOMEPOD_AMBIENT_RING,
            AodClockStyle.DESK_CALENDAR_FLIP,
            -> if (is24Hour) "HH:mm" else "h:mm"
        }
    val hourTilePattern =
        when (clockStyle) {
            AodClockStyle.PIXEL_STACKED -> if (is24Hour) "HH" else "h"
            else -> if (is24Hour) "HH" else "hh"
        }
    val amPm = if (is24Hour) "" else SimpleDateFormat("a", locale).format(now).uppercase(locale)
    return ClockSnapshot(
        hour24 = hour24,
        hour12 = hour12,
        minute = minute,
        second = second,
        hourTile = SimpleDateFormat(hourTilePattern, locale).format(now),
        minuteTile = SimpleDateFormat("mm", locale).format(now),
        amPm = amPm,
        formattedTime = SimpleDateFormat(timePattern, locale).format(now),
        formattedDate = SimpleDateFormat("EEE, MMM d", locale).format(now),
        monthYearPill = SimpleDateFormat("MMM yyyy", locale).format(now).uppercase(locale),
        year = calendar.get(Calendar.YEAR),
        month = calendar.get(Calendar.MONTH) + 1,
        dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH),
    )
}

@Composable
fun AodClockWidget(
    showClock: Boolean,
    clockStyle: AodClockStyle,
    showBattery: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    compactLandscape: Boolean = false,
    showCalendar: Boolean = false,
    isPreview: Boolean = false,
) {
    if (!showClock && !showBattery) return

    val context = LocalContext.current
    var snapshot by remember(context, clockStyle) {
        mutableStateOf(readClockSnapshot(context, clockStyle))
    }
    var batteryLevel by remember { mutableIntStateOf(-1) }
    var isCharging by remember { mutableStateOf(false) }

    if (!isPreview) {
        // Only tick every 1s for styles with a visible second hand; digital/flip rely on ACTION_TIME_TICK.
        LaunchedEffect(context, clockStyle, showClock) {
            if (!showClock || !clockStyle.hasSecondHand) return@LaunchedEffect
            while (true) {
                snapshot = readClockSnapshot(context, clockStyle)
                val nextSecondDelay = (1000L - (System.currentTimeMillis() % 1000L)).coerceIn(50L, 1000L)
                delay(nextSecondDelay)
            }
        }

        DisposableEffect(context, clockStyle) {
            snapshot = readClockSnapshot(context, clockStyle)
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        ctx: Context?,
                        intent: Intent?,
                    ) {
                        when (intent?.action) {
                            Intent.ACTION_TIME_TICK,
                            Intent.ACTION_TIME_CHANGED,
                            Intent.ACTION_TIMEZONE_CHANGED,
                            -> {
                                snapshot = readClockSnapshot(context, clockStyle)
                            }

                            Intent.ACTION_BATTERY_CHANGED -> {
                                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                                if (level >= 0 && scale > 0) {
                                    batteryLevel = (level * 100) / scale
                                }
                                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                                isCharging =
                                    status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                    status == BatteryManager.BATTERY_STATUS_FULL
                            }
                        }
                    }
                }
            val filter =
                IntentFilter().apply {
                    addAction(Intent.ACTION_TIME_TICK)
                    addAction(Intent.ACTION_TIME_CHANGED)
                    addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                }
            val registeredIntent =
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            if (registeredIntent != null) {
                val level = registeredIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = registeredIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) {
                    batteryLevel = (level * 100) / scale
                }
                val status = registeredIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                isCharging =
                    status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }

            onDispose {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val isTightPreview = isPreview && availableWidth < 160.dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isPreview) 2.dp else 4.dp),
            modifier = Modifier.padding(vertical = if (isPreview) 0.dp else 8.dp),
        ) {
            if (showClock) {
                when (clockStyle) {
                    AodClockStyle.FLIP_CLOCK -> {
                        val minPairWidth = if (isPreview) 248.dp else 280.dp
                        val canPairCalendar =
                            showCalendar &&
                                !isTightPreview &&
                                availableWidth >= minPairWidth &&
                                (compactLandscape || availableWidth >= 280.dp)
                        if (canPairCalendar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FlipClockFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    tileWidth = if (isPreview) 52.dp else 62.dp,
                                    tileHeight = if (isPreview) 66.dp else 78.dp,
                                    showDate = true,
                                    compactDate = true,
                                )
                                AodMiniMonthCalendar(
                                    year = snapshot.year,
                                    month = snapshot.month,
                                    todayDay = snapshot.dayOfMonth,
                                    accentColor = accentColor,
                                    panelWidth = if (isPreview) 126.dp else 136.dp,
                                )
                            }
                        } else {
                            val tileW =
                                when {
                                    isTightPreview -> 34.dp
                                    isPreview -> 74.dp
                                    compactLandscape -> 78.dp
                                    else -> 68.dp
                                }
                            val tileH =
                                when {
                                    isTightPreview -> 42.dp
                                    isPreview -> 88.dp
                                    compactLandscape -> 96.dp
                                    else -> 84.dp
                                }
                            FlipClockFace(
                                snapshot = snapshot,
                                accentColor = accentColor,
                                tileWidth = tileW,
                                tileHeight = tileH,
                                showDate = !isTightPreview,
                                compactDate = isPreview,
                            )
                        }
                    }

                    AodClockStyle.BOLD_RADIAL_ANALOG -> {
                        val minPairWidth = if (isPreview) 244.dp else 270.dp
                        val canPairCalendar =
                            showCalendar &&
                                !isTightPreview &&
                                availableWidth >= minPairWidth &&
                                (compactLandscape || availableWidth >= 270.dp)
                        if (canPairCalendar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                BoldRadialAnalogFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    dialSize = if (isPreview) 104.dp else 120.dp,
                                    showDate = false,
                                )
                                AodMiniMonthCalendar(
                                    year = snapshot.year,
                                    month = snapshot.month,
                                    todayDay = snapshot.dayOfMonth,
                                    accentColor = accentColor,
                                    panelWidth = if (isPreview) 124.dp else 134.dp,
                                )
                            }
                        } else {
                            val dialSize =
                                when {
                                    isTightPreview -> 58.dp
                                    isPreview -> minOf(availableHeight * 0.76f, 108.dp).coerceAtLeast(82.dp)
                                    compactLandscape -> minOf(availableWidth * 0.72f, 168.dp).coerceAtLeast(112.dp)
                                    else -> 144.dp
                                }
                            BoldRadialAnalogFace(
                                snapshot = snapshot,
                                accentColor = accentColor,
                                dialSize = dialSize,
                                showDate = !isTightPreview,
                            )
                        }
                    }

                    AodClockStyle.COOKIE_ANALOG_CALENDAR -> {
                        val minPairWidth = if (isPreview) 244.dp else 274.dp
                        val canPairCalendar = showCalendar && !isTightPreview && availableWidth >= minPairWidth
                        if (canPairCalendar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CookieAnalogFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    dialSize = if (isPreview) 104.dp else 122.dp,
                                )
                                AodMiniMonthCalendar(
                                    year = snapshot.year,
                                    month = snapshot.month,
                                    todayDay = snapshot.dayOfMonth,
                                    accentColor = accentColor,
                                    panelWidth = if (isPreview) 124.dp else 136.dp,
                                )
                            }
                        } else {
                            val dialSize =
                                when {
                                    isTightPreview -> 58.dp
                                    isPreview -> 108.dp
                                    compactLandscape -> 152.dp
                                    else -> 136.dp
                                }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(if (isPreview) 4.dp else 8.dp),
                            ) {
                                CookieAnalogFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    dialSize = dialSize,
                                )
                                if (!isTightPreview) {
                                    ClockDateCaption(text = snapshot.formattedDate)
                                }
                            }
                        }
                    }

                    AodClockStyle.MINIMAL_TICK_ROMAN -> {
                        val minPairWidth = if (isPreview) 238.dp else 270.dp
                        val canPairCalendar = showCalendar && !isTightPreview && availableWidth >= minPairWidth
                        if (canPairCalendar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MinimalTickRomanFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    dialSize = if (isPreview) 98.dp else 118.dp,
                                    showMonthYearPill = true,
                                )
                                AodMiniMonthCalendar(
                                    year = snapshot.year,
                                    month = snapshot.month,
                                    todayDay = snapshot.dayOfMonth,
                                    accentColor = accentColor,
                                    panelWidth = if (isPreview) 124.dp else 136.dp,
                                )
                            }
                        } else {
                            val dialSize =
                                when {
                                    isTightPreview -> 54.dp
                                    isPreview -> 98.dp
                                    compactLandscape -> 144.dp
                                    else -> 132.dp
                                }
                            MinimalTickRomanFace(
                                snapshot = snapshot,
                                accentColor = accentColor,
                                dialSize = dialSize,
                                showMonthYearPill = !isTightPreview,
                            )
                        }
                    }

                    AodClockStyle.HOMEPOD_AMBIENT_RING -> {
                        val minPairWidth = if (isPreview) 246.dp else 278.dp
                        val canPairCalendar =
                            showCalendar &&
                                !isTightPreview &&
                                availableWidth >= minPairWidth &&
                                (compactLandscape || availableWidth >= 278.dp)
                        if (canPairCalendar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                HomePodAmbientRingFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    ringSize = if (isPreview) 108.dp else 128.dp,
                                    showDate = true,
                                )
                                AodMiniMonthCalendar(
                                    year = snapshot.year,
                                    month = snapshot.month,
                                    todayDay = snapshot.dayOfMonth,
                                    accentColor = accentColor,
                                    panelWidth = if (isPreview) 122.dp else 134.dp,
                                )
                            }
                        } else {
                            val ringSize =
                                when {
                                    isTightPreview -> 60.dp
                                    isPreview -> 128.dp
                                    compactLandscape -> 168.dp
                                    else -> 148.dp
                                }
                            HomePodAmbientRingFace(
                                snapshot = snapshot,
                                accentColor = accentColor,
                                ringSize = ringSize,
                                showDate = !isTightPreview,
                            )
                        }
                    }

                    AodClockStyle.DESK_CALENDAR_FLIP -> {
                        val minWideWidth = if (isPreview) 264.dp else 296.dp
                        val useWideHorizontal = availableWidth >= minWideWidth && !isTightPreview
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (useWideHorizontal) 14.dp else 10.dp),
                        ) {
                            AodMiniMonthCalendar(
                                year = snapshot.year,
                                month = snapshot.month,
                                todayDay = snapshot.dayOfMonth,
                                accentColor = accentColor,
                                panelWidth =
                                    when {
                                        isTightPreview -> 72.dp
                                        useWideHorizontal && isPreview -> 136.dp
                                        useWideHorizontal -> 146.dp
                                        else -> 130.dp
                                    },
                                ultraCompact = isTightPreview,
                            )
                            if (useWideHorizontal) {
                                FlipClockFace(
                                    snapshot = snapshot,
                                    accentColor = accentColor,
                                    tileWidth = if (isPreview) 52.dp else 62.dp,
                                    tileHeight = if (isPreview) 66.dp else 78.dp,
                                    showDate = true,
                                    compactDate = true,
                                )
                            } else {
                                StackedFlipClockFace(
                                    snapshot = snapshot,
                                    tileWidth = if (isTightPreview) 32.dp else 68.dp,
                                    tileHeight = if (isTightPreview) 24.dp else 46.dp,
                                    showAmPm = !isTightPreview,
                                )
                            }
                        }
                    }

                    AodClockStyle.BOLD_DIGITAL,
                    AodClockStyle.MINIMAL,
                    AodClockStyle.ELEGANT_THIN,
                    AodClockStyle.PIXEL_STACKED,
                    -> {
                        val canPairCalendar = showCalendar && !isPreview && compactLandscape && availableWidth >= 320.dp
                        if (canPairCalendar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LegacyClockFace(
                                    clockStyle = clockStyle,
                                    snapshot = snapshot,
                                    compactLandscape = false,
                                    isTightPreview = false,
                                    isPreview = false,
                                )
                                AodMiniMonthCalendar(
                                    year = snapshot.year,
                                    month = snapshot.month,
                                    todayDay = snapshot.dayOfMonth,
                                    accentColor = accentColor,
                                    panelWidth = 130.dp,
                                )
                            }
                        } else {
                            LegacyClockFace(
                                clockStyle = clockStyle,
                                snapshot = snapshot,
                                compactLandscape = compactLandscape,
                                isTightPreview = isTightPreview,
                                isPreview = isPreview,
                            )
                        }
                    }
                }
            }

            if (showBattery && !isPreview && batteryLevel >= 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(
                        imageVector =
                            when {
                                isCharging -> Icons.Default.BatteryChargingFull
                                batteryLevel >= 90 -> Icons.Default.BatteryFull
                                else -> Icons.Default.BatteryStd
                            },
                        contentDescription = null,
                        tint = if (isCharging) accentColor else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.aod_battery_percent, batteryLevel),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockDateCaption(
    text: String,
    compact: Boolean = false,
) {
    if (text.isBlank()) return
    Text(
        text = text,
        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = 0.65f),
        textAlign = TextAlign.Center,
        maxLines = 1,
    )
}

@Composable
private fun LegacyClockFace(
    clockStyle: AodClockStyle,
    snapshot: ClockSnapshot,
    compactLandscape: Boolean,
    isTightPreview: Boolean,
    isPreview: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (isTightPreview) 0.dp else 4.dp),
    ) {
        if (clockStyle == AodClockStyle.PIXEL_STACKED) {
            val stackedSize =
                when {
                    isTightPreview -> 20.sp
                    isPreview -> 34.sp
                    compactLandscape -> 78.sp
                    else -> 64.sp
                }
            val stackedLine =
                when {
                    isTightPreview -> 19.sp
                    isPreview -> 32.sp
                    compactLandscape -> 72.sp
                    else -> 60.sp
                }
            Text(
                text = snapshot.hourTile,
                fontSize = stackedSize,
                fontWeight = FontWeight.Bold,
                lineHeight = stackedLine,
                color = Color.White,
                textAlign = TextAlign.Center,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = snapshot.minuteTile,
                fontSize = stackedSize,
                fontWeight = FontWeight.Bold,
                lineHeight = stackedLine,
                color = Color.White.copy(alpha = 0.80f),
                textAlign = TextAlign.Center,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        } else if (snapshot.formattedTime.isNotBlank()) {
            val (fontSize, fontWeight, fontFamily) =
                when (clockStyle) {
                    AodClockStyle.BOLD_DIGITAL -> {
                        val size =
                            when {
                                isTightPreview -> 20.sp
                                isPreview -> 36.sp
                                compactLandscape -> 64.sp
                                else -> 44.sp
                            }
                        Triple(size, FontWeight.Black, FontFamily.Monospace)
                    }

                    AodClockStyle.MINIMAL -> {
                        val size =
                            when {
                                isTightPreview -> 18.sp
                                isPreview -> 34.sp
                                compactLandscape -> 58.sp
                                else -> 38.sp
                            }
                        Triple(size, FontWeight.Medium, FontFamily.Default)
                    }

                    AodClockStyle.ELEGANT_THIN -> {
                        val size =
                            when {
                                isTightPreview -> 22.sp
                                isPreview -> 38.sp
                                compactLandscape -> 68.sp
                                else -> 48.sp
                            }
                        Triple(size, FontWeight.ExtraLight, FontFamily.SansSerif)
                    }

                    AodClockStyle.PIXEL_STACKED,
                    AodClockStyle.FLIP_CLOCK,
                    AodClockStyle.BOLD_RADIAL_ANALOG,
                    AodClockStyle.COOKIE_ANALOG_CALENDAR,
                    AodClockStyle.MINIMAL_TICK_ROMAN,
                    AodClockStyle.HOMEPOD_AMBIENT_RING,
                    AodClockStyle.DESK_CALENDAR_FLIP,
                    -> Triple(44.sp, FontWeight.Bold, FontFamily.Default)
                }

            Text(
                text = snapshot.formattedTime,
                fontSize = fontSize,
                fontWeight = fontWeight,
                fontFamily = fontFamily,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }

        if (!isTightPreview) {
            ClockDateCaption(text = snapshot.formattedDate, compact = isPreview)
        }
    }
}

@Composable
private fun FlipClockFace(
    snapshot: ClockSnapshot,
    accentColor: Color,
    tileWidth: Dp,
    tileHeight: Dp,
    showDate: Boolean,
    compactDate: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compactDate) 6.dp else 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((tileWidth * 0.11f).coerceIn(4.dp, 10.dp)),
        ) {
            FlipDigitTile(
                digits = snapshot.hourTile,
                width = tileWidth,
                height = tileHeight,
                badgeText = snapshot.amPm.takeIf { it.isNotEmpty() },
                badgeColor = accentColor.copy(alpha = 0.72f),
            )
            FlipDigitTile(
                digits = snapshot.minuteTile,
                width = tileWidth,
                height = tileHeight,
            )
        }
        if (showDate) {
            ClockDateCaption(text = snapshot.formattedDate, compact = compactDate)
        }
    }
}

@Composable
private fun StackedFlipClockFace(
    snapshot: ClockSnapshot,
    tileWidth: Dp,
    tileHeight: Dp,
    showAmPm: Boolean,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FlipDigitTile(
            digits = snapshot.hourTile,
            width = tileWidth,
            height = tileHeight,
            badgeText = if (showAmPm) snapshot.amPm.takeIf { it.isNotEmpty() } else null,
            badgeColor = Color.White.copy(alpha = 0.50f),
        )
        FlipDigitTile(
            digits = snapshot.minuteTile,
            width = tileWidth,
            height = tileHeight,
        )
    }
}

@Composable
private fun FlipDigitTile(
    digits: String,
    width: Dp,
    height: Dp,
    badgeText: String? = null,
    badgeColor: Color = Color.White.copy(alpha = 0.45f),
) {
    val density = LocalDensity.current
    val cornerRadius = (minOf(width, height) * 0.18f).coerceIn(6.dp, 16.dp)
    val shape = RoundedCornerShape(cornerRadius)
    val digitFontSize = with(density) { (minOf(height * 0.64f, width * 0.68f)).toSp() }
    val badgeFontSize = with(density) { (height * 0.13f).coerceIn(7.dp, 11.dp).toSp() }

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(width = width, height = height)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(FlipTileTop, FlipTileBase, FlipTileBottom),
                    ),
                ).border(width = 1.dp, color = FlipTileBorder, shape = shape),
    ) {
        Text(
            text = digits,
            color = Color.White.copy(alpha = 0.94f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            style =
                TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = digitFontSize,
                    lineHeight = digitFontSize,
                    letterSpacing = (-0.5).sp,
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
        )
        if (!badgeText.isNullOrEmpty() && height >= 40.dp) {
            Text(
                text = badgeText,
                color = badgeColor,
                maxLines = 1,
                style =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = badgeFontSize,
                        letterSpacing = 0.4.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = (width * 0.10f).coerceAtLeast(5.dp), bottom = (height * 0.08f).coerceAtLeast(4.dp)),
            )
        }
        // Center physical split crease hairline + subtle highlight beneath
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .align(Alignment.Center)
                    .background(FlipCreaseColor),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(0.75.dp)
                    .align(Alignment.Center)
                    .offset(y = 1.dp)
                    .background(FlipCreaseHighlight),
        )
        // Side hinge pips
        val pipWidth = (width * 0.055f).coerceIn(2.dp, 4.dp)
        val pipHeight = (height * 0.11f).coerceIn(4.dp, 9.dp)
        Box(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .size(width = pipWidth, height = pipHeight)
                    .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                    .background(FlipCreaseColor),
        )
        Box(
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = pipWidth, height = pipHeight)
                    .clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp))
                    .background(FlipCreaseColor),
        )
    }
}

@Composable
private fun BoldRadialAnalogFace(
    snapshot: ClockSnapshot,
    accentColor: Color,
    dialSize: Dp,
    showDate: Boolean,
) {
    val density = LocalDensity.current
    val numeralSize = with(density) { (dialSize * 0.44f).toSp() }
    val endTint = if (accentColor == Color.White) RadialIvoryEnd else RadialCreamEnd
    val numeralBrush =
        remember(accentColor, endTint) {
            Brush.verticalGradient(colors = listOf(accentColor, endTint))
        }
    val numeralStyle =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Black,
            fontSize = numeralSize,
            lineHeight = numeralSize,
            letterSpacing = (-1.5).sp,
            brush = numeralBrush,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    val hourAngle = (snapshot.hour12 % 12) * 30f + snapshot.minute * 0.5f
    val minuteAngle = snapshot.minute * 6f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(dialSize),
        ) {
            Text(
                text = "12",
                style = numeralStyle,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = -(dialSize * 0.01f)),
            )
            Text(
                text = "6",
                style = numeralStyle,
                modifier = Modifier.align(Alignment.BottomCenter).offset(y = dialSize * 0.01f),
            )
            Text(
                text = "9",
                style = numeralStyle,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = -(dialSize * 0.02f)),
            )
            Text(
                text = "3",
                style = numeralStyle,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = dialSize * 0.02f),
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = minOf(size.width, size.height) / 2f
                // Subtle dark halo stroke beneath white hands for crisp contrast over numerals
                rotate(degrees = hourAngle, pivot = center) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.60f),
                        start = center,
                        end = Offset(center.x, center.y - radius * 0.50f),
                        strokeWidth = radius * 0.115f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White,
                        start = center,
                        end = Offset(center.x, center.y - radius * 0.48f),
                        strokeWidth = radius * 0.070f,
                        cap = StrokeCap.Round,
                    )
                }
                rotate(degrees = minuteAngle, pivot = center) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.60f),
                        start = center,
                        end = Offset(center.x, center.y - radius * 0.78f),
                        strokeWidth = radius * 0.095f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.White,
                        start = center,
                        end = Offset(center.x, center.y - radius * 0.76f),
                        strokeWidth = radius * 0.052f,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color = Color.Black.copy(alpha = 0.70f), radius = radius * 0.088f, center = center)
                drawCircle(color = Color.White, radius = radius * 0.062f, center = center)
                drawCircle(color = accentColor, radius = radius * 0.028f, center = center)
            }
        }
        if (showDate) {
            ClockDateCaption(text = snapshot.formattedDate, compact = dialSize < 126.dp)
        }
    }
}

@Composable
private fun CookieAnalogFace(
    snapshot: ClockSnapshot,
    accentColor: Color,
    dialSize: Dp,
) {
    val density = LocalDensity.current
    val numeralSize = with(density) { (dialSize * 0.155f).toSp() }
    val hourAngle = (snapshot.hour12 % 12) * 30f + snapshot.minute * 0.5f
    val minuteAngle = snapshot.minute * 6f + snapshot.second * 0.1f
    val secondAngle = snapshot.second * 6f
    val numeralColor = Color.White.copy(alpha = 0.90f)
    val numeralStyle =
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = numeralSize,
            lineHeight = numeralSize,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    val insetPadding = dialSize * 0.17f

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(dialSize),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = minOf(size.width, size.height) / 2f
            val baseRadius = outerRadius * 0.90f
            val lobeAmp = outerRadius * 0.075f
            val segments = 144
            val path =
                Path().apply {
                    for (i in 0..segments) {
                        val theta = (i.toDouble() / segments.toDouble()) * 2.0 * PI
                        val r = baseRadius + lobeAmp * cos(12.0 * theta).toFloat()
                        val x = center.x + r * sin(theta).toFloat()
                        val y = center.y - r * cos(theta).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
            drawPath(path = path, color = CookieDialFill)
            drawPath(
                path = path,
                color = accentColor.copy(alpha = 0.30f),
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // Subtle hour dots at non-cardinal positions
            val dotRadius = outerRadius * 0.72f
            for (hour in 0 until 12) {
                if (hour % 3 == 0) continue
                val theta = hour * (PI / 6.0)
                val dotCenter =
                    Offset(
                        x = center.x + dotRadius * sin(theta).toFloat(),
                        y = center.y - dotRadius * cos(theta).toFloat(),
                    )
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = (outerRadius * 0.028f).coerceAtLeast(1.2.dp.toPx()),
                    center = dotCenter,
                )
            }
        }

        // Bold cardinal numerals inside scalloped dial
        Text("12", color = numeralColor, style = numeralStyle, modifier = Modifier.align(Alignment.TopCenter).padding(top = insetPadding))
        Text("6", color = numeralColor, style = numeralStyle, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = insetPadding))
        Text("9", color = numeralColor, style = numeralStyle, modifier = Modifier.align(Alignment.CenterStart).padding(start = insetPadding))
        Text("3", color = numeralColor, style = numeralStyle, modifier = Modifier.align(Alignment.CenterEnd).padding(end = insetPadding))

        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) / 2f

            rotate(degrees = hourAngle, pivot = center) {
                drawLine(
                    color = Color.White,
                    start = center,
                    end = Offset(center.x, center.y - radius * 0.42f),
                    strokeWidth = radius * 0.080f,
                    cap = StrokeCap.Round,
                )
            }
            rotate(degrees = minuteAngle, pivot = center) {
                drawLine(
                    color = Color.White,
                    start = center,
                    end = Offset(center.x, center.y - radius * 0.62f),
                    strokeWidth = radius * 0.056f,
                    cap = StrokeCap.Round,
                )
            }
            rotate(degrees = secondAngle, pivot = center) {
                drawLine(
                    color = accentColor,
                    start = Offset(center.x, center.y + radius * 0.16f),
                    end = Offset(center.x, center.y - radius * 0.72f),
                    strokeWidth = (radius * 0.024f).coerceAtLeast(1.2.dp.toPx()),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(color = accentColor, radius = radius * 0.065f, center = center)
            drawCircle(color = CookieDialFill, radius = radius * 0.028f, center = center)
        }
    }
}

@Composable
private fun MinimalTickRomanFace(
    snapshot: ClockSnapshot,
    accentColor: Color,
    dialSize: Dp,
    showMonthYearPill: Boolean,
) {
    val density = LocalDensity.current
    val romanSize = with(density) { (dialSize * 0.13f).toSp() }
    val romanStyle =
        TextStyle(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            fontSize = romanSize,
            lineHeight = romanSize,
            letterSpacing = 0.6.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        )
    val hourAngle = (snapshot.hour12 % 12) * 30f + snapshot.minute * 0.5f
    val minuteAngle = snapshot.minute * 6f + snapshot.second * 0.1f
    val secondAngle = snapshot.second * 6f
    val numeralInset = dialSize * 0.16f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((dialSize * 0.07f).coerceIn(4.dp, 8.dp)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(dialSize),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = minOf(size.width, size.height) / 2f - 1.dp.toPx()
                for (tick in 0 until 60) {
                    val isHourTick = tick % 5 == 0
                    val innerRadius = if (isHourTick) outerRadius * 0.855f else outerRadius * 0.915f
                    val theta = tick * (PI / 30.0)
                    val start =
                        Offset(
                            x = center.x + innerRadius * sin(theta).toFloat(),
                            y = center.y - innerRadius * cos(theta).toFloat(),
                        )
                    val end =
                        Offset(
                            x = center.x + outerRadius * sin(theta).toFloat(),
                            y = center.y - outerRadius * cos(theta).toFloat(),
                        )
                    drawLine(
                        color = if (isHourTick) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.28f),
                        start = start,
                        end = end,
                        strokeWidth = if (isHourTick) 1.8.dp.toPx() else 0.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            Text("XII", color = Color.White.copy(alpha = 0.88f), style = romanStyle, modifier = Modifier.align(Alignment.TopCenter).padding(top = numeralInset))
            Text("VI", color = Color.White.copy(alpha = 0.88f), style = romanStyle, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = numeralInset))
            Text("IX", color = Color.White.copy(alpha = 0.88f), style = romanStyle, modifier = Modifier.align(Alignment.CenterStart).padding(start = numeralInset))
            Text("III", color = Color.White.copy(alpha = 0.88f), style = romanStyle, modifier = Modifier.align(Alignment.CenterEnd).padding(end = numeralInset))

            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = minOf(size.width, size.height) / 2f

                // Thick rounded tapered hands drawn as narrow rounded polygons
                rotate(degrees = hourAngle, pivot = center) {
                    val path =
                        Path().apply {
                            moveTo(center.x - radius * 0.042f, center.y)
                            lineTo(center.x - radius * 0.022f, center.y - radius * 0.44f)
                            lineTo(center.x, center.y - radius * 0.48f)
                            lineTo(center.x + radius * 0.022f, center.y - radius * 0.44f)
                            lineTo(center.x + radius * 0.042f, center.y)
                            close()
                        }
                    drawPath(path = path, color = Color.White)
                }
                rotate(degrees = minuteAngle, pivot = center) {
                    val path =
                        Path().apply {
                            moveTo(center.x - radius * 0.032f, center.y)
                            lineTo(center.x - radius * 0.015f, center.y - radius * 0.66f)
                            lineTo(center.x, center.y - radius * 0.70f)
                            lineTo(center.x + radius * 0.015f, center.y - radius * 0.66f)
                            lineTo(center.x + radius * 0.032f, center.y)
                            close()
                        }
                    drawPath(path = path, color = Color.White.copy(alpha = 0.94f))
                }
                rotate(degrees = secondAngle, pivot = center) {
                    drawLine(
                        color = accentColor,
                        start = Offset(center.x, center.y + radius * 0.14f),
                        end = Offset(center.x, center.y - radius * 0.78f),
                        strokeWidth = 1.1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color = Color.White, radius = radius * 0.056f, center = center)
                drawCircle(color = accentColor, radius = radius * 0.026f, center = center)
            }
        }

        if (showMonthYearPill) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(CalendarPanelColor)
                        .border(width = 0.8.dp, color = CalendarPanelBorder, shape = CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = snapshot.monthYearPill,
                    color = accentColor.copy(alpha = 0.92f),
                    maxLines = 1,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                )
            }
        }
    }
}

@Composable
private fun HomePodAmbientRingFace(
    snapshot: ClockSnapshot,
    accentColor: Color,
    ringSize: Dp,
    showDate: Boolean,
) {
    val density = LocalDensity.current
    val timeSize = with(density) { (ringSize * 0.255f).toSp() }
    val amPmSize = with(density) { (ringSize * 0.082f).coerceIn(7.dp, 11.dp).toSp() }
    val dateSize = with(density) { (ringSize * 0.080f).coerceIn(7.dp, 11.dp).toSp() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(ringSize),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) / 2f
            // Lightweight radial alpha glow — zero blur shader, OLED-safe fade to transparent
            drawCircle(
                brush =
                    Brush.radialGradient(
                        colors =
                            listOf(
                                accentColor.copy(alpha = 0.16f),
                                accentColor.copy(alpha = 0.06f),
                                Color.Transparent,
                            ),
                        center = center,
                        radius = radius,
                    ),
                radius = radius,
                center = center,
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.14f),
                radius = radius - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.34f),
                radius = radius * 0.86f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = radius * 0.74f,
                center = center,
                style = Stroke(width = 0.75.dp.toPx()),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (snapshot.amPm.isNotEmpty() && ringSize >= 86.dp) {
                Text(
                    text = snapshot.amPm,
                    color = accentColor.copy(alpha = 0.88f),
                    maxLines = 1,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = amPmSize,
                            letterSpacing = 0.8.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                )
            }
            Text(
                text = snapshot.formattedTime,
                color = Color.White,
                maxLines = 1,
                style =
                    TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = timeSize,
                        lineHeight = timeSize,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
            )
            if (showDate && ringSize >= 86.dp) {
                Text(
                    text = snapshot.formattedDate,
                    color = Color.White.copy(alpha = 0.60f),
                    maxLines = 1,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = dateSize,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                )
            }
        }
    }
}

@Composable
fun AodMiniMonthCalendar(
    year: Int,
    month: Int,
    todayDay: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
    panelWidth: Dp = 132.dp,
    ultraCompact: Boolean = false,
) {
    val locale = remember { Locale.getDefault() }
    val density = LocalDensity.current
    val calendarData =
        remember(year, month, locale) {
            val yearMonth = YearMonth.of(year, month)
            val firstDay = LocalDate.of(year, month, 1)
            val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
            val leadingBlanks = (firstDay.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
            val weekdayLabels =
                (0 until 7).map { offset ->
                    firstDayOfWeek
                        .plus(offset.toLong())
                        .getDisplayName(JavaTimeTextStyle.NARROW, locale)
                        .uppercase(locale)
                }
            val monthTitle = firstDay.month.getDisplayName(JavaTimeTextStyle.SHORT, locale).uppercase(locale)
            val daysInMonth = yearMonth.lengthOfMonth()
            val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
            val cells =
                (0 until totalCells).map { idx ->
                    val day = idx - leadingBlanks + 1
                    if (day in 1..daysInMonth) day else null
                }
            Triple("$monthTitle $year", weekdayLabels, cells.chunked(7))
        }
    val (headerText, weekdayLabels, weeks) = calendarData
    val headerFontSize = with(density) { (panelWidth * 0.068f).coerceIn(5.5.dp, 9.5.dp).toSp() }
    val weekdayFontSize = with(density) { (panelWidth * 0.056f).coerceIn(4.5.dp, 7.5.dp).toSp() }
    val dayFontSize = with(density) { (panelWidth * 0.062f).coerceIn(5.dp, 8.5.dp).toSp() }
    val todayContentColor = if (accentColor.luminance() > 0.5f) Color.Black else Color.White
    val shape = RoundedCornerShape(if (ultraCompact) 8.dp else 14.dp)

    Column(
        verticalArrangement = Arrangement.spacedBy(if (ultraCompact) 1.dp else 2.dp),
        modifier =
            modifier
                .width(panelWidth)
                .clip(shape)
                .background(CalendarPanelColor)
                .border(width = 0.8.dp, color = CalendarPanelBorder, shape = shape)
                .padding(horizontal = if (ultraCompact) 5.dp else 8.dp, vertical = if (ultraCompact) 4.dp else 6.dp),
    ) {
        Text(
            text = headerText,
            color = accentColor.copy(alpha = 0.94f),
            maxLines = 1,
            style =
                TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = headerFontSize,
                    letterSpacing = 0.6.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            modifier = Modifier.padding(start = 2.dp, bottom = if (ultraCompact) 0.dp else 1.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            weekdayLabels.forEach { label ->
                Text(
                    text = label,
                    color = Color.White.copy(alpha = 0.42f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = weekdayFontSize,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val rowHeight = if (ultraCompact) 7.5.dp else 12.dp
        weeks.forEach { week ->
            Row(
                modifier = Modifier.fillMaxWidth().height(rowHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                week.forEach { day ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        if (day != null) {
                            val isToday = day == todayDay
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier =
                                    if (isToday) {
                                        Modifier
                                            .size(rowHeight)
                                            .clip(CircleShape)
                                            .background(accentColor)
                                    } else {
                                        Modifier
                                    },
                            ) {
                                Text(
                                    text = day.toString(),
                                    color = if (isToday) todayContentColor else Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    style =
                                        TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = dayFontSize,
                                            fontFeatureSettings = "tnum",
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
