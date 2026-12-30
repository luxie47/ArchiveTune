/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.db.InternalDatabase
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.extensions.zipInputStream
import moe.rukamori.archivetune.extensions.zipOutputStream
import moe.rukamori.archivetune.profiles.AppProfile
import moe.rukamori.archivetune.profiles.AppProfiles
import moe.rukamori.archivetune.profiles.DEFAULT_PROFILE_ID
import moe.rukamori.archivetune.profiles.ProfileSnapshot
import moe.rukamori.archivetune.updates.WhatsNewRepository
import moe.rukamori.archivetune.utils.dataStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Serializable
private data class ProfilesBackupPayload(
    val activeProfileId: String,
    val profiles: List<AppProfile>,
)

@Serializable
data class SingleProfileBackupPayload(
    val profile: AppProfile,
    val blockedSongsJson: String = "[]",
    val speedDialSongIds: String? = null,
    val equalizerSelectedId: String? = null,
    val skippedSongsJson: String? = null,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackupArchiveEntryPoint {
    fun backupArchiveRepository(): BackupArchiveRepository
}

enum class BackupArchiveStep {
    EXPORT_SETTINGS,
    CHECKPOINT_DATABASE,
    COPY_DATABASE_FILE,
}

data class BackupArchiveProgress(
    val step: BackupArchiveStep,
    val fileName: String? = null,
    val percent: Int,
    val indeterminate: Boolean,
)

@Singleton
class BackupArchiveRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
        private val operationCoordinator: BackupOperationCoordinator,
        private val modules: moe.rukamori.archivetune.modules.ModuleRepository,
    ) {
        suspend fun createBackup(
            uri: Uri,
            categories: Set<BackupArchiveCategory>,
            onProgress: (BackupArchiveProgress) -> Unit = {},
        ) = withContext(Dispatchers.IO) {
            operationCoordinator.withLock {
                require(categories.isNotEmpty()) { "At least one backup category is required" }

                val includeSettings = BackupArchiveCategory.SETTINGS in categories
                val includeAccount = BackupArchiveCategory.ACCOUNT in categories
                val includeLibrary = BackupArchiveCategory.LIBRARY in categories
                val settingsExcludedKeys = if (includeAccount) emptySet() else ACCOUNT_PREFERENCE_KEYS
                val activeProfileId = AppProfiles.getActiveProfileId(context)
                val activeDbName = AppProfiles.databaseNameFor(activeProfileId)
                val profiles = AppProfiles.getProfiles(context)
                val avatarFiles =
                    if (includeSettings || includeLibrary) {
                        AppProfiles
                            .avatarDirectory(context)
                            .listFiles()
                            ?.filter { it.isFile }
                            .orEmpty()
                    } else {
                        emptyList()
                    }
                val profileDbBaseFiles =
                    if (includeLibrary) {
                        collectProfileDatabaseFiles(profiles, activeDbName)
                    } else {
                        emptyList()
                    }
                val estimatedDbFiles =
                    profileDbBaseFiles.flatMap { baseFile ->
                        listOf(baseFile, File("${baseFile.absolutePath}-wal")).filter { it.exists() }
                    }

                val totalUnits =
                    (if (includeSettings) 3 else 0) +
                        avatarFiles.size +
                        (if (includeLibrary) 1 else 0) +
                        estimatedDbFiles.size
                val unitSpan = 100f / totalUnits.coerceAtLeast(1)
                var completedUnits = 0
                var lastProgress: BackupArchiveProgress? = null

                fun emit(
                    step: BackupArchiveStep,
                    fileName: String? = null,
                    unitFraction: Float = 0f,
                    indeterminate: Boolean = false,
                ) {
                    val progress =
                        BackupArchiveProgress(
                            step = step,
                            fileName = fileName,
                            percent =
                                ((completedUnits + unitFraction.coerceIn(0f, 1f)) * unitSpan)
                                    .roundToInt()
                                    .coerceIn(0, 100),
                            indeterminate = indeterminate,
                        )
                    if (progress != lastProgress) {
                        lastProgress = progress
                        onProgress(progress)
                    }
                }

                val output =
                    context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("Failed to open backup destination")
                output.buffered().zipOutputStream().use { zipStream ->
                    if (includeSettings) {
                        emit(BackupArchiveStep.EXPORT_SETTINGS, indeterminate = true)
                        zipStream.putNextEntry(ZipEntry(SETTINGS_XML_FILENAME))
                        writeSettingsToXml(zipStream, settingsExcludedKeys)
                        zipStream.closeEntry()
                        completedUnits++
                        zipStream.putNextEntry(ZipEntry(moe.rukamori.archivetune.modules.ModuleRepository.BACKUP_ENTRY))
                        zipStream.write(modules.exportPortable())
                        zipStream.closeEntry()
                        completedUnits++
                        zipStream.putNextEntry(ZipEntry(PROFILES_BACKUP_ENTRY))
                        zipStream.write(encodeProfilesBackup(activeProfileId, profiles).toByteArray(Charsets.UTF_8))
                        zipStream.closeEntry()
                        completedUnits++
                    }

                    val buffer = ByteArray(BUFFER_SIZE)
                    avatarFiles.forEach { avatarFile ->
                        currentCoroutineContext().ensureActive()
                        zipStream.putNextEntry(ZipEntry("$PROFILES_AVATAR_PREFIX${avatarFile.name}"))
                        FileInputStream(avatarFile).use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                zipStream.write(buffer, 0, read)
                            }
                        }
                        zipStream.closeEntry()
                        completedUnits++
                    }

                    if (includeLibrary) {
                        emit(BackupArchiveStep.CHECKPOINT_DATABASE, indeterminate = true)
                        database.awaitIdle()
                        database.checkpoint()
                        profileDbBaseFiles
                            .filterNot { it.name == activeDbName }
                            .forEach { inactiveDb -> checkpointInactiveDatabase(inactiveDb) }
                        completedUnits++

                        val activeDbFile = profileDbBaseFiles.firstOrNull { it.name == activeDbName }
                        val inactiveDbFiles = profileDbBaseFiles.filterNot { it.name == activeDbName }

                        suspend fun writeDatabaseFile(file: File) {
                            val fileSize = file.length().coerceAtLeast(1L)
                            var bytesCopied = 0L
                            emit(BackupArchiveStep.COPY_DATABASE_FILE, file.name)
                            zipStream.putNextEntry(ZipEntry(file.name))
                            FileInputStream(file).use { input ->
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    zipStream.write(buffer, 0, read)
                                    bytesCopied += read
                                    emit(
                                        step = BackupArchiveStep.COPY_DATABASE_FILE,
                                        fileName = file.name,
                                        unitFraction = bytesCopied.toFloat() / fileSize.toFloat(),
                                    )
                                }
                            }
                            zipStream.closeEntry()
                            completedUnits++
                        }

                        if (activeDbFile != null) {
                            val connection = database.openHelper.writableDatabase
                            connection.beginTransactionNonExclusive()
                            try {
                                listOf(activeDbFile, File("${activeDbFile.absolutePath}-wal"))
                                    .filter { it.exists() }
                                    .forEach { writeDatabaseFile(it) }
                            } finally {
                                connection.endTransaction()
                            }
                        }

                        inactiveDbFiles.forEach { baseFile ->
                            listOf(baseFile, File("${baseFile.absolutePath}-wal"))
                                .filter { it.exists() }
                                .forEach { writeDatabaseFile(it) }
                        }
                    }
                }
            }
        }

        suspend fun restoreProfileArchive(
            uri: Uri,
            includeLibrary: Boolean = true,
            includeSettings: Boolean = true,
            skipDatabaseNames: Set<String> = emptySet(),
        ): Int =
            withContext(Dispatchers.IO) {
                operationCoordinator.withLock {
                    restoreProfileArchiveUnlocked(
                        uri = uri,
                        includeLibrary = includeLibrary,
                        includeSettings = includeSettings,
                        skipDatabaseNames = skipDatabaseNames,
                    )
                }
            }

        suspend fun restoreProfileArchiveUnlocked(
            uri: Uri,
            includeLibrary: Boolean = true,
            includeSettings: Boolean = true,
            skipDatabaseNames: Set<String> = emptySet(),
        ): Int =
            withContext(Dispatchers.IO) {
                var restoredProfilesPayload: ProfileSnapshot? = null
                val restoredAvatarNames = mutableMapOf<String, File>()
                val restoredDbFiles = mutableSetOf<String>()
                val dbDir = context.getDatabasePath(InternalDatabase.DB_NAME).parentFile
                    ?: throw IllegalStateException("Database directory unavailable")
                if (!dbDir.exists()) dbDir.mkdirs()

                val avatarDir = AppProfiles.avatarDirectory(context)
                val inputStream =
                    context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Failed to open backup archive")
                inputStream.use { stream ->
                    stream.zipInputStream().use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            currentCoroutineContext().ensureActive()
                            val name = entry.name
                            if (entry.isDirectory || !isSafeEntryName(name)) {
                                entry = zip.nextEntry
                                continue
                            }

                            when {
                                includeSettings && name == PROFILES_BACKUP_ENTRY -> {
                                    val bytes = zip.readBytesLimited(MAX_PROFILES_JSON_BYTES)
                                    restoredProfilesPayload = parseProfilesBackupJson(bytes.toString(Charsets.UTF_8))
                                }

                                (includeSettings || includeLibrary) && isProfileAvatarEntry(name) -> {
                                    val fileName = name.removePrefix(PROFILES_AVATAR_PREFIX)
                                    if (!avatarDir.exists()) avatarDir.mkdirs()
                                    val target = File(avatarDir, fileName)
                                    if (isInsideDirectory(avatarDir, target)) {
                                        FileOutputStream(target).use { out ->
                                            zip.copyTo(out)
                                            out.fd.sync()
                                        }
                                        restoredAvatarNames[fileName] = target
                                    }
                                }

                                includeLibrary && isProfileDatabaseEntry(name) -> {
                                    val baseName = baseDatabaseNameOf(name)
                                    if (baseName != null && baseName in skipDatabaseNames) {
                                        entry = zip.nextEntry
                                        continue
                                    }
                                    val target = File(dbDir, name)
                                    if (baseName != null && isInsideDirectory(dbDir, target)) {
                                        if (restoredDbFiles.add(baseName)) {
                                            listOf("-wal", "-shm", "-journal").forEach { suffix ->
                                                val sidecar = File(dbDir, "$baseName$suffix")
                                                if (sidecar.name != name && sidecar.exists()) {
                                                    sidecar.delete()
                                                }
                                            }
                                        }
                                        val tempTarget = File(dbDir, "$name.restore.tmp")
                                        FileOutputStream(tempTarget).use { out ->
                                            zip.copyTo(out)
                                            out.fd.sync()
                                        }
                                        if (target.exists()) target.delete()
                                        if (!tempTarget.renameTo(target)) {
                                            tempTarget.copyTo(target, overwrite = true)
                                            tempTarget.delete()
                                        }
                                    }
                                }
                            }
                            entry = zip.nextEntry
                        }
                    }
                }

                val snapshot = restoredProfilesPayload
                if (snapshot != null) {
                    val reconciled =
                        snapshot.profiles.map { profile ->
                            val safeId = AppProfiles.sanitizeProfileId(profile.id)
                            val expectedAvatar =
                                profile.avatarPath
                                    ?.let { File(it).name }
                                    ?.let { restoredAvatarNames[it] }
                                    ?: restoredAvatarNames["$safeId.jpg"]
                                    ?: File(avatarDir, "$safeId.jpg").takeIf { it.exists() }
                            profile.copy(avatarPath = expectedAvatar?.absolutePath)
                        }
                    AppProfiles.restoreSnapshot(context, reconciled, snapshot.activeProfileId)
                    reconciled.size
                } else if (restoredAvatarNames.isNotEmpty()) {
                    val current = AppProfiles.getProfiles(context)
                    current.forEach { profile ->
                        val safeId = AppProfiles.sanitizeProfileId(profile.id)
                        restoredAvatarNames["$safeId.jpg"]?.let { avatarFile ->
                            AppProfiles.updateProfileAvatar(context, profile.id, avatarFile.absolutePath)
                        }
                    }
                    current.size
                } else {
                    AppProfiles.getProfiles(context).size
                }
            }

        suspend fun exportSingleProfile(
            uri: Uri,
            profileId: String,
        ) = withContext(Dispatchers.IO) {
            operationCoordinator.withLock {
                val profiles = AppProfiles.getProfiles(context)
                val profile =
                    profiles.firstOrNull { it.id == profileId }
                        ?: throw IllegalArgumentException("Profile not found: $profileId")
                val safeId = AppProfiles.sanitizeProfileId(profile.id)
                val activeSafeId = AppProfiles.sanitizeProfileId(AppProfiles.getActiveProfileId(context))
                val isTargetActive = activeSafeId == safeId

                val preferences = context.dataStore.data.first()
                val payload =
                    SingleProfileBackupPayload(
                        profile = profile.copy(id = safeId),
                        blockedSongsJson = AppProfiles.exportBlockedSongsJson(context, safeId),
                        speedDialSongIds = preferences[AppProfiles.speedDialKeyFor(safeId)],
                        equalizerSelectedId = preferences[AppProfiles.equalizerSelectedKeyFor(safeId)],
                        skippedSongsJson = preferences[AppProfiles.skippedSongsKeyFor(safeId)],
                    )

                val dbFile = context.getDatabasePath(AppProfiles.databaseNameFor(safeId))
                val avatarDir = AppProfiles.avatarDirectory(context)
                val avatarFile =
                    profile.avatarPath
                        ?.takeIf { it.isNotBlank() }
                        ?.let { File(it) }
                        ?.takeIf { it.exists() && it.isFile && isInsideDirectory(avatarDir, it) }
                        ?: File(avatarDir, "$safeId.jpg").takeIf { it.exists() && it.isFile && isInsideDirectory(avatarDir, it) }

                val output =
                    context.contentResolver.openOutputStream(uri, "wt")
                        ?: throw IllegalStateException("Failed to open backup destination")
                output.buffered().zipOutputStream().use { zipStream ->
                    zipStream.putNextEntry(ZipEntry(SINGLE_PROFILE_BACKUP_ENTRY))
                    zipStream.write(profilesJson.encodeToString(payload).toByteArray(Charsets.UTF_8))
                    zipStream.closeEntry()

                    val buffer = ByteArray(BUFFER_SIZE)
                    if (avatarFile != null) {
                        currentCoroutineContext().ensureActive()
                        zipStream.putNextEntry(ZipEntry("$PROFILES_AVATAR_PREFIX$safeId.jpg"))
                        FileInputStream(avatarFile).use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                zipStream.write(buffer, 0, read)
                            }
                        }
                        zipStream.closeEntry()
                    }

                    if (dbFile.exists() && dbFile.isFile) {
                        if (isTargetActive) {
                            database.awaitIdle()
                            database.checkpoint()
                        } else {
                            checkpointInactiveDatabase(dbFile)
                        }

                        suspend fun writeDatabaseFile(file: File) {
                            zipStream.putNextEntry(ZipEntry(file.name))
                            FileInputStream(file).use { input ->
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    zipStream.write(buffer, 0, read)
                                }
                            }
                            zipStream.closeEntry()
                        }

                        if (isTargetActive) {
                            val connection = database.openHelper.writableDatabase
                            connection.beginTransactionNonExclusive()
                            try {
                                listOf(dbFile, File("${dbFile.absolutePath}-wal"))
                                    .filter { it.exists() && it.isFile }
                                    .forEach { writeDatabaseFile(it) }
                            } finally {
                                connection.endTransaction()
                            }
                        } else {
                            listOf(dbFile, File("${dbFile.absolutePath}-wal"))
                                .filter { it.exists() && it.isFile }
                                .forEach { writeDatabaseFile(it) }
                        }
                    }
                }
            }
        }

        suspend fun importSingleProfile(uri: Uri): AppProfile =
            withContext(Dispatchers.IO) {
                operationCoordinator.withLock {
                    val dbDir =
                        context.getDatabasePath(InternalDatabase.DB_NAME).parentFile
                            ?: throw IllegalStateException("Database directory unavailable")
                    if (!dbDir.exists()) dbDir.mkdirs()

                    val avatarDir = AppProfiles.avatarDirectory(context)
                    val existingIds = AppProfiles.getProfiles(context).mapTo(HashSet()) { it.id }
                    var newId = AppProfiles.generateProfileId()
                    while (newId in existingIds || newId == DEFAULT_PROFILE_ID) {
                        newId = AppProfiles.generateProfileId()
                    }

                    val tempFiles = mutableListOf<File>()
                    val stagedAvatars = LinkedHashMap<String, File>()
                    val stagedDbFiles = LinkedHashMap<String, Pair<File?, File?>>()
                    var parsedPayload: SingleProfileBackupPayload? = null

                    try {
                        val inputStream =
                            context.contentResolver.openInputStream(uri)
                                ?: throw IllegalStateException("Failed to open backup archive")
                        inputStream.use { stream ->
                            stream.zipInputStream().use { zip ->
                                var entry = zip.nextEntry
                                while (entry != null) {
                                    currentCoroutineContext().ensureActive()
                                    val name = entry.name
                                    if (entry.isDirectory || !isSafeEntryName(name)) {
                                        entry = zip.nextEntry
                                        continue
                                    }

                                    when {
                                        name == SINGLE_PROFILE_BACKUP_ENTRY -> {
                                            val bytes = zip.readBytesLimited(MAX_PROFILES_JSON_BYTES)
                                            parsedPayload =
                                                profilesJson.decodeFromString<SingleProfileBackupPayload>(
                                                    bytes.toString(Charsets.UTF_8),
                                                )
                                        }

                                        isProfileAvatarEntry(name) -> {
                                            val fileName = name.removePrefix(PROFILES_AVATAR_PREFIX)
                                            if (fileName !in stagedAvatars && stagedAvatars.size < MAX_STAGED_SINGLE_ENTRIES) {
                                                if (!avatarDir.exists()) avatarDir.mkdirs()
                                                val tempAvatar = File(avatarDir, "single_import_${newId}_${stagedAvatars.size}.tmp")
                                                if (isInsideDirectory(avatarDir, tempAvatar)) {
                                                    tempFiles.add(tempAvatar)
                                                    copyLimitedToFile(zip, tempAvatar, MAX_SINGLE_AVATAR_BYTES)
                                                    stagedAvatars[fileName] = tempAvatar
                                                }
                                            }
                                        }

                                        isProfileDatabaseEntry(name) -> {
                                            val baseName = baseDatabaseNameOf(name)
                                            val isWal = name.endsWith("-wal")
                                            val isBase = baseName == name
                                            if (
                                                baseName != null &&
                                                (isBase || isWal) &&
                                                (baseName in stagedDbFiles || stagedDbFiles.size < MAX_STAGED_SINGLE_ENTRIES)
                                            ) {
                                                val existingPair = stagedDbFiles[baseName] ?: (null to null)
                                                val alreadyStaged = if (isWal) existingPair.second != null else existingPair.first != null
                                                if (!alreadyStaged) {
                                                    val suffix = if (isWal) "wal" else "db"
                                                    val tempDb = File(dbDir, "single_import_${newId}_${stagedDbFiles.size}_$suffix.tmp")
                                                    if (isInsideDirectory(dbDir, tempDb)) {
                                                        tempFiles.add(tempDb)
                                                        val buffer = ByteArray(BUFFER_SIZE)
                                                        FileOutputStream(tempDb).use { out ->
                                                            while (true) {
                                                                currentCoroutineContext().ensureActive()
                                                                val read = zip.read(buffer)
                                                                if (read <= 0) break
                                                                out.write(buffer, 0, read)
                                                            }
                                                            out.fd.sync()
                                                        }
                                                        stagedDbFiles[baseName] =
                                                            if (isWal) {
                                                                existingPair.first to tempDb
                                                            } else {
                                                                tempDb to existingPair.second
                                                            }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    entry = zip.nextEntry
                                }
                            }
                        }

                        val payload =
                            parsedPayload
                                ?: throw IllegalStateException("Backup archive is missing $SINGLE_PROFILE_BACKUP_ENTRY")
                        val sourceSafeId = AppProfiles.sanitizeProfileId(payload.profile.id)
                        val sourceDbName = AppProfiles.databaseNameFor(sourceSafeId)
                        val selectedDbPair =
                            stagedDbFiles[sourceDbName]
                                ?: stagedDbFiles.values.singleOrNull()
                        val stagedBaseDb = selectedDbPair?.first
                        if (stagedBaseDb != null) {
                            val newDbName = AppProfiles.databaseNameFor(newId)
                            val targetDb = File(dbDir, newDbName)
                            if (!isInsideDirectory(dbDir, targetDb)) {
                                throw IllegalStateException("Resolved database destination escaped directory")
                            }
                            listOf("-wal", "-shm", "-journal").forEach { suffix ->
                                val sidecar = File(dbDir, "$newDbName$suffix")
                                if (sidecar.exists() && isInsideDirectory(dbDir, sidecar)) {
                                    sidecar.delete()
                                }
                            }
                            moveFileReplacing(stagedBaseDb, targetDb)
                            selectedDbPair.second?.let { stagedWal ->
                                val targetWal = File(dbDir, "$newDbName-wal")
                                if (isInsideDirectory(dbDir, targetWal)) {
                                    moveFileReplacing(stagedWal, targetWal)
                                }
                            }
                        }

                        val selectedAvatar =
                            stagedAvatars["$sourceSafeId.jpg"]
                                ?: payload.profile.avatarPath
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { File(it).name }
                                    ?.let { stagedAvatars[it] }
                                ?: stagedAvatars.values.singleOrNull()
                        val finalAvatarPath =
                            selectedAvatar?.let { tempAvatar ->
                                if (!avatarDir.exists()) avatarDir.mkdirs()
                                val targetAvatar = File(avatarDir, "$newId.jpg")
                                if (isInsideDirectory(avatarDir, targetAvatar)) {
                                    moveFileReplacing(tempAvatar, targetAvatar)
                                    targetAvatar.absolutePath
                                } else {
                                    null
                                }
                            }

                        if (
                            payload.speedDialSongIds != null ||
                            payload.equalizerSelectedId != null ||
                            payload.skippedSongsJson != null
                        ) {
                            context.dataStore.edit { prefs ->
                                payload.speedDialSongIds?.let { prefs[AppProfiles.speedDialKeyFor(newId)] = it }
                                payload.equalizerSelectedId?.let { prefs[AppProfiles.equalizerSelectedKeyFor(newId)] = it }
                                payload.skippedSongsJson?.let { prefs[AppProfiles.skippedSongsKeyFor(newId)] = it }
                            }
                        }
                        AppProfiles.importBlockedSongsJson(context, newId, payload.blockedSongsJson)

                        val imported =
                            AppProfile(
                                id = newId,
                                name = payload.profile.name.trim(),
                                avatarPath = finalAvatarPath,
                                createdAt =
                                    if (payload.profile.createdAt > 0L) {
                                        payload.profile.createdAt
                                    } else {
                                        System.currentTimeMillis()
                                    },
                                accentColorArgb = payload.profile.accentColorArgb,
                                discoveryBias = payload.profile.discoveryBias,
                            )
                        AppProfiles.addImportedProfile(context, imported)
                    } finally {
                        tempFiles.forEach { file ->
                            if (file.exists()) {
                                runCatching { file.delete() }
                            }
                        }
                    }
                }
            }

        private fun collectProfileDatabaseFiles(
            profiles: List<AppProfile>,
            activeDbName: String,
        ): List<File> {
            val dbDir = context.getDatabasePath(InternalDatabase.DB_NAME).parentFile ?: return emptyList()
            val names = linkedSetOf<String>()
            names.add(InternalDatabase.DB_NAME)
            names.add(activeDbName)
            profiles.forEach { names.add(AppProfiles.databaseNameFor(it.id)) }
            dbDir
                .listFiles()
                ?.filter { it.isFile && isBaseProfileDatabaseName(it.name) }
                ?.forEach { names.add(it.name) }
            return names
                .map { File(dbDir, it) }
                .filter { it.exists() && it.isFile }
        }

        private fun checkpointInactiveDatabase(dbFile: File) {
            runCatching {
                SQLiteDatabase
                    .openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
                    .use { db ->
                        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                            cursor.moveToFirst()
                        }
                    }
            }
        }

        private fun java.io.InputStream.readBytesLimited(maxBytes: Int): ByteArray {
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = read(buffer)
                if (read <= 0) break
                total += read
                check(total <= maxBytes) { "Backup metadata entry exceeds size limit" }
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }

        private suspend fun copyLimitedToFile(
            input: java.io.InputStream,
            target: File,
            maxBytes: Long,
        ) {
            val buffer = ByteArray(BUFFER_SIZE)
            var total = 0L
            FileOutputStream(target).use { out ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    check(total <= maxBytes) { "Backup entry exceeds size limit" }
                    out.write(buffer, 0, read)
                }
                out.fd.sync()
            }
        }

        private fun moveFileReplacing(
            source: File,
            target: File,
        ) {
            if (target.exists()) target.delete()
            if (!source.renameTo(target)) {
                source.copyTo(target, overwrite = true)
                source.delete()
            }
        }

        private fun isInsideDirectory(
            directory: File,
            target: File,
        ): Boolean =
            runCatching {
                val dirPrefix = directory.canonicalPath + File.separator
                target.canonicalPath.startsWith(dirPrefix)
            }.getOrDefault(false)

        private suspend fun writeSettingsToXml(
            outputStream: OutputStream,
            excludedKeyNames: Set<String>,
        ) {
            val preferences =
                context.dataStore.data
                    .first()
                    .asMap()
            val serializer = android.util.Xml.newSerializer()
            serializer.setOutput(outputStream, Charsets.UTF_8.name())
            serializer.startDocument(Charsets.UTF_8.name(), true)
            serializer.startTag(null, "ArchiveTuneBackup")
            serializer.startTag(null, "Settings")

            preferences.forEach { (key, value) ->
                if (
                    key.name !in excludedKeyNames &&
                    key.name !in WhatsNewRepository.LOCAL_PREFERENCE_KEYS &&
                    key.name !in ScheduledBackupRepository.NON_PORTABLE_PREFERENCE_KEYS
                ) {
                    serializer.writePreference(key, value)
                }
            }

            serializer.endTag(null, "Settings")
            serializer.endTag(null, "ArchiveTuneBackup")
            serializer.endDocument()
            serializer.flush()
        }

        private fun org.xmlpull.v1.XmlSerializer.writePreference(
            key: Preferences.Key<*>,
            value: Any,
        ) {
            val tagName =
                when (value) {
                    is Boolean -> "boolean"
                    is Int -> "int"
                    is Long -> "long"
                    is Float -> "float"
                    is String -> "string"
                    is Set<*> -> "string-set"
                    else -> return
                }
            startTag(null, tagName)
            attribute(null, "name", key.name)
            if (value is Set<*>) {
                value.forEach { item ->
                    startTag(null, "item")
                    text(item.toString())
                    endTag(null, "item")
                }
            } else {
                attribute(null, "value", value.toString())
            }
            endTag(null, tagName)
        }

        companion object {
            const val SETTINGS_XML_FILENAME = "settings.xml"
            const val PROFILES_BACKUP_ENTRY = "profiles.json"
            const val SINGLE_PROFILE_BACKUP_ENTRY = "single_profile.json"
            const val PROFILES_AVATAR_PREFIX = "profiles/"
            private const val BUFFER_SIZE = 64 * 1024
            private const val MAX_PROFILES_JSON_BYTES = 1024 * 1024
            private const val MAX_SINGLE_AVATAR_BYTES = 10L * 1024L * 1024L
            private const val MAX_STAGED_SINGLE_ENTRIES = 4
            private val PROFILE_DB_BASE_REGEX = Regex("^(song\\.db|song_profile_[a-zA-Z0-9_-]+\\.db)$")
            private val PROFILE_DB_ENTRY_REGEX = Regex("^(song\\.db|song_profile_[a-zA-Z0-9_-]+\\.db)(-(wal|shm|journal))?$")
            private val profilesJson =
                Json {
                    ignoreUnknownKeys = true
                    encodeDefaults = true
                }

            fun encodeProfilesBackup(
                activeProfileId: String,
                profiles: List<AppProfile>,
            ): String =
                profilesJson.encodeToString(
                    ProfilesBackupPayload(
                        activeProfileId = activeProfileId,
                        profiles = profiles,
                    ),
                )

            fun parseProfilesBackupJson(raw: String): ProfileSnapshot? {
                val payload =
                    runCatching { profilesJson.decodeFromString<ProfilesBackupPayload>(raw) }
                        .getOrNull()
                        ?: return null
                val decoded = AppProfiles.decodeProfiles(AppProfiles.encodeProfiles(payload.profiles))
                val activeId =
                    if (decoded.any { it.id == payload.activeProfileId }) {
                        payload.activeProfileId
                    } else {
                        decoded.first().id
                    }
                return ProfileSnapshot(profiles = decoded, activeProfileId = activeId)
            }

            fun isBaseProfileDatabaseName(name: String): Boolean = PROFILE_DB_BASE_REGEX.matches(name)

            fun isProfileDatabaseEntry(name: String): Boolean = PROFILE_DB_ENTRY_REGEX.matches(name)

            fun isProfileAvatarEntry(name: String): Boolean {
                if (!name.startsWith(PROFILES_AVATAR_PREFIX)) return false
                val fileName = name.removePrefix(PROFILES_AVATAR_PREFIX)
                return fileName.isNotBlank() && !fileName.contains('/') && !fileName.contains('\\') && fileName != "." && fileName != ".."
            }

            private fun baseDatabaseNameOf(name: String): String? =
                PROFILE_DB_ENTRY_REGEX.matchEntire(name)?.groupValues?.getOrNull(1)

            private fun isSafeEntryName(name: String): Boolean =
                name.isNotBlank() && !name.startsWith('/') && !name.contains("..") && !name.contains('\\')

            val ACCOUNT_PREFERENCE_KEYS: Set<String> =
                setOf(
                    "innerTubeCookie",
                    "accountSessionIndex",
                    "visitorData",
                    "dataSyncId",
                    "poToken",
                    "poTokenGvs",
                    "poTokenPlayer",
                    "poTokenSourceUrl",
                    "webClientPoTokenEnabled",
                    "accountName",
                    "accountEmail",
                    "accountChannelHandle",
                    "useLoginForBrowse",
                    "lastfmSession",
                    "lastfmUsername",
                    "lastfmProvider",
                    "lastfmCustomEndpoint",
                    "lastfmApiKeyOverride",
                    "lastfmSecretOverride",
                    "paxsenixApiKey",
                    "listenbrainz_token",
                    "discordToken",
                    "discordUsername",
                    "discordName",
                    "proxyUsername",
                    "proxyPassword",
                    "spotify_sp_dc",
                    "spotify_sp_key",
                    "spotify_access_token",
                    "spotify_access_token_expires_at",
                    "spotify_account_name",
                    "spotify_account_avatar_url",
                )
        }
    }

enum class BackupArchiveCategory {
    LIBRARY,
    ACCOUNT,
    SETTINGS,
    DOWNLOADS,
}
