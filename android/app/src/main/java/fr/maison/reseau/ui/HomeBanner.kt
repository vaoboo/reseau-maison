package fr.maison.reseau.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.R
import fr.maison.reseau.isStale
import fr.maison.reseau.newestCheckedAt
import java.time.Instant

sealed interface HomeBanner {
    data object AllOnline : HomeBanner
    data class Problems(val count: Int) : HomeBanner
    data object Stale : HomeBanner
    /** Agent itself unreachable (VPN cut, agent down): red, last known values greyed. */
    data object Unreachable : HomeBanner
    data object Empty : HomeBanner
}

/** Empty, then Stale (newest check > 5 min, or unparseable), then Problems, else AllOnline. */
fun homeBanner(components: List<ComponentStatus>, now: Instant): HomeBanner {
    if (components.isEmpty()) return HomeBanner.Empty
    val newest = newestCheckedAt(components)
    if (newest == null || isStale(newest, now)) return HomeBanner.Stale
    val down = components.count { !it.ok }
    return if (down > 0) HomeBanner.Problems(down) else HomeBanner.AllOnline
}

@Composable
fun HomeBannerView(banner: HomeBanner, modifier: Modifier = Modifier) {
    val (level, text) = when (banner) {
        HomeBanner.AllOnline -> Thresholds.Level.Good to stringResource(R.string.all_online)
        is HomeBanner.Problems ->
            Thresholds.Level.Bad to pluralStringResource(R.plurals.components_offline, banner.count, banner.count)
        HomeBanner.Stale -> Thresholds.Level.Unknown to stringResource(R.string.data_stale)
        HomeBanner.Unreachable -> Thresholds.Level.Bad to stringResource(R.string.agent_unreachable)
        HomeBanner.Empty -> return
    }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = level.containerColor()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = onContainerColor())
        }
    }
}
