package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.EntityRow
import fr.maison.reseau.R
import fr.maison.reseau.isUnavailable
import fr.maison.reseau.rowStateText
import java.time.Instant

/**
 * VAO-76 : « Suivis » - entités suivies par CET appareil (sélection locale à l'appareil,
 * stockée par l'agent), groupées par appareil Home Assistant ou par type.
 */
@Composable
fun SuivisScreen(
    rows: List<EntityRow>,
    devicesKnown: Boolean,
    ids: Set<String>,
    onOpenEntity: (String) -> Unit,
    onBrowseEntities: () -> Unit,
    onBack: () -> Unit,
) {
    val c = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        TopBar(stringResource(R.string.suivis_title), onBack = onBack)
        var query by rememberSaveable { mutableStateOf("") }
        val followedCount = rows.count { it.entity.entityId in ids }
        // VAO-79 : même champ de recherche que la liste Entités, seulement quand il y a des suivis.
        if (followedCount > 0) {
            SearchField(
                query,
                stringResource(R.string.entities_search, followedCount),
                stringResource(R.string.entities_search_clear),
            ) { query = it }
        }
        val groups = remember(rows, ids, devicesKnown, query) { suivisSearchGroups(rows, ids, devicesKnown, query) }
        if (groups.isEmpty()) {
            if (followedCount == 0) {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(AppIcons.Eye, null, Modifier.size(48.dp), tint = c.onSurfaceVariant)
                    Text(
                        stringResource(R.string.suivis_empty),
                        Modifier.padding(top = 16.dp),
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onBrowseEntities,
                        modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.suivis_browse)) }
                }
            } else {
                Text(
                    stringResource(R.string.entities_empty_search, query),
                    Modifier.padding(24.dp),
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = c.onSurfaceVariant,
                )
            }
            return@Column
        }
        val now = remember(rows) { Instant.now() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            groups.forEach { group ->
                item(key = "group:${group.key}") {
                    Text(
                        stringResource(R.string.entities_group_header, group.label, group.rows.size),
                        Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                items(group.rows, key = { it.row.entity.entityId }) { grouped ->
                    val r = grouped.row
                    ListRow(
                        grouped.title,
                        subtitle = rowStateText(r, now) { formatDuration(it) },
                        subtitleColor = if (isUnavailable(r)) c.onErrorContainer else c.onSurfaceVariant,
                        trailing = {
                            Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = c.onSurfaceVariant)
                        },
                        onClick = { onOpenEntity(r.entity.entityId) },
                    )
                }
            }
        }
    }
}
