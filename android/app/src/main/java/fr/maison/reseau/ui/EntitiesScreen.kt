package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.Entity
import fr.maison.reseau.EntityFilter
import fr.maison.reseau.EntityListState
import fr.maison.reseau.EntityListViewModel
import fr.maison.reseau.EntityRow
import fr.maison.reseau.R
import fr.maison.reseau.deviceClass
import fr.maison.reseau.displayName
import fr.maison.reseau.isGreyOff
import fr.maison.reseau.searchIndex
import fr.maison.reseau.domainChips
import fr.maison.reseau.domainLabel
import fr.maison.reseau.filterRows
import fr.maison.reseau.groupRowsByDomain
import fr.maison.reseau.isUnavailable
import kotlinx.coroutines.launch
import fr.maison.reseau.rowStateText
import fr.maison.reseau.unavailableCount
import fr.maison.reseau.homonymHints
import java.time.Instant

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, color = color)

/** Row icon: [entityIconKind] by domain and device_class, drawn with the hand-made vectors. */
private fun entityIcon(e: Entity): ImageVector = when (entityIconKind(e.domain, deviceClass(e))) {
    EntityIconKind.Bulb -> AppIcons.Bulb
    EntityIconKind.Plug -> AppIcons.Plug
    EntityIconKind.Drop -> AppIcons.Drop
    EntityIconKind.Door -> AppIcons.Door
    EntityIconKind.Thermo -> AppIcons.Sensor
    EntityIconKind.Computer -> AppIcons.Computer
    EntityIconKind.Wifi -> AppIcons.Wifi
    EntityIconKind.Home -> AppIcons.Home
    EntityIconKind.Gear -> AppIcons.Gear
    EntityIconKind.Check -> AppIcons.Check
    EntityIconKind.Button -> AppIcons.Button
    EntityIconKind.Camera -> AppIcons.Camera
    EntityIconKind.Person -> AppIcons.Person
    EntityIconKind.Bolt -> AppIcons.Bolt
    EntityIconKind.Bell -> AppIcons.Bell
    EntityIconKind.Dot -> AppIcons.Dot
}

/** Entities tab: search, filter chips and the entities grouped by type. */
@Composable
fun EntitiesScreen(
    viewModel: EntityListViewModel,
    opening: Int,
    listState: LazyListState,
    onOpenEntity: (Entity) -> Unit,
    onOpenSettings: () -> Unit,
    filterOnOpening: EntityFilter = EntityFilter.All,
    selectedId: String? = null,
) {
    val c = LocalAppColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, opening) { viewModel.loadForOpening(opening, filterOnOpening) }

    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        TopBar(stringResource(R.string.tab_entities))
        when (val s = state) {
            EntityListState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            EntityListState.Unauthorized -> {
                Message(stringResource(R.string.main_unauthorized), c.error)
                Button(onClick = onOpenSettings, modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(stringResource(R.string.stats_unauthorized_settings))
                }
            }
            EntityListState.HaUnavailable -> Failure(stringResource(R.string.main_ha_unavailable)) { viewModel.retry() }
            EntityListState.Unreachable -> Failure(stringResource(R.string.main_banner_unreachable)) { viewModel.retry() }
            is EntityListState.Data -> DataContent(s.rows, query, filter, viewModel, listState, onOpenEntity, selectedId)
        }
    }
}

@Composable
private fun Message(text: String, color: Color = LocalAppColors.current.onSurface) {
    Text(text, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), style = style(16, 24, color = color))
}

@Composable
private fun Failure(text: String, onRetry: () -> Unit) {
    Message(text)
    Button(onClick = onRetry, modifier = Modifier.padding(horizontal = 16.dp)) { Text(stringResource(R.string.entities_retry)) }
}

@Composable
private fun DataContent(
    rows: List<EntityRow>,
    query: String,
    filter: EntityFilter,
    viewModel: EntityListViewModel,
    listState: LazyListState,
    onOpenEntity: (Entity) -> Unit,
    selectedId: String?,
) {
    val c = LocalAppColors.current
    val chips = remember(rows) { domainChips(rows) }
    val unavailable = remember(rows) { unavailableCount(rows) }
    val index = remember(rows) { searchIndex(rows) }
    val hints = remember(rows) { homonymHints(rows.map { it.entity }) }
    // Back to the top on a user change only: a LaunchedEffect(filter, query) would also fire on return from Detail.
    val scope = rememberCoroutineScope()
    val toTop = { scope.launch { listState.scrollToItem(0) } }
    val setFilter = { f: EntityFilter -> viewModel.setFilter(f); toTop() }
    SearchField(query, stringResource(R.string.entities_search, rows.size)) { viewModel.setQuery(it); toTop() }
    Row(
        Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(stringResource(R.string.entities_chip_all), filter == EntityFilter.All, { setFilter(EntityFilter.All) })
        FilterChip(
            stringResource(R.string.entities_chip_unavailable, unavailable),
            filter == EntityFilter.Unavailable,
            { setFilter(EntityFilter.Unavailable) },
            leadingIcon = AppIcons.Warning,
            leadingTint = c.error,
        )
        chips.forEach { chip ->
            FilterChip(chip.label, filter == EntityFilter.Domain(chip.domain), { setFilter(EntityFilter.Domain(chip.domain)) })
        }
    }
    val groups = remember(rows, filter, query) { groupRowsByDomain(filterRows(rows, filter, query, index)) }
    if (groups.isEmpty()) {
        Message(stringResource(R.string.entities_empty))
        return
    }
    val now = remember(rows) { Instant.now() }
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        groups.forEach { (domain, list) ->
            item(key = "group:$domain") {
                Text(
                    stringResource(R.string.entities_group_header, domainLabel(domain), list.size),
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
                    style = style(14, 20, FontWeight.Medium, c.onSurfaceVariant),
                )
            }
            items(list.size, key = { list[it].entity.entityId }) { i ->
                Column(Modifier.padding(horizontal = 16.dp).cardSegment(first = i == 0, last = i == list.size - 1)) {
                    if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(c.divider))
                    EntityRowItem(
                        list[i], now, onOpenEntity, hints[list[i].entity.entityId],
                        selected = list[i].entity.entityId == selectedId,
                    )
                }
            }
        }
        item(key = "end") { Box(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SearchField(query: String, hint: String, onChange: (String) -> Unit) {
    val c = LocalAppColors.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(56.dp)
            .clip(RoundedCornerShape(28.dp)).background(c.neutralChip)
            .padding(start = 20.dp, end = if (query.isEmpty()) 20.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(AppIcons.Search, null, Modifier.size(24.dp), tint = c.onSurfaceVariant)
        BasicTextField(
            value = query,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = style(16, 24, color = c.onSurface),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(hint, style = style(16, 24, color = c.onSurfaceVariant))
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            // V3.2-20 (G12): clearing also closes the keyboard and leaves the field.
            IconButton(onClick = { onChange(""); keyboard?.hide(); focusManager.clearFocus() }, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Close, stringResource(R.string.entities_search_clear), tint = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EntityRowItem(r: EntityRow, now: Instant, onOpen: (Entity) -> Unit, hint: String? = null, selected: Boolean = false) {
    val c = LocalAppColors.current
    val down = isUnavailable(r)
    val off = !down && isGreyOff(r.entity)
    val lines = entityRowText(hint, rowStateText(r, now) { formatDuration(it) })
    ListRow(
        title = displayName(r.entity),
        // V3.3: the entity shown in the detail pane (tablet in landscape) is highlighted and announced selected.
        modifier = if (selected) Modifier.background(c.primaryContainer).semantics { this.selected = true } else Modifier,
        height = 64.dp,
        // V3.2-22 (G15): two entities with the same name are told apart by the end of their entity_id; V3.4
        // (VAO-8): on its own line, cut in the middle, and the state on two lines at most (the duration stays whole).
        idLine = lines.idLine,
        subtitle = lines.state,
        subtitleMaxLines = lines.stateMaxLines,
        subtitleColor = if (down) c.onErrorContainer else c.onSurfaceVariant,
        leading = {
            when {
                down -> IconBadge(entityIcon(r.entity), tint = c.onErrorContainer, background = c.errorContainer)
                off -> IconBadge(entityIcon(r.entity), tint = c.onSurfaceVariant, background = c.neutralChip)
                else -> IconBadge(entityIcon(r.entity))
            }
        },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(formatPct(r.availabilityPct), style = style(14, 20, FontWeight.Medium, pctColor(r.availabilityPct)))
                Text(stringResource(R.string.entities_availability_period), style = style(12, 16, color = c.onSurfaceVariant))
            }
        },
        onClick = { onOpen(r.entity) },
    )
}
