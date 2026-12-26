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
import dagger.hilt.android.qualifiers.ApplicationContext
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
            const val PROFILES_AVATAR_PREFIX = "profiles/"
            private const val BUFFER_SIZE = 64 * 1024
            private const val MAX_PROFILES_JSON_BYTES = 1024 * 1024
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
