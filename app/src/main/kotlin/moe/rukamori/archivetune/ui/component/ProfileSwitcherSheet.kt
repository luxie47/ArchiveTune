/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.component

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.profiles.AppProfile
import moe.rukamori.archivetune.profiles.PROFILE_ACCENT_PRESETS
import java.io.File

internal val ProfileAvatarRevision = mutableIntStateOf(0)

@Composable
fun ProfileAvatar(
    profile: AppProfile,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = 0.dp,
    showPersonFallback: Boolean = false,
) {
    val context = LocalContext.current
    val revision = ProfileAvatarRevision.intValue
    val avatarPath = profile.avatarPath?.takeIf { it.isNotBlank() }
    val imageRequest =
        remember(avatarPath, revision, context) {
            avatarPath?.let { path ->
                val cacheKey = "$path:$revision"
                ImageRequest
                    .Builder(context)
                    .data(File(path))
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .build()
            }
        }
    val initial =
        remember(profile.name) {
            profile.name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
        }
    val resolvedBorderColor =
        if (borderColor != Color.Unspecified) {
            borderColor
        } else if (profile.accentColorArgb != null) {
            Color(profile.accentColorArgb)
        } else {
            Color.Unspecified
        }
    val resolvedBorderWidth =
        if (borderWidth > 0.dp) {
            borderWidth
        } else if (resolvedBorderColor != Color.Unspecified && profile.accentColorArgb != null) {
            2.dp
        } else {
            0.dp
        }
    val borderedModifier =
        if (resolvedBorderWidth > 0.dp && resolvedBorderColor != Color.Unspecified) {
            modifier
                .size(size)
                .clip(CircleShape)
                .border(resolvedBorderWidth, resolvedBorderColor, CircleShape)
                .background(containerColor)
        } else {
            modifier
                .size(size)
                .clip(CircleShape)
                .background(containerColor)
        }

    Box(
        contentAlignment = Alignment.Center,
        modifier = borderedModifier,
    ) {
        if (showPersonFallback || initial.isEmpty()) {
            Icon(
                painter = painterResource(R.drawable.person),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(size * 0.56f),
            )
        } else {
            Text(
                text = initial,
                style =
                    if (size >= 48.dp) {
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    } else if (size >= 36.dp) {
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    },
                color = contentColor,
                maxLines = 1,
            )
        }

        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
fun ProfileSwitcherSheet(
    profiles: List<AppProfile>,
    activeProfileId: String,
    sleepTimerActive: Boolean,
    onDismiss: () -> Unit,
    onSelectProfile: (AppProfile) -> Unit,
    onCreateProfile: (name: String, avatarUri: Uri?, accentColorArgb: Long?, switchImmediately: Boolean) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onStopSleepTimer: (() -> Unit)? = null,
    onManageProfiles: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    fun hideSheet(afterHide: (() -> Unit)? = null) {
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            if (!sheetState.isVisible) {
                latestOnDismiss()
                afterHide?.invoke()
            }
        }
    }

    BackAwareModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 4.dp, bottom = 24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.profiles).uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.profile_switcher_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.profile_double_tap_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        hideSheet(onManageProfiles)
                    },
                    colors =
                        IconButtonDefaults.iconButtonColors(
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface,
                        ),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.settings),
                        contentDescription = stringResource(R.string.profile_manage),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Column(
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                modifier = Modifier.fillMaxWidth(),
            ) {
                profiles.forEachIndexed { index, profile ->
                    val isActive = profile.id == activeProfileId
                    SegmentedListItem(
                        onClick = {
                            if (isActive) {
                                hideSheet()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                hideSheet { onSelectProfile(profile) }
                            }
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = profiles.size),
                        colors =
                            ListItemDefaults.segmentedColors(
                                containerColor =
                                    if (isActive) {
                                        colors.primaryContainer
                                    } else {
                                        colors.surfaceContainer
                                    },
                                contentColor =
                                    if (isActive) {
                                        colors.onPrimaryContainer
                                    } else {
                                        colors.onSurface
                                    },
                            ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
                        leadingContent = {
                            ProfileAvatar(
                                profile = profile,
                                size = 44.dp,
                                containerColor =
                                    if (isActive) colors.primary else colors.secondaryContainer,
                                contentColor =
                                    if (isActive) colors.onPrimary else colors.onSecondaryContainer,
                                showPersonFallback = false,
                            )
                        },
                        supportingContent =
                            if (isActive) {
                                {
                                    Text(
                                        text = stringResource(R.string.profile_active),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                                        maxLines = 1,
                                    )
                                }
                            } else {
                                null
                            },
                        trailingContent = {
                            if (isActive) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier =
                                        Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.primary),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.check),
                                        contentDescription = stringResource(R.string.profile_active),
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        },
                    ) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (profiles.size <= 1) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.profile_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = { showCreateDialog = true },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_create),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        hideSheet(onOpenSleepTimer)
                    },
                    shapes = ButtonDefaults.shapes(),
                    colors =
                        if (sleepTimerActive) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.tertiaryContainer,
                                contentColor = colors.onTertiaryContainer,
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colors.surfaceContainerHigh,
                                contentColor = colors.onSurface,
                            )
                        },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.bedtime),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sleep_timer),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (sleepTimerActive && onStopSleepTimer != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.tertiaryContainer.copy(alpha = 0.7f),
                    contentColor = colors.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.timer),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.profile_sleep_timer_active),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                                onStopSleepTimer()
                            },
                        ) {
                            Text(text = stringResource(R.string.profile_sleep_timer_cancel))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Surface(
                onClick = { hideSheet(onManageProfiles) },
                shape = RoundedCornerShape(20.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.multi_user),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.profile_manage),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        painter = painterResource(R.drawable.navigate_next),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProfileDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, avatarUri, accentColorArgb, switchImmediately ->
                showCreateDialog = false
                hideSheet { onCreateProfile(name, avatarUri, accentColorArgb, switchImmediately) }
            },
        )
    }
}

@Composable
internal fun ProfileAccentColorPicker(
    selectedColorArgb: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.horizontalScroll(rememberScrollState()),
    ) {
        val isDefault = selectedColorArgb == null
        Surface(
            onClick = { onSelect(null) },
            shape = CircleShape,
            color = if (isDefault) colors.primaryContainer else colors.surfaceContainerHigh,
            modifier =
                Modifier
                    .heightIn(min = 32.dp)
                    .then(
                        if (isDefault) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier,
                    ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.profile_accent_default),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isDefault) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        PROFILE_ACCENT_PRESETS.forEach { argb ->
            val selected = selectedColorArgb == argb
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .then(
                            if (selected) Modifier.border(2.5.dp, colors.onSurface, CircleShape) else Modifier,
                        )
                        .clickable(role = Role.RadioButton) { onSelect(argb) },
            ) {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.check),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun CreateProfileDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, avatarUri: Uri?, accentColorArgb: Long?, switchImmediately: Boolean) -> Unit,
    defaultSwitchImmediately: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    var name by rememberSaveable { mutableStateOf("") }
    var selectedAvatarUri by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAccentArgb by rememberSaveable { mutableStateOf<Long?>(null) }
    var switchImmediately by rememberSaveable { mutableStateOf(defaultSwitchImmediately) }
    var showError by rememberSaveable { mutableStateOf(false) }

    val photoPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                selectedAvatarUri = uri.toString()
            }
        }

    val previewUri = remember(selectedAvatarUri) { selectedAvatarUri?.let(Uri::parse) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.profile_create)) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(colors.secondaryContainer)
                            .clickable(role = Role.Button) {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                ) {
                    if (previewUri != null) {
                        AsyncImage(
                            model = previewUri,
                            contentDescription = stringResource(R.string.profile_picture),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.image),
                            contentDescription = stringResource(R.string.profile_set_picture),
                            tint = colors.onSecondaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    ) {
                        Text(
                            text =
                                stringResource(
                                    if (previewUri == null) R.string.profile_set_picture else R.string.profile_change_picture,
                                ),
                        )
                    }
                    if (previewUri != null) {
                        TextButton(onClick = { selectedAvatarUri = null }) {
                            Text(text = stringResource(R.string.profile_remove_picture))
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showError && it.isNotBlank()) showError = false
                    },
                    label = { Text(stringResource(R.string.profile_name)) },
                    placeholder = { Text(stringResource(R.string.profile_name_hint)) },
                    singleLine = true,
                    isError = showError,
                    supportingText =
                        if (showError) {
                            { Text(stringResource(R.string.profile_name_empty_error)) }
                        } else {
                            null
                        },
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.profile_accent_color),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    ProfileAccentColorPicker(
                        selectedColorArgb = selectedAccentArgb,
                        onSelect = { selectedAccentArgb = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Checkbox) { switchImmediately = !switchImmediately }
                            .padding(vertical = 4.dp),
                ) {
                    Checkbox(
                        checked = switchImmediately,
                        onCheckedChange = { switchImmediately = it },
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.profile_create_and_switch),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        showError = true
                    } else {
                        onCreate(trimmed, previewUri, selectedAccentArgb, switchImmediately)
                    }
                },
            ) {
                Text(text = stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}
