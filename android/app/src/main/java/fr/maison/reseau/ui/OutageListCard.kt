package fr.maison.reseau.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.OutageItem
import java.time.LocalDate
import java.time.ZoneId

private const val OUTAGES_COLLAPSED = 3

private fun cardText(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, color = color)

/**
 * VAO-90 : carte des dernières coupures, partagée par le détail d'une entité et celui d'un appareil réseau.
 * [title] et [emptyText] viennent de l'écran appelant : aucun texte d'interface en dur ici.
 */
@Composable
fun OutageListCard(
    outages: List<OutageItem>,
    zone: ZoneId,
    today: LocalDate,
    title: String,
    emptyText: String,
) {
    val c = LocalAppColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (expanded) outages else outages.take(OUTAGES_COLLAPSED)
    AppCard {
        Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            Text(
                title,
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                style = cardText(14, 20, FontWeight.Medium, c.onSurfaceVariant),
            )
            if (outages.isEmpty()) {
                // Always shown (V3.2): an empty card says there is nothing, rather than disappearing.
                Text(
                    emptyText,
                    Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    style = cardText(14, 20, color = c.onSurfaceVariant),
                )
            }
            shown.forEach { item ->
                val o = item.outage
                ListRow(
                    outageTitle(o.startedAt, o.endedAt, zone, today),
                    height = 56.dp,
                    horizontalPadding = 20.dp,
                    subtitle = outageDuration(item.durationS, o.endReason, item.ongoing),
                    // V3.2-19 (G7): "durée · agent arrêté pendant la coupure" may wrap rather than be cut.
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    subtitleColor = if (item.ongoing) c.onErrorContainer else c.onSurfaceVariant,
                    leading = {
                        IconBadge(
                            AppIcons.Warning,
                            size = 36.dp,
                            tint = if (item.ongoing) c.onErrorContainer else c.onSurfaceVariant,
                            background = if (item.ongoing) c.errorContainer else c.neutralChip,
                        )
                    },
                )
            }
            if (outages.size > OUTAGES_COLLAPSED) {
                Box(
                    Modifier.fillMaxWidth().height(48.dp).clickable { expanded = !expanded }.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        if (expanded) androidx.compose.ui.res.stringResource(fr.maison.reseau.R.string.entity_outages_less)
                        else androidx.compose.ui.res.stringResource(fr.maison.reseau.R.string.entity_outages_more, outages.size),
                        style = cardText(14, 20, FontWeight.Medium, c.primary),
                    )
                }
            }
        }
    }
}
