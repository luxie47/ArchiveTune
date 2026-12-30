/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.profiles

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Process
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.MainActivity
import moe.rukamori.archivetune.constants.EqualizerSelectedProfileIdKey
import moe.rukamori.archivetune.constants.SkippedSongCountsJsonKey
import moe.rukamori.archivetune.constants.SpeedDialSongIdsKey
import moe.rukamori.archivetune.playback.MusicService
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.system.exitProcess

const val DEFAULT_PROFILE_ID = "default"
const val DEFAULT_PROFILE_NAME = "Profile 1"

val PROFILE_ACCENT_PRESETS: List<Long> =
    listOf(
        0xFFED5564L, // Rose
        0xFF3B82F6L, // Ocean
        0xFF10B981L, // Emerald
        0xFF8B5CF6L, // Violet
        0xFFF59E0BL, // Amber
        0xFF14B8A6L, // Teal
        0xFFF97316L, // Coral
        0xFF6366F1L, // Indigo
    )

@Immutable
@Serializable
data class AppProfile(
    val id: String,
    val name: String,
    val avatarPath: String? = null,
    val createdAt: Long = 0L,
    val accentColorArgb: Long? = null,
    val discoveryBias: Float = 0.5f,
)

@Immutable
@Serializable
data class BlockedSong(
    val id: String,
    val title: String,
    val artist: String = "",
    val thumbnailUrl: String? = null,
    val blockedAt: Long = 0L,
)

@Immutable
data class ProfileSnapshot(
    val profiles: List<AppProfile>,
    val activeProfileId: String,
) {
    val activeProfile: AppProfile
        get() = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull() ?: AppProfiles.defaultProfile()
}

object AppProfiles {
    private const val PREFS_NAME = "app_profiles_prefs"
    private const val KEY_ACTIVE_PROFILE_ID = "activeProfileId"
    private const val KEY_PROFILES_JSON = "profilesJson"
    private const val KEY_BLOCKED_SONGS_PREFIX = "blockedSongsJson_"
    private const val AVATAR_DIR_NAME = "profiles"
    private const val DEFAULT_DB_NAME = "song.db"
    private const val DEFAULT_QUEUE_FILE_NAME = "persistent_queue.data"
    private const val MAX_AVATAR_DIMENSION_PX = 512
    private const val AVATAR_JPEG_QUALITY = 88
    private const val MAX_FALLBACK_AVATAR_BYTES = 5L * 1024L * 1024L
    private const val MAX_PROFILE_ID_LENGTH = 64
    private const val MAX_SKIP_COUNT_ENTRIES = 200
    private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9_-]")

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val lock = Any()

    @Volatile
    private var snapshotFlow: MutableStateFlow<ProfileSnapshot>? = null

    @Volatile
    private var cachedSnapshot: ProfileSnapshot? = null

    @Volatile
    private var processProfileId: String? = null

    private val blockedSongsFlows = mutableMapOf<String, MutableStateFlow<List<BlockedSong>>>()
    private val blockedSongIdsCache = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    fun defaultProfile(): AppProfile =
        AppProfile(
            id = DEFAULT_PROFILE_ID,
            name = DEFAULT_PROFILE_NAME,
            avatarPath = null,
            createdAt = 0L,
        )

    fun sanitizeProfileId(raw: String): String {
        val cleaned =
            raw
                .trim()
                .replace(SAFE_ID_REGEX, "_")
                .trim('_')
                .take(MAX_PROFILE_ID_LENGTH)
        return cleaned.ifEmpty { DEFAULT_PROFILE_ID }
    }

    fun decodeProfiles(raw: String?): List<AppProfile> {
        if (raw.isNullOrBlank()) return listOf(defaultProfile())
        val parsed =
            runCatching { json.decodeFromString<List<AppProfile>>(raw) }
                .getOrNull()
                .orEmpty()
        val normalized = normalizeProfiles(parsed)
        return normalized.ifEmpty { listOf(defaultProfile()) }
    }

    fun encodeProfiles(profiles: List<AppProfile>): String {
        val normalized = normalizeProfiles(profiles).ifEmpty { listOf(defaultProfile()) }
        return json.encodeToString(normalized)
    }

    fun getActiveProfileId(context: Context): String = readSnapshot(context).activeProfileId

    fun getProfiles(context: Context): List<AppProfile> = readSnapshot(context).profiles

    fun getActiveProfile(context: Context): AppProfile = readSnapshot(context).activeProfile

    fun observe(context: Context): StateFlow<ProfileSnapshot> {
        val existing = snapshotFlow
        if (existing != null) return existing.asStateFlow()
        synchronized(lock) {
            val current = snapshotFlow
            if (current != null) return current.asStateFlow()
            val initialized = MutableStateFlow(readSnapshotLocked(prefs(context)))
            cachedSnapshot = initialized.value
            snapshotFlow = initialized
            return initialized.asStateFlow()
        }
    }

    fun databaseNameFor(profileId: String): String {
        val safeId = sanitizeProfileId(profileId)
        return if (safeId == DEFAULT_PROFILE_ID) DEFAULT_DB_NAME else "song_profile_${safeId}.db"
    }

    fun queueFileNameFor(profileId: String): String {
        val safeId = sanitizeProfileId(profileId)
        return if (safeId == DEFAULT_PROFILE_ID) DEFAULT_QUEUE_FILE_NAME else "persistent_queue_${safeId}.data"
    }

    fun speedDialKeyFor(profileId: String): Preferences.Key<String> {
        val safeId = sanitizeProfileId(profileId)
        return if (safeId == DEFAULT_PROFILE_ID) {
            SpeedDialSongIdsKey
        } else {
            stringPreferencesKey("speedDialSongIds_$safeId")
        }
    }

    fun equalizerSelectedKeyFor(profileId: String): Preferences.Key<String> {
        val safeId = sanitizeProfileId(profileId)
        return if (safeId == DEFAULT_PROFILE_ID) {
            EqualizerSelectedProfileIdKey
        } else {
            stringPreferencesKey("equalizerSelectedProfileId_$safeId")
        }
    }

    fun skippedSongsKeyFor(profileId: String): Preferences.Key<String> {
        val safeId = sanitizeProfileId(profileId)
        return if (safeId == DEFAULT_PROFILE_ID) {
            SkippedSongCountsJsonKey
        } else {
            stringPreferencesKey("skippedSongCountsJson_$safeId")
        }
    }

    fun avatarDirectory(context: Context): File = File(appContext(context).filesDir, AVATAR_DIR_NAME)

    fun copyAvatarFromUri(
        context: Context,
        profileId: String,
        uri: Uri,
    ): String? {
        val ctx = appContext(context)
        val dir = avatarDirectory(ctx)
        if (!dir.exists() && !dir.mkdirs()) return null

        val safeId = sanitizeProfileId(profileId)
        val targetFile = File(dir, "$safeId.jpg")
        val tempFile = File(dir, "$safeId.tmp")

        val copied =
            runCatching {
                val decoded = decodeScaledBitmap(ctx, uri)
                if (decoded != null) {
                    try {
                        FileOutputStream(tempFile).use { output ->
                            if (!decoded.compress(Bitmap.CompressFormat.JPEG, AVATAR_JPEG_QUALITY, output)) {
                                return@runCatching false
                            }
                            output.fd.sync()
                        }
                        true
                    } finally {
                        decoded.recycle()
                    }
                } else {
                    val mimeType = ctx.contentResolver.getType(uri)
                    if (mimeType != null && !mimeType.startsWith("image/")) {
                        return@runCatching false
                    }
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_FALLBACK_AVATAR_BYTES) return@runCatching false
                                output.write(buffer, 0, read)
                            }
                            if (total == 0L) return@runCatching false
                            output.fd.sync()
                            true
                        }
                    } ?: false
                }
            }.getOrDefault(false)

        if (!copied) {
            tempFile.delete()
            return null
        }

        if (targetFile.exists()) {
            targetFile.delete()
        }
        val moved =
            tempFile.renameTo(targetFile) ||
                runCatching {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    true
                }.getOrDefault(false)

        if (!moved) {
            tempFile.delete()
            return null
        }
        return targetFile.absolutePath
    }

    fun deleteAvatar(
        context: Context,
        profileId: String,
    ) {
        val ctx = appContext(context)
        val dir = avatarDirectory(ctx)
        val safeId = sanitizeProfileId(profileId)
        val defaultAvatar = File(dir, "$safeId.jpg")
        runCatching {
            if (defaultAvatar.exists()) defaultAvatar.delete()
        }
        val profile = getProfiles(ctx).firstOrNull { sanitizeProfileId(it.id) == safeId }
        val storedPath = profile?.avatarPath
        if (!storedPath.isNullOrBlank()) {
            deleteIfInsideDirectory(dir, File(storedPath))
        }
    }

    fun createProfile(
        context: Context,
        name: String,
        avatarUri: Uri? = null,
        accentColorArgb: Long? = null,
        discoveryBias: Float = 0.5f,
    ): AppProfile {
        val ctx = appContext(context)
        val id = generateProfileId()
        val avatarPath = avatarUri?.let { copyAvatarFromUri(ctx, id, it) }
        val normalizedBias = normalizeDiscoveryBias(discoveryBias)
        return synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            val trimmedName = name.trim().ifEmpty { "Profile ${current.profiles.size + 1}" }
            val created =
                AppProfile(
                    id = id,
                    name = trimmedName,
                    avatarPath = avatarPath,
                    createdAt = System.currentTimeMillis(),
                    accentColorArgb = accentColorArgb,
                    discoveryBias = normalizedBias,
                )
            val updatedProfiles = current.profiles + created
            persistLocked(prefs, updatedProfiles, current.activeProfileId)
            created
        }
    }

    fun updateProfileDiscoveryBias(
        context: Context,
        profileId: String,
        discoveryBias: Float,
    ): List<AppProfile> {
        val normalizedBias = normalizeDiscoveryBias(discoveryBias)
        val ctx = appContext(context)
        return synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            val updated =
                current.profiles.map { profile ->
                    if (profile.id == profileId) profile.copy(discoveryBias = normalizedBias) else profile
                }
            if (updated == current.profiles) return@synchronized current.profiles
            persistLocked(prefs, updated, current.activeProfileId)
            updated
        }
    }

    internal fun addImportedProfile(
        context: Context,
        profile: AppProfile,
    ): AppProfile {
        val ctx = appContext(context)
        return synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            val safeId = sanitizeProfileId(profile.id)
            val safeName = profile.name.trim().ifEmpty { "Profile ${current.profiles.size + 1}" }
            val created =
                profile.copy(
                    id = safeId,
                    name = safeName,
                    discoveryBias = normalizeDiscoveryBias(profile.discoveryBias),
                )
            val updatedProfiles = current.profiles.filterNot { it.id == safeId } + created
            persistLocked(prefs, updatedProfiles, current.activeProfileId)
            created
        }
    }

    fun updateProfileAccent(
        context: Context,
        profileId: String,
        accentColorArgb: Long?,
    ): List<AppProfile> {
        val ctx = appContext(context)
        return synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            val updated =
                current.profiles.map { profile ->
                    if (profile.id == profileId) profile.copy(accentColorArgb = accentColorArgb) else profile
                }
            if (updated == current.profiles) return@synchronized current.profiles
            persistLocked(prefs, updated, current.activeProfileId)
            updated
        }
    }

    fun renameProfile(
        context: Context,
        profileId: String,
        newName: String,
    ): List<AppProfile> {
        val trimmed = newName.trim()
        val ctx = appContext(context)
        return synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            if (trimmed.isEmpty()) return@synchronized current.profiles
            val updated =
                current.profiles.map { profile ->
                    if (profile.id == profileId) profile.copy(name = trimmed) else profile
                }
            if (updated == current.profiles) return@synchronized current.profiles
            persistLocked(prefs, updated, current.activeProfileId)
            updated
        }
    }

    fun updateProfileAvatar(
        context: Context,
        profileId: String,
        avatarPath: String?,
    ): List<AppProfile> {
        val ctx = appContext(context)
        return synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            val updated =
                current.profiles.map { profile ->
                    if (profile.id == profileId) profile.copy(avatarPath = avatarPath) else profile
                }
            if (updated == current.profiles) return@synchronized current.profiles
            persistLocked(prefs, updated, current.activeProfileId)
            updated
        }
    }

    fun setActiveProfileId(
        context: Context,
        profileId: String,
    ) {
        val ctx = appContext(context)
        synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            val target = current.profiles.firstOrNull { it.id == profileId } ?: return
            persistLocked(prefs, current.profiles, target.id)
        }
    }

    fun deleteProfile(
        context: Context,
        profileId: String,
    ): Boolean {
        val ctx = appContext(context)
        val removedProfile: AppProfile
        synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readSnapshotLocked(prefs)
            if (current.profiles.size <= 1) return false
            removedProfile = current.profiles.firstOrNull { it.id == profileId } ?: return false
            val remaining = current.profiles.filterNot { it.id == removedProfile.id }
            val nextActiveId =
                if (current.activeProfileId == removedProfile.id) {
                    remaining.first().id
                } else {
                    current.activeProfileId
                }
            persistLocked(prefs, remaining, nextActiveId)
        }

        val dbName = databaseNameFor(removedProfile.id)
        runCatching {
            val dbFile = ctx.getDatabasePath(dbName)
            listOf(
                dbFile,
                File("${dbFile.absolutePath}-wal"),
                File("${dbFile.absolutePath}-shm"),
                File("${dbFile.absolutePath}-journal"),
            ).forEach { file ->
                if (file.exists()) file.delete()
            }
            ctx.deleteDatabase(dbName)
        }
        runCatching {
            val queueFile = File(ctx.filesDir, queueFileNameFor(removedProfile.id))
            if (queueFile.exists()) queueFile.delete()
        }
        runCatching {
            val dir = avatarDirectory(ctx)
            val defaultAvatar = File(dir, "${sanitizeProfileId(removedProfile.id)}.jpg")
            if (defaultAvatar.exists()) defaultAvatar.delete()
            removedProfile.avatarPath?.takeIf { it.isNotBlank() }?.let { path ->
                deleteIfInsideDirectory(dir, File(path))
            }
        }
        synchronized(lock) {
            val safeId = sanitizeProfileId(removedProfile.id)
            prefs(ctx).edit().remove(blockedSongsPrefKey(safeId)).apply()
            blockedSongIdsCache.remove(safeId)
            blockedSongsFlows.remove(safeId)
        }
        return true
    }

    fun nextProfile(
        profiles: List<AppProfile>,
        currentId: String,
    ): AppProfile {
        if (profiles.isEmpty()) return defaultProfile()
        val index = profiles.indexOfFirst { it.id == currentId }
        if (index < 0) return profiles.first()
        return profiles[(index + 1) % profiles.size]
    }

    fun switchProfileAndRestart(
        context: Context,
        targetProfileId: String,
    ) {
        val ctx = appContext(context)
        val snapshot = readSnapshot(ctx)
        val target = snapshot.profiles.firstOrNull { it.id == targetProfileId } ?: return
        val loadedId = processProfileId
        val processNeedsRestart = loadedId != null && loadedId != target.id
        if (target.id == snapshot.activeProfileId && !processNeedsRestart) return

        setActiveProfileId(ctx, target.id)

        runCatching {
            ctx.stopService(Intent(ctx, MusicService::class.java))
        }

        val restartIntent =
            Intent(ctx, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        val launched =
            runCatching { context.startActivity(restartIntent) }.isSuccess ||
                runCatching { ctx.startActivity(restartIntent) }.isSuccess

        if (launched) {
            Process.killProcess(Process.myPid())
            exitProcess(0)
        }
    }

    fun decodeSkipCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val decoded =
            runCatching { json.decodeFromString<Map<String, Int>>(raw) }
                .getOrNull()
                ?: return emptyMap()
        return decoded.entries
            .filter { (songId, count) -> songId.isNotBlank() && count > 0 }
            .associateTo(LinkedHashMap()) { it.key to it.value }
    }

    fun encodeSkipCounts(counts: Map<String, Int>): String {
        val filtered = counts.entries.filter { (songId, count) -> songId.isNotBlank() && count > 0 }
        val bounded: Map<String, Int> =
            if (filtered.size <= MAX_SKIP_COUNT_ENTRIES) {
                filtered.associateTo(LinkedHashMap()) { it.key to it.value }
            } else {
                filtered
                    .withIndex()
                    .sortedWith(
                        compareByDescending<IndexedValue<Map.Entry<String, Int>>> { it.value.value }
                            .thenByDescending { it.index },
                    )
                    .take(MAX_SKIP_COUNT_ENTRIES)
                    .sortedBy { it.index }
                    .associateTo(LinkedHashMap()) { it.value.key to it.value.value }
            }
        return json.encodeToString(bounded)
    }

    fun markProcessProfileId(profileId: String) {
        processProfileId = sanitizeProfileId(profileId)
    }

    fun observeBlockedSongs(
        context: Context,
        profileId: String = getActiveProfileId(context),
    ): StateFlow<List<BlockedSong>> {
        val safeId = sanitizeProfileId(profileId)
        return synchronized(lock) {
            blockedSongsFlows.getOrPut(safeId) {
                val list = readBlockedSongsLocked(prefs(context), safeId)
                blockedSongIdsCache[safeId] = list.mapTo(HashSet(list.size)) { it.id }
                MutableStateFlow(list)
            }.asStateFlow()
        }
    }

    fun getBlockedSongs(
        context: Context,
        profileId: String = getActiveProfileId(context),
    ): List<BlockedSong> = observeBlockedSongs(context, profileId).value

    fun getBlockedSongIds(
        context: Context,
        profileId: String = getActiveProfileId(context),
    ): Set<String> {
        val safeId = sanitizeProfileId(profileId)
        blockedSongIdsCache[safeId]?.let { return it }
        return observeBlockedSongs(context, safeId).value.mapTo(HashSet()) { it.id }.also {
            blockedSongIdsCache[safeId] = it
        }
    }

    fun blockSong(
        context: Context,
        song: BlockedSong,
        profileId: String = getActiveProfileId(context),
    ) {
        if (song.id.isBlank()) return
        val safeId = sanitizeProfileId(profileId)
        val ctx = appContext(context)
        synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readBlockedSongsLocked(prefs, safeId)
            val entry = song.copy(blockedAt = if (song.blockedAt > 0L) song.blockedAt else System.currentTimeMillis())
            val updated = listOf(entry) + current.filterNot { it.id == song.id }
            persistBlockedSongsLocked(prefs, safeId, updated)
        }
    }

    fun unblockSong(
        context: Context,
        songId: String,
        profileId: String = getActiveProfileId(context),
    ) {
        if (songId.isBlank()) return
        val safeId = sanitizeProfileId(profileId)
        val ctx = appContext(context)
        synchronized(lock) {
            val prefs = prefs(ctx)
            val current = readBlockedSongsLocked(prefs, safeId)
            val updated = current.filterNot { it.id == songId }
            if (updated.size == current.size) return@synchronized
            persistBlockedSongsLocked(prefs, safeId, updated)
        }
    }

    fun exportBlockedSongsJson(
        context: Context,
        profileId: String,
    ): String {
        val safeId = sanitizeProfileId(profileId)
        val ctx = appContext(context)
        return synchronized(lock) {
            json.encodeToString(readBlockedSongsLocked(prefs(ctx), safeId))
        }
    }

    fun importBlockedSongsJson(
        context: Context,
        profileId: String,
        raw: String,
    ): Boolean {
        val safeId = sanitizeProfileId(profileId)
        val parsed =
            if (raw.isBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<BlockedSong>>(raw) }
                    .getOrNull()
                    ?: return false
            }
        val deduplicated =
            parsed
                .filter { it.id.isNotBlank() }
                .distinctBy { it.id }
        val ctx = appContext(context)
        synchronized(lock) {
            persistBlockedSongsLocked(prefs(ctx), safeId, deduplicated)
        }
        return true
    }

    private fun blockedSongsPrefKey(safeProfileId: String): String = "$KEY_BLOCKED_SONGS_PREFIX$safeProfileId"

    private fun readBlockedSongsLocked(
        prefs: SharedPreferences,
        safeProfileId: String,
    ): List<BlockedSong> {
        val raw = prefs.getString(blockedSongsPrefKey(safeProfileId), null)
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<BlockedSong>>(raw) }
            .getOrNull()
            .orEmpty()
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
    }

    private fun persistBlockedSongsLocked(
        prefs: SharedPreferences,
        safeProfileId: String,
        songs: List<BlockedSong>,
    ) {
        prefs
            .edit()
            .putString(blockedSongsPrefKey(safeProfileId), json.encodeToString(songs))
            .apply()
        blockedSongIdsCache[safeProfileId] = songs.mapTo(HashSet(songs.size)) { it.id }
        blockedSongsFlows[safeProfileId]?.value = songs
    }

    fun restoreSnapshot(
        context: Context,
        profiles: List<AppProfile>,
        activeProfileId: String,
    ) {
        val ctx = appContext(context)
        synchronized(lock) {
            val normalized = normalizeProfiles(profiles).ifEmpty { listOf(defaultProfile()) }
            val resolvedActiveId =
                if (normalized.any { it.id == activeProfileId }) activeProfileId else normalized.first().id
            persistLocked(prefs(ctx), normalized, resolvedActiveId)
        }
    }

    private fun normalizeDiscoveryBias(value: Float): Float =
        if (!value.isFinite()) 0.5f else value.coerceIn(0f, 1f)

    private fun normalizeProfiles(raw: List<AppProfile>): List<AppProfile> {
        val seenIds = mutableSetOf<String>()
        val result = ArrayList<AppProfile>(raw.size)
        raw.forEach { profile ->
            val safeId = sanitizeProfileId(profile.id)
            if (profile.id.isBlank() || !seenIds.add(safeId)) return@forEach
            val safeName =
                profile.name.trim().ifEmpty {
                    if (safeId == DEFAULT_PROFILE_ID) DEFAULT_PROFILE_NAME else "Profile ${result.size + 1}"
                }
            result.add(
                profile.copy(
                    id = safeId,
                    name = safeName,
                    discoveryBias = normalizeDiscoveryBias(profile.discoveryBias),
                ),
            )
        }
        return result
    }

    private fun readSnapshot(context: Context): ProfileSnapshot {
        cachedSnapshot?.let { return it }
        return synchronized(lock) {
            cachedSnapshot ?: readSnapshotLocked(prefs(appContext(context))).also { cachedSnapshot = it }
        }
    }

    private fun readSnapshotLocked(prefs: SharedPreferences): ProfileSnapshot {
        val profiles = decodeProfiles(prefs.getString(KEY_PROFILES_JSON, null))
        val storedActiveId = prefs.getString(KEY_ACTIVE_PROFILE_ID, null)?.takeIf { it.isNotBlank() }
        val activeId =
            if (storedActiveId != null && profiles.any { it.id == storedActiveId }) {
                storedActiveId
            } else {
                profiles.first().id
            }
        return ProfileSnapshot(
            profiles = profiles,
            activeProfileId = activeId,
        )
    }

    private fun persistLocked(
        prefs: SharedPreferences,
        profiles: List<AppProfile>,
        activeProfileId: String,
    ) {
        val normalized = normalizeProfiles(profiles).ifEmpty { listOf(defaultProfile()) }
        val resolvedActiveId =
            if (normalized.any { it.id == activeProfileId }) activeProfileId else normalized.first().id
        prefs
            .edit()
            .putString(KEY_PROFILES_JSON, json.encodeToString(normalized))
            .putString(KEY_ACTIVE_PROFILE_ID, resolvedActiveId)
            .commit()
        val snapshot = ProfileSnapshot(profiles = normalized, activeProfileId = resolvedActiveId)
        cachedSnapshot = snapshot
        snapshotFlow?.value = snapshot
    }

    private fun decodeScaledBitmap(
        context: Context,
        uri: Uri,
    ): Bitmap? {
        val bounds =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOptions =
            BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_AVATAR_DIMENSION_PX)
            }
        val decoded =
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return null

        val orientation =
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifOrientation(decoded, orientation)
        val maxSide = max(rotated.width, rotated.height)
        if (maxSide <= MAX_AVATAR_DIMENSION_PX) return rotated

        val scale = MAX_AVATAR_DIMENSION_PX.toFloat() / maxSide.toFloat()
        val targetWidth = (rotated.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (rotated.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rotated, targetWidth, targetHeight, true)
        if (scaled != rotated) {
            rotated.recycle()
        }
        return scaled
    }

    private fun applyExifOrientation(
        bitmap: Bitmap,
        orientation: Int,
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed != bitmap) {
            bitmap.recycle()
        }
        return transformed
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        maxDimension: Int,
    ): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        while (largest / inSampleSize > maxDimension * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun deleteIfInsideDirectory(
        directory: File,
        candidate: File,
    ) {
        runCatching {
            val dirPath = directory.canonicalPath + File.separator
            if (candidate.exists() && candidate.canonicalPath.startsWith(dirPath)) {
                candidate.delete()
            }
        }
    }

    internal fun generateProfileId(): String = "p_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    private fun appContext(context: Context): Context = context.applicationContext ?: context

    private fun prefs(context: Context): SharedPreferences =
        appContext(context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
