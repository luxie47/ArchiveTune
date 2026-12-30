/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.home

import android.content.Context
import com.google.common.collect.ImmutableList
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.constants.QuickPicks
import moe.rukamori.archivetune.constants.QuickPicksKey
import moe.rukamori.archivetune.constants.QuickPicksDisplayMode
import moe.rukamori.archivetune.constants.QuickPicksDisplayModeKey
import moe.rukamori.archivetune.constants.ShowHomeCategoryChipsKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.Album
import moe.rukamori.archivetune.innertube.models.Artist
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.profiles.AppProfiles
import moe.rukamori.archivetune.utils.dataStore
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import javax.inject.Inject

data class RecommendationSignals(
    val likedSongIds: Set<String> = emptySet(),
    val completedSongCounts: Map<String, Int> = emptyMap(),
    val timeBucketSongIds: Set<String> = emptySet(),
)

class HomeRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
    ) {
        val showCategoryChips: Flow<Boolean> =
            context.dataStore.data
                .map { preferences -> preferences[ShowHomeCategoryChipsKey] ?: true }
                .distinctUntilChanged()

        val quickPicksDisplayMode: Flow<QuickPicksDisplayMode> =
            context.dataStore.data
                .map { preferences ->
                    preferences[QuickPicksDisplayModeKey].toEnum(QuickPicksDisplayMode.CARD)
                }.distinctUntilChanged()

        val quickPicksMode: Flow<QuickPicks> =
            context.dataStore.data
                .map { preferences -> preferences[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS) }
                .distinctUntilChanged()

        val showTonalBackdrop: Flow<Boolean> =
            context.dataStore.data
                .map { preferences -> preferences[DisableBlurKey] == false }
                .distinctUntilChanged()

        suspend fun loadSkippedSongCounts(): Map<String, Int> {
            val key = AppProfiles.skippedSongsKeyFor(AppProfiles.getActiveProfileId(context))
            val raw = context.dataStore.data.first()[key]
            return AppProfiles.decodeSkipCounts(raw)
        }

        suspend fun loadRecommendationSignals(): RecommendationSignals {
            val likedSongIds = database.likedSongIds().toSet()
            val nowDateTime = LocalDateTime.now()
            val fromTimeStamp =
                nowDateTime
                    .minusDays(SIGNAL_LOOKBACK_DAYS)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            val recentEvents =
                database.recentEventsWithDuration(
                    fromTimeStamp = fromTimeStamp,
                    limit = SIGNAL_EVENT_LIMIT,
                )
            val completedSongCounts = HashMap<String, Int>()
            val currentBucket = timeBucketFor(nowDateTime.hour)
            val timeBucketSongIds = HashSet<String>()
            for (row in recentEvents) {
                if (row.duration > 0) {
                    val durationMs = row.duration.toLong() * 1000L
                    if (row.playTime >= (durationMs * COMPLETION_THRESHOLD_PERCENT) / 100L) {
                        completedSongCounts[row.songId] = (completedSongCounts[row.songId] ?: 0) + 1
                    }
                }
                if (timeBucketFor(row.timestamp.hour) == currentBucket) {
                    timeBucketSongIds.add(row.songId)
                }
            }
            return RecommendationSignals(
                likedSongIds = likedSongIds,
                completedSongCounts = completedSongCounts,
                timeBucketSongIds = timeBucketSongIds,
            )
        }

        fun loadDiscoveryBias(): Float {
            val bias = AppProfiles.getActiveProfile(context).discoveryBias
            return if (bias.isNaN()) DEFAULT_DISCOVERY_BIAS else bias.coerceIn(0f, 1f)
        }

        suspend fun loadQuickPickSeeds(
            limit: Int,
            timeBucketSongIds: Set<String> = emptySet(),
        ): List<QuickPickSeed> {
            if (limit <= 0) return emptyList()

            val now = LocalDateTime.now().toInstant(ZoneOffset.UTC).toEpochMilli()
            val recent7d =
                database
                    .mostPlayedSongs(
                        fromTimeStamp = (now - SEVEN_DAYS_MS).coerceAtLeast(0L),
                        limit = limit * 2,
                        toTimeStamp = now,
                    ).first()
                    .filter { song -> song.isValidRecommendationSeed() }
            val mid30d =
                database
                    .mostPlayedSongs(
                        fromTimeStamp = (now - THIRTY_DAYS_MS).coerceAtLeast(0L),
                        limit = limit * 3,
                        toTimeStamp = now,
                    ).first()
                    .filter { song -> song.isValidRecommendationSeed() }
            val allTime =
                database
                    .mostPlayedSongs(
                        fromTimeStamp = 0L,
                        limit = limit * 3,
                        toTimeStamp = now,
                    ).first()
                    .filter { song -> song.isValidRecommendationSeed() }

            val recentTarget = ((limit + 1) / 2).coerceAtLeast(1)
            val midTarget = (limit / 3).coerceAtLeast(1)
            val allTimeTarget = (limit - recentTarget - midTarget).coerceAtLeast(1)
            val blended = ArrayList<Song>(limit)
            val seenIds = HashSet<String>()

            fun appendUpTo(
                source: List<Song>,
                maxToAdd: Int,
            ) {
                var added = 0
                for (song in source) {
                    if (blended.size >= limit || added >= maxToAdd) break
                    if (seenIds.add(song.id)) {
                        blended.add(song)
                        added += 1
                    }
                }
            }

            if (timeBucketSongIds.isNotEmpty()) {
                val timeBucketCandidates =
                    (recent7d + mid30d + allTime)
                        .filter { song -> song.id in timeBucketSongIds }
                appendUpTo(timeBucketCandidates, (limit / 4).coerceAtLeast(1))
            }
            val adjustedRecentTarget =
                if (blended.isNotEmpty()) (recentTarget - blended.size).coerceAtLeast(1) else recentTarget
            appendUpTo(recent7d, adjustedRecentTarget)
            appendUpTo(mid30d, midTarget)
            appendUpTo(allTime, allTimeTarget)
            appendUpTo(recent7d, limit)
            appendUpTo(mid30d, limit)
            appendUpTo(allTime, limit)

            if (blended.size < limit) {
                val recentFallback =
                    database
                        .recentSongs(limit = limit * 6)
                        .first()
                        .filter { song -> song.isValidRecommendationSeed() }
                appendUpTo(recentFallback, limit)
            }

            val localSeeds =
                blended
                    .map { song -> song.toQuickPickSeed() }
                    .distinctBy(QuickPickSeed::id)
                    .take(limit)
            if (localSeeds.isNotEmpty()) return localSeeds

            return loadRemoteQuickPickSeeds(limit * REMOTE_HISTORY_LOOKUP_MULTIPLIER)
                .distinctBy(QuickPickSeed::id)
                .take(limit)
        }

        suspend fun loadRelatedSongs(seed: QuickPickSeed): Result<List<SongItem>> {
            val nextResult = YouTube.next(WatchEndpoint(videoId = seed.id))
            nextResult.exceptionOrNull()?.let { throwable ->
                if (throwable is CancellationException) throw throwable
            }
            val nextPage = nextResult.getOrNull()
            val relatedSongs =
                nextPage
                    ?.relatedEndpoint
                    ?.let { endpoint -> YouTube.related(endpoint).getOrNullPreservingCancellation()?.songs }
                    .orEmpty()
            val radioSongs =
                (relatedSongs + nextPage?.items.orEmpty())
                    .validRecommendationsFor(seed.id)
            if (radioSongs.isNotEmpty()) {
                if (radioSongs.size < SECOND_HOP_THRESHOLD) {
                    val secondHopSongs =
                        YouTube
                            .next(WatchEndpoint(videoId = radioSongs.first().id))
                            .getOrNullPreservingCancellation()
                            ?.items
                            .orEmpty()
                            .validRecommendationsFor(seed.id)
                    if (secondHopSongs.isNotEmpty()) {
                        return Result.success((radioSongs + secondHopSongs).distinctBy(SongItem::id))
                    }
                }
                return Result.success(radioSongs)
            }

            if (seed.searchQuery.isNotBlank()) {
                val searchedSongs =
                    YouTube
                        .search(
                            query = seed.searchQuery,
                            filter = YouTube.SearchFilter.FILTER_SONG,
                            useAccountContext = false,
                        ).getOrNullPreservingCancellation()
                        ?.items
                        .orEmpty()
                        .filterIsInstance<SongItem>()
                        .validRecommendationsFor(seed.id)
                if (searchedSongs.isNotEmpty()) return Result.success(searchedSongs)
            }

            val cachedSongs = loadCachedRelatedSongs(seed.id)
            if (cachedSongs.isNotEmpty()) return Result.success(cachedSongs)

            return nextResult.fold(
                onSuccess = { Result.success(emptyList()) },
                onFailure = { throwable -> Result.failure(throwable) },
            )
        }

        suspend fun loadLibrarySongIds(): Set<String> = database.librarySongIds().toSet()

        suspend fun loadPlaylistPreview(
            playlistId: String,
            limit: Int,
        ): Result<List<SongItem>> {
            val result = YouTube.playlist(playlistId)
            result.exceptionOrNull()?.let { throwable ->
                if (throwable is CancellationException) throw throwable
                Timber.w(throwable, "Failed to load Home playlist preview for %s", playlistId)
            }
            return result.map { page -> page.songs.take(limit.coerceAtLeast(0)) }
        }

        private suspend fun loadRemoteQuickPickSeeds(limit: Int): List<QuickPickSeed> {
            val songs =
                runCatching {
                    YouTube
                        .musicHistory()
                        .getOrNullPreservingCancellation()
                }.onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Timber.d(throwable, "Skipping remote music history seed lookup")
                }.getOrNull()
                    ?.sections
                    .orEmpty()
                    .flatMap { section -> section.songs }
                    .filter { song -> song.id.length == YOUTUBE_VIDEO_ID_LENGTH }
            val artistFrequency =
                songs
                    .flatMap { song -> song.artists.map { artist -> artist.recommendationKey } }
                    .groupingBy { artistKey -> artistKey }
                    .eachCount()
            return songs
                .distinctBy(SongItem::id)
                .sortedByDescending { song ->
                    song.artists.maxOfOrNull { artist -> artistFrequency[artist.recommendationKey].orZero() }.orZero()
                }.map { song -> song.toQuickPickSeed() }
                .take(limit)
        }

        private suspend fun loadCachedRelatedSongs(seedSongId: String): List<SongItem> =
            database
                .getRelatedSongs(seedSongId)
                .first()
                .filter { song -> song.isValidRecommendationSeed() }
                .map { song -> song.toSongItem() }
                .validRecommendationsFor(seedSongId)

        private fun List<SongItem>.validRecommendationsFor(seedSongId: String): List<SongItem> =
            asSequence()
                .filter { song ->
                    song.id != seedSongId &&
                        song.id.length == YOUTUBE_VIDEO_ID_LENGTH &&
                        song.title.isNotBlank() &&
                        song.artists.isNotEmpty()
                }.distinctBy(SongItem::id)
                .toList()

        private fun Song.toQuickPickSeed(): QuickPickSeed =
            QuickPickSeed(
                id = id,
                title = title,
                artistNames = ImmutableList.copyOf(artists.map { artist -> artist.name }),
                artistIds = ImmutableList.copyOf(artists.map { artist -> artist.id }),
            )

        private fun SongItem.toQuickPickSeed(): QuickPickSeed =
            QuickPickSeed(
                id = id,
                title = title,
                artistNames = ImmutableList.copyOf(artists.map(Artist::name)),
                artistIds = ImmutableList.copyOf(artists.mapNotNull(Artist::id)),
            )

        private fun Song.toSongItem(): SongItem =
            SongItem(
                id = id,
                title = title,
                artists = artists.map { artist -> Artist(name = artist.name, id = artist.id) },
                album = album?.let { album -> Album(name = album.title, id = album.id) },
                duration = song.duration.takeIf { duration -> duration >= 0 },
                thumbnail = song.thumbnailUrl.orEmpty(),
                explicit = song.explicit,
                endpoint = WatchEndpoint(videoId = id),
            )

        private fun Song.isValidRecommendationSeed(): Boolean =
            !song.isLocal &&
                !song.isPodcast &&
                id.length == YOUTUBE_VIDEO_ID_LENGTH &&
                id !in AppProfiles.getBlockedSongIds(context) &&
                artists.none { artist -> artist.blockedAt != null }

        private val Artist.recommendationKey: String
            get() = id?.takeIf(String::isNotBlank) ?: name.lowercase(Locale.ROOT)

        private fun Int?.orZero(): Int = this ?: 0

        private fun <T> Result<T>.getOrNullPreservingCancellation(): T? {
            exceptionOrNull()?.let { throwable ->
                if (throwable is CancellationException) throw throwable
            }
            return getOrNull()
        }

        private fun timeBucketFor(hour: Int): Int =
            when (hour) {
                in 5..11 -> TIME_BUCKET_MORNING
                in 12..17 -> TIME_BUCKET_AFTERNOON
                else -> TIME_BUCKET_EVENING_NIGHT
            }

        private companion object {
            const val YOUTUBE_VIDEO_ID_LENGTH = 11
            const val REMOTE_HISTORY_LOOKUP_MULTIPLIER = 6
            const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
            const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
            const val SIGNAL_LOOKBACK_DAYS = 60L
            const val SIGNAL_EVENT_LIMIT = 600
            const val COMPLETION_THRESHOLD_PERCENT = 80L
            const val DEFAULT_DISCOVERY_BIAS = 0.5f
            const val SECOND_HOP_THRESHOLD = 8
            const val TIME_BUCKET_MORNING = 0
            const val TIME_BUCKET_AFTERNOON = 1
            const val TIME_BUCKET_EVENING_NIGHT = 2
        }
    }
