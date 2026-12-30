/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.home

import android.content.Context
import androidx.compose.runtime.Immutable
import com.google.common.collect.ImmutableList
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.QuickPicks
import moe.rukamori.archivetune.constants.QuickPicksDisplayMode
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.innertube.pages.HomePage
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

class ObserveHomePresentationPreferencesUseCase
    @Inject
    constructor(
        private val repository: HomeRepository,
    ) {
        operator fun invoke(): Flow<HomePresentationPreferences> =
            combine(
                repository.showCategoryChips,
                repository.quickPicksDisplayMode,
                repository.quickPicksMode,
                repository.showTonalBackdrop,
            ) { showCategoryChips, quickPicksDisplayMode, quickPicksMode, showTonalBackdrop ->
                HomePresentationPreferences(
                    showCategoryChips = showCategoryChips,
                    quickPicksDisplayMode = quickPicksDisplayMode,
                    quickPicksMode = quickPicksMode,
                    showTonalBackdrop = showTonalBackdrop,
                )
            }
    }

@Immutable
data class HomePresentationPreferences(
    val showCategoryChips: Boolean,
    val quickPicksDisplayMode: QuickPicksDisplayMode,
    val quickPicksMode: QuickPicks,
    val showTonalBackdrop: Boolean,
)

data class PreparedCommunityHomePage(
    val homePage: HomePage,
    val communitySection: HomePage.Section?,
)

class PrepareCommunityHomePageUseCase
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val localizedCommunityLabel = context.getString(R.string.filter_community_playlists)
        private val localizedPlaylistLabel = context.getString(R.string.filter_playlists)

        operator fun invoke(
            homePage: HomePage,
            allowStructuralFallback: Boolean,
        ): PreparedCommunityHomePage {
            val candidates =
                homePage.sections.withIndex().filter { (_, section) ->
                    section.featuredCards.isNotEmpty() || section.isPlaylistShelf()
                }
            val selected =
                candidates.firstOrNull { (_, section) -> section.title.matchesCommunityLabel() }
                    ?: candidates
                        .filter { (_, section) -> allowStructuralFallback && section.endpoint == null }
                        .singleOrNull()
                    ?: return PreparedCommunityHomePage(homePage = homePage, communitySection = null)
            val communitySection = selected.value.toFeaturedCommunitySection()
            return PreparedCommunityHomePage(
                homePage = homePage.copy(sections = homePage.sections.filterIndexed { index, _ -> index != selected.index }),
                communitySection = communitySection,
            )
        }

        private fun HomePage.Section.isPlaylistShelf(): Boolean =
            items.size >= MINIMUM_COMMUNITY_PLAYLISTS && items.all { item -> item is PlaylistItem }

        private fun HomePage.Section.toFeaturedCommunitySection(): HomePage.Section {
            if (featuredCards.isNotEmpty()) return this
            val playlists = items.filterIsInstance<PlaylistItem>()
            return copy(
                featuredCards =
                    playlists.map { playlist ->
                        HomePage.Section.FeaturedCard(
                            id = playlist.id,
                            title = playlist.title,
                            subtitle =
                                listOfNotNull(playlist.author?.name, playlist.songCountText)
                                    .distinct()
                                    .joinToString(separator = " • ")
                                    .takeIf(String::isNotBlank),
                            thumbnail = playlist.thumbnail,
                            endpoint = null,
                            playEndpoint = playlist.playEndpoint,
                            shuffleEndpoint = playlist.shuffleEndpoint,
                            radioEndpoint = playlist.radioEndpoint,
                            itemIds = emptyList(),
                        )
                    },
            )
        }

        private fun String.matchesCommunityLabel(): Boolean {
            val normalizedTitle = lowercase(Locale.getDefault())
            if (normalizedTitle.contains(ENGLISH_COMMUNITY_TOKEN)) return true
            val titleTokens = normalizedTitle.tokens()
            val localizedCommunityTokens =
                localizedCommunityLabel
                    .replace(localizedPlaylistLabel, newValue = "", ignoreCase = true)
                    .lowercase(Locale.getDefault())
                    .tokens()
                    .ifEmpty { localizedCommunityLabel.lowercase(Locale.getDefault()).tokens() }
            return titleTokens.any { titleToken ->
                localizedCommunityTokens.any { labelToken ->
                    titleToken == labelToken || titleToken.commonPrefixWith(labelToken).length >= MINIMUM_SHARED_PREFIX_LENGTH
                }
            }
        }

        private fun String.tokens(): List<String> =
            split(TOKEN_SEPARATOR).filter { token -> token.length >= MINIMUM_TOKEN_LENGTH }

        private companion object {
            val TOKEN_SEPARATOR = Regex("[^\\p{L}\\p{N}]+")
            const val ENGLISH_COMMUNITY_TOKEN = "community"
            const val MINIMUM_COMMUNITY_PLAYLISTS = 2
            const val MINIMUM_SHARED_PREFIX_LENGTH = 6
            const val MINIMUM_TOKEN_LENGTH = 4
        }
    }

class LoadCommunityPlaylistPreviewsUseCase
    @Inject
    constructor(
        private val repository: HomeRepository,
    ) {
        suspend operator fun invoke(section: HomePage.Section): HomePage.Section =
            supervisorScope {
                val semaphore = Semaphore(PREVIEW_LOAD_CONCURRENCY)
                val existingSongs = section.items.filterIsInstance<SongItem>().associateBy(SongItem::id)
                val previews =
                    section.featuredCards.map { card ->
                        async {
                            val currentPreview = card.itemIds.mapNotNull(existingSongs::get)
                            if (currentPreview.isNotEmpty()) {
                                card.id to currentPreview
                            } else {
                                val result =
                                    semaphore.withPermit {
                                        repository.loadPlaylistPreview(card.id, PREVIEW_SONG_COUNT)
                                    }
                                result.exceptionOrNull()?.let { throwable ->
                                    if (throwable is CancellationException) throw throwable
                                }
                                card.id to result.getOrDefault(emptyList())
                            }
                        }
                    }.awaitAll()
                        .toMap()
                val previewSongs = previews.values.flatten().distinctBy(SongItem::id)
                section.copy(
                    items = (section.items + previewSongs).distinctBy(YTItem::id),
                    featuredCards =
                        section.featuredCards.map { card ->
                            card.copy(itemIds = previews[card.id].orEmpty().map(SongItem::id))
                        },
                )
            }

        private companion object {
            const val PREVIEW_LOAD_CONCURRENCY = 3
            const val PREVIEW_SONG_COUNT = 3
        }
    }

@Immutable
data class QuickPickSeed(
    val id: String,
    val title: String,
    val artistNames: ImmutableList<String>,
    val artistIds: ImmutableList<String>,
) {
    val primaryArtistKey: String
        get() = artistIds.firstOrNull() ?: artistNames.firstOrNull()?.lowercase(Locale.ROOT) ?: id

    val searchQuery: String
        get() = listOf(title, artistNames.firstOrNull()).filterNotNull().filter(String::isNotBlank).joinToString(" ")
}

class LoadPersonalizedQuickPicksUseCase
    @Inject
    constructor(
        private val repository: HomeRepository,
    ) {
        suspend operator fun invoke(
            excludedSongIds: Set<String>,
            limit: Int = DEFAULT_RESULT_LIMIT,
            skippedSongCounts: Map<String, Int> = emptyMap(),
            blockedSongIds: Set<String> = emptySet(),
            signals: RecommendationSignals = RecommendationSignals(),
            discoveryBias: Float = DEFAULT_DISCOVERY_BIAS,
        ): Result<List<SongItem>> =
            runCatching {
                if (limit <= 0) return@runCatching emptyList()

                val seeds = repository.loadQuickPickSeeds(SEED_LIMIT, signals.timeBucketSongIds)
                if (seeds.isEmpty()) return@runCatching emptyList()

                val relatedResults =
                    supervisorScope {
                        seeds.map { seed ->
                            async { repository.loadRelatedSongs(seed) }
                        }.awaitAll()
                    }
                relatedResults.firstNotNullOfOrNull { result ->
                    result.exceptionOrNull() as? CancellationException
                }?.let { cancellation -> throw cancellation }
                if (relatedResults.none { result -> result.isSuccess }) {
                    relatedResults.firstNotNullOfOrNull { result -> result.exceptionOrNull() }?.let { throwable -> throw throwable }
                    return@runCatching emptyList()
                }

                val seedSongIds = seeds.mapTo(mutableSetOf(), QuickPickSeed::id)
                val seedArtistIds = seeds.flatMapTo(mutableSetOf(), QuickPickSeed::artistIds)
                val seedArtistNames =
                    seeds.flatMapTo(mutableSetOf()) { seed ->
                        seed.artistNames.map { name -> name.lowercase(Locale.ROOT) }
                    }
                val librarySongIds = repository.loadLibrarySongIds()
                val candidates = LinkedHashMap<String, QuickPickCandidate>()
                relatedResults.forEachIndexed { seedIndex, result ->
                    val songs = result.getOrNull() ?: return@forEachIndexed
                    songs.distinctBy(SongItem::id).take(RELATED_SONG_LIMIT).forEachIndexed { songIndex, song ->
                        if (song.id !in seedSongIds && song.id !in blockedSongIds) {
                            val artistAffinity =
                                if (
                                    song.artists.any { artist ->
                                        (artist.id != null && artist.id in seedArtistIds) ||
                                            artist.name.lowercase(Locale.ROOT) in seedArtistNames
                                    }
                                ) {
                                    ARTIST_AFFINITY_SCORE
                                } else {
                                    0
                                }
                            val seedWeight = (seeds.size - seedIndex) * SEED_WEIGHT
                            val positionWeight = RELATED_SONG_LIMIT - songIndex
                            val candidate =
                                candidates.getOrPut(song.id) {
                                    val skipCount = skippedSongCounts[song.id]?.coerceAtLeast(0) ?: 0
                                    val completedCount = signals.completedSongCounts[song.id]?.coerceAtLeast(0) ?: 0
                                    val likedBoost = if (song.id in signals.likedSongIds) LIKED_BOOST_SCORE else 0
                                    val completionBoost =
                                        minOf(completedCount, MAX_COMPLETION_BOOST_COUNT) * COMPLETION_BOOST_WEIGHT
                                    val timeBucketBoost =
                                        if (song.id in signals.timeBucketSongIds) TIME_BUCKET_BOOST_SCORE else 0
                                    QuickPickCandidate(
                                        song = song,
                                        firstSeenIndex = candidates.size,
                                        isInLibrary = song.id in librarySongIds,
                                        skipPenalty = minOf(skipCount, MAX_SKIP_PENALTY_COUNT) * SKIP_PENALTY_WEIGHT,
                                        signalBoost = likedBoost + completionBoost + timeBucketBoost,
                                    )
                                }
                            candidate.sourceCount += 1
                            candidate.score += seedWeight + positionWeight + artistAffinity
                        }
                    }
                }

                val rankedCandidates =
                    candidates.values
                        .sortedWith(
                            compareByDescending<QuickPickCandidate> { candidate -> candidate.effectiveScore }
                                .thenByDescending { candidate -> candidate.sourceCount }
                                .thenBy { candidate -> candidate.firstSeenIndex },
                        )

                val normalizedBias =
                    if (discoveryBias.isNaN()) DEFAULT_DISCOVERY_BIAS else discoveryBias.coerceIn(0f, 1f)
                val discoveryTarget = (limit * normalizedBias).roundToInt().coerceIn(0, limit)
                val libraryTarget = limit - discoveryTarget

                val discoverySongs =
                    rankedCandidates
                        .filterNot { candidate -> candidate.isInLibrary }
                        .map { candidate -> candidate.song }
                        .rotated(excludedSongIds, limit)
                val librarySongs =
                    rankedCandidates
                        .filter { candidate -> candidate.isInLibrary }
                        .map { candidate -> candidate.song }
                        .rotated(excludedSongIds, limit)

                val selected = ArrayList<SongItem>(limit)
                val selectedIds = HashSet<String>(limit)

                fun appendUpTo(
                    source: List<SongItem>,
                    maxToAdd: Int,
                ) {
                    var added = 0
                    for (song in source) {
                        if (selected.size >= limit || added >= maxToAdd) break
                        if (selectedIds.add(song.id)) {
                            selected.add(song)
                            added += 1
                        }
                    }
                }

                appendUpTo(discoverySongs, discoveryTarget)
                appendUpTo(librarySongs, libraryTarget)
                appendUpTo(discoverySongs, limit)
                appendUpTo(librarySongs, limit)
                selected
            }

        private fun List<SongItem>.rotated(
            excludedSongIds: Set<String>,
            limit: Int,
        ): List<SongItem> {
            val unseenSongs = filterNot { song -> song.id in excludedSongIds }
            val previousSongs = filter { song -> song.id in excludedSongIds }
            val rotationPool = unseenSongs.take(limit * ROTATION_POOL_MULTIPLIER).shuffled()
            return rotationPool + previousSongs.shuffled()
        }

        private data class QuickPickCandidate(
            val song: SongItem,
            val firstSeenIndex: Int,
            val isInLibrary: Boolean,
            val skipPenalty: Int,
            val signalBoost: Int,
            var sourceCount: Int = 0,
            var score: Int = 0,
        ) {
            val effectiveScore: Int
                get() = score + signalBoost - skipPenalty
        }

        private companion object {
            const val SEED_LIMIT = 6
            const val RELATED_SONG_LIMIT = 30
            const val DEFAULT_RESULT_LIMIT = 20
            const val ROTATION_POOL_MULTIPLIER = 3
            const val SEED_WEIGHT = 100
            const val ARTIST_AFFINITY_SCORE = 80
            const val LIKED_BOOST_SCORE = 120
            const val COMPLETION_BOOST_WEIGHT = 35
            const val MAX_COMPLETION_BOOST_COUNT = 5
            const val TIME_BUCKET_BOOST_SCORE = 40
            const val DEFAULT_DISCOVERY_BIAS = 0.5f
            const val SKIP_PENALTY_WEIGHT = 45
            const val MAX_SKIP_PENALTY_COUNT = 5
        }
    }
