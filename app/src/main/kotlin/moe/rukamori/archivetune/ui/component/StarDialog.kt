/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
fun StarDialog(
    @Suppress("UNUSED_PARAMETER") onDismissRequest: () -> Unit,
    onSupport: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onLater: () -> Unit,
) {
    LaunchedEffect(Unit) {
        onSupport()
    }
}
