/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.backup.BackupArchiveEntryPoint
import moe.rukamori.archivetune.profiles.AppProfile
import moe.rukamori.archivetune.profiles.AppProfiles
import moe.rukamori.archivetune.ui.component.CreateProfileDialog
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.ProfileAccentColorPicker
import moe.rukamori.archivetune.ui.component.ProfileAvatar
import moe.rukamori.archivetune.ui.component.ProfileAvatarRevision
import moe.rukamori.archivetune.ui.utils.appBarScrollBehavior
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.reportException

@Composable
fun ProfilesSettings(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = appBarScrollBehavior()
    val snapshot by remember(context) { AppProfiles.observe(context.applicationContext) }.collectAsStateWithLifecycle()
    val backupArchiveRepository =
        remember(context) {
            EntryPointAccessors
                .fromApplication(
                    context.applicationContext,
                    BackupArchiveEntryPoint::class.java,
                ).backupArchiveRepository()
        }

    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<AppProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<AppProfile?>(null) }
    var avatarTargetProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    var exportTargetProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    var isBackupBusy by rememberSaveable { mutableStateOf(false) }

    val exportProfileLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            val targetId = exportTargetProfileId
            exportTargetProfileId = null
            if (uri != null && targetId != null) {
                isBackupBusy = true
                scope.launch {
                    try {
                        backupArchiveRepository.exportSingleProfile(uri, targetId)
                        Toast
                            .makeText(
                                context,
                                R.string.profile_backup_exported,
                                Toast.LENGTH_SHORT,
                            ).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                        Toast
                            .makeText(
                                context,
                                R.string.profile_backup_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                    } finally {
                        isBackupBusy = false
                    }
                }
            }
        }

    val importProfileLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                isBackupBusy = true
                scope.launch {
                    try {
                        val imported = backupArchiveRepository.importSingleProfile(uri)
                        ProfileAvatarRevision.intValue += 1
                        Toast
                            .makeText(
                                context,
                                context.getString(R.string.profile_backup_imported, imported.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                        Toast
                            .makeText(
                                context,
                                R.string.profile_backup_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                    } finally {
                        isBackupBusy = false
                    }
                }
            }
        }

    val avatarPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val targetId = avatarTargetProfileId
            avatarTargetProfileId = null
            if (uri != null && targetId != null) {
                scope.launch {
                    val savedPath =
                        withContext(Dispatchers.IO) {
                            val copied = AppProfiles.copyAvatarFromUri(context, targetId, uri)
                            if (copied != null) {
                                AppProfiles.updateProfileAvatar(context, targetId, copied)
                            }
                            copied
                        }
                    if (savedPath != null) {
                        ProfileAvatarRevision.intValue += 1
                    } else {
                        Toast
                            .makeText(
                                context,
                                R.string.profile_avatar_update_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                    }
                }
            }
        }

    fun pickAvatarFor(profile: AppProfile) {
        avatarTargetProfileId = profile.id
        avatarPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val colors = MaterialTheme.colorScheme
    val canDelete = snapshot.profiles.size > 1

    Scaffold(
        modifier =
            Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.profiles),
                        fontWeight = FontWeight.Bold,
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
                colors =
                    TopAppBarDefaults.largeTopAppBarColors(
                        containerColor = colors.surface,
                        scrolledContainerColor = colors.surfaceContainer,
                    ),
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.add),
                        contentDescription = null,
                    )
                },
                text = { Text(text = stringResource(R.string.profile_create)) },
                modifier =
                    Modifier.windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    ),
            contentPadding =
                PaddingValues(
                    start = SettingsDimensions.ScreenHorizontalPadding,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    end = SettingsDimensions.ScreenHorizontalPadding,
                    bottom = SettingsDimensions.ScreenBottomPadding + 88.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "intro") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier =
                        Modifier
                            .widthIn(max = SettingsDimensions.HubContentMaxWidth)
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.profiles_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = {
                            importProfileLauncher.launch(
                                arrayOf("application/zip", "application/octet-stream"),
                            )
                        },
                        enabled = !isBackupBusy,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.restore),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.profile_backup_import),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            items(snapshot.profiles, key = { it.id }) { profile ->
                val isActive = profile.id == snapshot.activeProfileId
                ProfileSettingsCard(
                    profile = profile,
                    isActive = isActive,
                    canDelete = canDelete,
                    isBackupBusy = isBackupBusy,
                    onAvatarClick = { pickAvatarFor(profile) },
                    onSwitch = {
                        Toast
                            .makeText(
                                context,
                                context.getString(R.string.profile_switched_to, profile.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        AppProfiles.switchProfileAndRestart(context, profile.id)
                    },
                    onChangePicture = { pickAvatarFor(profile) },
                    onRemovePicture = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                AppProfiles.deleteAvatar(context, profile.id)
                                AppProfiles.updateProfileAvatar(context, profile.id, null)
                            }
                            ProfileAvatarRevision.intValue += 1
                        }
                    },
                    onRename = { renameTarget = profile },
                    onExportBackup = {
                        exportTargetProfileId = profile.id
                        val safeId = AppProfiles.sanitizeProfileId(profile.id)
                        exportProfileLauncher.launch("archivetune-profile-$safeId.zip")
                    },
                    onAccentChange = { argb ->
                        scope.launch(Dispatchers.IO) {
                            AppProfiles.updateProfileAccent(context, profile.id, argb)
                        }
                    },
                    onDiscoveryBiasChange = { bias ->
                        scope.launch(Dispatchers.IO) {
                            AppProfiles.updateProfileDiscoveryBias(context, profile.id, bias)
                        }
                    },
                    onDelete = { deleteTarget = profile },
                    modifier =
                        Modifier
                            .widthIn(max = SettingsDimensions.HubContentMaxWidth)
                            .fillMaxWidth(),
                )
            }

            if (!canDelete) {
                item(key = "last_guard") {
                    Text(
                        text = stringResource(R.string.profile_delete_last_guard),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier =
                            Modifier
                                .widthIn(max = SettingsDimensions.HubContentMaxWidth)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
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
                scope.launch {
                    val created =
                        withContext(Dispatchers.IO) {
                            AppProfiles.createProfile(context, name, avatarUri, accentColorArgb)
                        }
                    ProfileAvatarRevision.intValue += 1
                    if (switchImmediately) {
                        Toast
                            .makeText(
                                context,
                                context.getString(R.string.profile_switched_to, created.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                        AppProfiles.switchProfileAndRestart(context, created.id)
                    } else {
                        Toast
                            .makeText(
                                context,
                                context.getString(R.string.profile_created, created.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                    }
                }
            },
            defaultSwitchImmediately = false,
        )
    }

    renameTarget?.let { target ->
        RenameProfileDialog(
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                scope.launch(Dispatchers.IO) {
                    AppProfiles.renameProfile(context, target.id, newName)
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(text = stringResource(R.string.profile_delete_confirm_title, target.name))
            },
            text = {
                Text(text = stringResource(R.string.profile_delete_confirm_message))
            },
            confirmButton = {
                Button(
                    onClick = {
                        val wasActive = target.id == snapshot.activeProfileId
                        deleteTarget = null
                        scope.launch {
                            val deleted =
                                withContext(Dispatchers.IO) {
                                    AppProfiles.deleteProfile(context, target.id)
                                }
                            if (deleted) {
                                ProfileAvatarRevision.intValue += 1
                                if (wasActive) {
                                    val nextActiveId = AppProfiles.getActiveProfileId(context)
                                    val nextName = AppProfiles.getActiveProfile(context).name
                                    Toast
                                        .makeText(
                                            context,
                                            context.getString(R.string.profile_switched_to, nextName),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    AppProfiles.switchProfileAndRestart(context, nextActiveId)
                                }
                            }
                        }
                    },
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.error,
                            contentColor = colors.onError,
                        ),
                ) {
                    Text(text = stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ProfileSettingsCard(
    profile: AppProfile,
    isActive: Boolean,
    canDelete: Boolean,
    isBackupBusy: Boolean,
    onAvatarClick: () -> Unit,
    onSwitch: () -> Unit,
    onChangePicture: () -> Unit,
    onRemovePicture: () -> Unit,
    onRename: () -> Unit,
    onExportBackup: () -> Unit,
    onAccentChange: (Long?) -> Unit,
    onDiscoveryBiasChange: (Float) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val hasPicture = !profile.avatarPath.isNullOrBlank()
    val persistedBias = if (profile.discoveryBias.isFinite()) profile.discoveryBias.coerceIn(0f, 1f) else 0.5f
    var discoveryBias by remember(profile.id, persistedBias) { mutableFloatStateOf(persistedBias) }
    val discoveryModeLabel =
        stringResource(
            when {
                discoveryBias < 0.34f -> R.string.profile_discovery_favorites
                discoveryBias > 0.66f -> R.string.profile_discovery_discover
                else -> R.string.profile_discovery_balanced
            },
        )

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color =
            if (isActive) {
                colors.primaryContainer.copy(alpha = 0.55f)
            } else {
                colors.surfaceContainer
            },
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onAvatarClick),
                ) {
                    ProfileAvatar(
                        profile = profile,
                        size = 56.dp,
                        containerColor =
                            if (isActive) colors.primary else colors.secondaryContainer,
                        contentColor =
                            if (isActive) colors.onPrimary else colors.onSecondaryContainer,
                        showPersonFallback = false,
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerHighest),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.image),
                            contentDescription = stringResource(R.string.profile_change_picture),
                            tint = colors.onSurface,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isActive) {
                        Surface(
                            shape = CircleShape,
                            color = colors.primary,
                            contentColor = colors.onPrimary,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.check),
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.profile_active),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                if (!isActive) {
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onSwitch,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(text = stringResource(R.string.profile_switch_to))
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
            ) {
                OutlinedButton(
                    onClick = onChangePicture,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.image),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text =
                            stringResource(
                                if (hasPicture) R.string.profile_change_picture else R.string.profile_set_picture,
                            ),
                        maxLines = 1,
                    )
                }

                if (hasPicture) {
                    OutlinedButton(
                        onClick = onRemovePicture,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.hide_image),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.profile_remove_picture),
                            maxLines = 1,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onRename,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.profile_rename),
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = onExportBackup,
                    enabled = !isBackupBusy,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.backup),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.profile_backup_export),
                        maxLines = 1,
                    )
                }

                OutlinedButton(
                    onClick = onDelete,
                    enabled = canDelete,
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = colors.error,
                        ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.delete),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.delete),
                        maxLines = 1,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.profile_discovery_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = discoveryModeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
                Slider(
                    value = discoveryBias,
                    onValueChange = { discoveryBias = it.coerceIn(0f, 1f) },
                    onValueChangeFinished = { onDiscoveryBiasChange(discoveryBias) },
                    valueRange = 0f..1f,
                    steps = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.profile_discovery_favorites),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.profile_discovery_discover),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.profile_accent_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                ProfileAccentColorPicker(
                    selectedColorArgb = profile.accentColorArgb,
                    onSelect = onAccentChange,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun RenameProfileDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var showError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.profile_rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (showError && it.isNotBlank()) showError = false
                },
                label = { Text(stringResource(R.string.profile_name)) },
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
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        showError = true
                    } else {
                        onConfirm(trimmed)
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
