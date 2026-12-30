/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import moe.rukamori.archivetune.R

private const val LUXIE_AVATAR_URL =
    "https://www.image2url.com/r2/default/images/1778336937348-ae254902-d59e-4fca-86ad-b96e2af8cc05.jpg"
private const val FORK_ISSUES_URL = "https://github.com/luxie47/ArchiveTune/issues"
private const val FORK_REPO_URL = "https://github.com/luxie47/ArchiveTune"
private const val DAILYFLOW_URL = "https://dailyflow-luxie.vercel.app"
private const val DAILYTRADE_URL = "https://github.com/luxie47/DailyTrade"
private const val CHAI_SUPPORT_URL = "https://buymeachai.ezee.li/luxie47"
private const val PORTFOLIO_URL = "https://daily-origin.vercel.app/"
private const val DISCORD_URL = "https://discord.gg/FRjGCfZxmF"
private const val X_URL = "https://x.com/luxie47"
private const val REDDIT_URL = "https://www.reddit.com/user/luxie47/"
private const val GITHUB_URL = "https://github.com/luxie47"

private val ChaiAmber = Color(0xFFF59E0B)
private val ChaiOrange = Color(0xFFEA580C)
private val ChaiAmberTextLight = Color(0xFFB45309)
private val ChaiAmberTextDark = Color(0xFFFBBF24)

private const val X_ICON_PATH =
    "M 18.901 1.153 h 3.68 l -8.04 9.19 L 24 22.846 h -7.406 l -5.8 -7.584 l -6.638 7.584 " +
        "H 0.474 l 8.6 -9.83 L 0 1.154 h 7.594 l 5.243 6.932 Z M 17.61 20.644 h 2.039 L 6.486 3.24 H 4.298 Z"

private const val REDDIT_ICON_PATH =
    "M 12 0 A 12 12 0 0 0 0 12 a 12 12 0 0 0 12 12 a 12 12 0 0 0 12 -12 A 12 12 0 0 0 12 0 z " +
        "M 17.01 4.744 c 0.688 0 1.25 0.561 1.25 1.249 a 1.25 1.25 0 0 1 -2.498 0.056 " +
        "l -2.597 -0.547 l -0.8 3.747 c 1.824 0.07 3.48 0.632 4.674 1.488 " +
        "c 0.308 -0.309 0.73 -0.491 1.207 -0.491 c 0.968 0 1.754 0.786 1.754 1.754 " +
        "c 0 0.716 -0.435 1.333 -1.01 1.614 a 3.111 3.111 0 0 1 0.042 0.52 " +
        "c 0 2.694 -3.13 4.87 -7.004 4.87 c -3.874 0 -7.004 -2.176 -7.004 -4.87 " +
        "c 0 -0.183 0.015 -0.366 0.043 -0.534 A 1.748 1.748 0 0 1 4.028 12 " +
        "c 0 -0.968 0.786 -1.754 1.754 -1.754 c 0.463 0 0.898 0.196 1.207 0.49 " +
        "c 1.207 -0.883 2.878 -1.43 4.744 -1.487 l 0.885 -4.182 " +
        "a 0.342 0.342 0 0 1 0.14 -0.197 a 0.35 0.35 0 0 1 0.238 -0.042 l 2.906 0.617 " +
        "a 1.214 1.214 0 0 1 1.108 -0.701 z " +
        "M 9.25 12 C 8.561 12 8 12.562 8 13.25 c 0 0.687 0.561 1.248 1.25 1.248 " +
        "c 0.687 0 1.248 -0.561 1.248 -1.249 c 0 -0.688 -0.561 -1.249 -1.249 -1.249 z " +
        "M 14.75 12 c -0.687 0 -1.248 0.561 -1.248 1.25 c 0 0.687 0.561 1.248 1.249 1.248 " +
        "c 0.688 0 1.249 -0.561 1.249 -1.249 c 0 -0.688 -0.561 -1.249 -1.249 -1.249 z " +
        "M 9.284 15.99 a 0.327 0.327 0 0 0 -0.231 0.094 a 0.33 0.33 0 0 0 0 0.463 " +
        "c 0.842 0.842 2.484 0.913 2.961 0.913 c 0.477 0 2.105 -0.056 2.961 -0.913 " +
        "a 0.361 0.361 0 0 0 0.029 -0.463 a 0.33 0.33 0 0 0 -0.464 0 " +
        "c -0.547 0.533 -1.684 0.73 -2.512 0.73 c -0.828 0 -1.979 -0.196 -2.512 -0.73 " +
        "a 0.326 0.326 0 0 0 -0.232 -0.095 z"

@Immutable
private data class LiteProject(
    val titleResId: Int,
    val descriptionResId: Int,
    val url: String,
)

@Immutable
private data class LiteSocialLink(
    val platformResId: Int,
    val handleResId: Int,
    val actionLabelResId: Int,
    val url: String,
    val iconResId: Int? = null,
    val imageVector: ImageVector? = null,
)

@Composable
fun AboutLiteSection(
    onOpenUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LuxieHeroCard()
        AboutForkCard(onOpenUri = onOpenUri)
        FeaturedProjectsSection(onOpenUri = onOpenUri)
        BuyMeAChaiCard(onOpenUri = onOpenUri)
        ConnectSection(onOpenUri = onOpenUri)
        CommunityNoteCard()
    }
}

@Composable
private fun LuxieHeroCard(modifier: Modifier = Modifier) {
    var targetRotation by rememberSaveable { mutableFloatStateOf(0f) }
    var spinCount by rememberSaveable { mutableIntStateOf(0) }
    var avatarLoaded by remember { mutableStateOf(false) }
    var avatarFailed by remember { mutableStateOf(false) }

    val animatedRotation by animateFloatAsState(
        targetValue = targetRotation,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "luxieAvatarSpin",
    )
    val cameraDistancePx = with(LocalDensity.current) { 12f * density }
    val avatarSpinCd = stringResource(R.string.about_lite_avatar_cd)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLargeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.about_lite_badge),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }

            Box(
                modifier =
                    Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            rotationY = animatedRotation
                            cameraDistance = cameraDistancePx
                        }
                        .clip(CircleShape)
                        .border(width = 2.dp, color = MaterialTheme.colorScheme.primary, shape = CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = avatarSpinCd,
                            onClick = {
                                targetRotation += 360f
                                spinCount += 1
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "L",
                    style = MaterialTheme.typography.displaySmallEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )

                if (!avatarFailed) {
                    AsyncImage(
                        model = LUXIE_AVATAR_URL,
                        contentDescription = avatarSpinCd,
                        contentScale = ContentScale.Crop,
                        onSuccess = { avatarLoaded = true },
                        onError = { avatarFailed = true },
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .alpha(if (avatarLoaded) 1f else 0f),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.about_lite_author_name),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.about_lite_author_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            if (spinCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.about_lite_spun_count, spinCount),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutForkCard(
    onOpenUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.about_lite_fork_title),
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.about_lite_fork_body_1),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.about_lite_fork_body_2),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onOpenUri(FORK_ISSUES_URL) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = ButtonDefaults.MinHeight),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                    Text(
                        text = stringResource(R.string.about_lite_report_issue),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = { onOpenUri(FORK_REPO_URL) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = ButtonDefaults.MinHeight),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.github),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
                    Text(
                        text = stringResource(R.string.about_lite_view_fork),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FeaturedProjectsSection(
    onOpenUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val projects =
        remember {
            listOf(
                LiteProject(
                    titleResId = R.string.about_lite_project_dailyflow_title,
                    descriptionResId = R.string.about_lite_project_dailyflow_desc,
                    url = DAILYFLOW_URL,
                ),
                LiteProject(
                    titleResId = R.string.about_lite_project_dailytrade_title,
                    descriptionResId = R.string.about_lite_project_dailytrade_desc,
                    url = DAILYTRADE_URL,
                ),
            )
        }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.about_lite_projects_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .padding(horizontal = 4.dp)
                    .semantics { heading() },
        )
        projects.forEach { project ->
            Surface(
                onClick = { onOpenUri(project.url) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(project.titleResId),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.about_lite_project_explore),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(project.descriptionResId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BuyMeAChaiCard(
    onOpenUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val badgeTextColor = if (isDark) ChaiAmberTextDark else ChaiAmberTextLight

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = ChaiAmber.copy(alpha = if (isDark) 0.14f else 0.10f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(width = 1.dp, color = ChaiAmber.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ChaiAmber.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.coffee),
                        contentDescription = null,
                        tint = ChaiAmber,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.about_lite_support_title),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Surface(
                            shape = CircleShape,
                            color = ChaiAmber.copy(alpha = 0.18f),
                            contentColor = badgeTextColor,
                        ) {
                            Text(
                                text = stringResource(R.string.about_lite_support_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.about_lite_support_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = { onOpenUri(CHAI_SUPPORT_URL) },
                shapes = ButtonDefaults.shapes(),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ChaiOrange,
                        contentColor = Color.White,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.coffee),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.about_lite_support_button),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ConnectSection(
    onOpenUri: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val xIcon = remember { buildBrandVector("XBrand", X_ICON_PATH) }
    val redditIcon = remember { buildBrandVector("RedditBrand", REDDIT_ICON_PATH) }

    val links =
        remember(xIcon, redditIcon) {
            listOf(
                LiteSocialLink(
                    platformResId = R.string.about_lite_connect_portfolio,
                    handleResId = R.string.about_lite_connect_portfolio_handle,
                    actionLabelResId = R.string.about_lite_action_visit,
                    url = PORTFOLIO_URL,
                    imageVector = Icons.Rounded.Work,
                ),
                LiteSocialLink(
                    platformResId = R.string.about_lite_connect_discord,
                    handleResId = R.string.about_lite_connect_discord_handle,
                    actionLabelResId = R.string.about_lite_action_join,
                    url = DISCORD_URL,
                    iconResId = R.drawable.discord,
                ),
                LiteSocialLink(
                    platformResId = R.string.about_lite_connect_x,
                    handleResId = R.string.about_lite_connect_x_handle,
                    actionLabelResId = R.string.about_lite_action_follow,
                    url = X_URL,
                    imageVector = xIcon,
                ),
                LiteSocialLink(
                    platformResId = R.string.about_lite_connect_reddit,
                    handleResId = R.string.about_lite_connect_reddit_handle,
                    actionLabelResId = R.string.about_lite_action_follow,
                    url = REDDIT_URL,
                    imageVector = redditIcon,
                ),
                LiteSocialLink(
                    platformResId = R.string.about_lite_connect_github,
                    handleResId = R.string.about_lite_connect_github_handle,
                    actionLabelResId = R.string.about_lite_action_follow,
                    url = GITHUB_URL,
                    iconResId = R.drawable.github,
                ),
            )
        }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.about_lite_connect_title),
            style = MaterialTheme.typography.titleLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .padding(horizontal = 4.dp)
                    .semantics { heading() },
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            links.forEach { link ->
                ConnectLinkRow(
                    link = link,
                    onClick = { onOpenUri(link.url) },
                )
            }
        }
    }
}

@Composable
private fun ConnectLinkRow(
    link: LiteSocialLink,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    link.iconResId != null -> {
                        Icon(
                            painter = painterResource(link.iconResId),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    link.imageVector != null -> {
                        Icon(
                            imageVector = link.imageVector,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(link.platformResId),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(link.handleResId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(link.actionLabelResId),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityNoteCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.favorite),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Text(
                text = stringResource(R.string.about_lite_community_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )

            Text(
                text = stringResource(R.string.about_lite_community_quote),
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Text(
                text = "— ${stringResource(R.string.about_lite_community_signoff)}",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun buildBrandVector(
    name: String,
    pathData: String,
): ImageVector {
    val nodes = PathParser().parsePathString(pathData).toNodes()
    return ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = nodes,
            fill = SolidColor(Color.Black),
        ).build()
}
