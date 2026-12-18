package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.Entity
import fr.maison.reseau.EntityFilter
import fr.maison.reseau.OPENING_FILTER
import fr.maison.reseau.EntityListState
import fr.maison.reseau.EntityListViewModel
import fr.maison.reseau.EntityRow
import fr.maison.reseau.R
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.deviceClass
import fr.maison.reseau.cutTitleInTheMiddle
import fr.maison.reseau.displayName
import fr.maison.reseau.isGreyOff
import fr.maison.reseau.searchIndex
import fr.maison.reseau.typeChips
import fr.maison.reseau.typeChipIndex
import fr.maison.reseau.TypeChip
import fr.maison.reseau.AvailabilityCounts
import fr.maison.reseau.EmptyMessage
import fr.maison.reseau.emptyListMessage
import fr.maison.reseau.Availability
import fr.maison.reseau.toggleAvailability
import fr.maison.reseau.toggleType
import fr.maison.reseau.filterRows
import fr.maison.reseau.groupRows
import fr.maison.reseau.filterGroups
import fr.maison.reseau.isUnavailable
import kotlinx.coroutines.launch
import fr.maison.reseau.rowStateText
import fr.maison.reseau.availabilityCounts
import fr.maison.reseau.periodLabel
import java.time.Instant
import kotlinx.serialization.json.JsonObject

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

/** Entities tab: search, combined filter chips and the entities grouped by device (by type with an older agent). */
@Composable
fun EntitiesScreen(
    viewModel: EntityListViewModel,
    opening: Int,
    period: Int,
    listState: LazyListState,
    onOpenEntity: (Entity) -> Unit,
    onOpenSettings: () -> Unit,
    filterOnOpening: EntityFilter = OPENING_FILTER,
    selectedId: String? = null,
) {
    val c = LocalAppColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    // VAO-26: the shared period is part of the opening; a new period reloads the list.
    LaunchedEffect(viewModel, opening, period) { viewModel.loadForOpening(opening, filterOnOpening, period) }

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
            is EntityListState.Data -> DataContent(s.rows, s.devicesKnown, query, filter, viewModel, listState, onOpenEntity, selectedId, period)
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
    devicesKnown: Boolean,
    query: String,
    filter: EntityFilter,
    viewModel: EntityListViewModel,
    listState: LazyListState,
    onOpenEntity: (Entity) -> Unit,
    selectedId: String?,
    period: Int,
) {
    val c = LocalAppColors.current
    val chips = remember(rows) { typeChips(rows) }
    val counts = remember(rows, filter.type) { availabilityCounts(rows, filter.type, chips) }
    val index = remember(rows) { searchIndex(rows) }
    val noDevice = stringResource(R.string.entities_no_device)
    // V3.4 (VAO-6): groups by Home Assistant device (short names), or by type with an older agent.
    val allGroups = remember(rows, devicesKnown, noDevice) { groupRows(rows, devicesKnown, noDevice) }
    // Back to the top on a user change only: a LaunchedEffect(filter, query) would also fire on return from Detail.
    val scope = rememberCoroutineScope()
    val toTop = { scope.launch { listState.scrollToItem(0) } }
    val setFilter = { f: EntityFilter -> viewModel.setFilter(f); toTop(); Unit }
    SearchField(
        query,
        stringResource(R.string.entities_search, rows.size),
        stringResource(R.string.entities_search_clear),
    ) { viewModel.setQuery(it); toTop() }
    ChipsRow(filter, chips, counts, setFilter)
    val groups = remember(allGroups, filter, query) {
        filterGroups(allGroups, filterRows(rows, filter, query, index, chips).mapTo(HashSet()) { it.entity.entityId })
    }
    if (groups.isEmpty()) {
        // V3.4 (VAO-6): the chip stays checked; the message says why the list is empty.
        Message(
            when (emptyListMessage(filter, query)) {
                EmptyMessage.NoUnavailable -> stringResource(R.string.entities_empty_unavailable)
                EmptyMessage.NoMatch -> stringResource(R.string.entities_empty)
            },
        )
        return
    }
    // VAO-25: the thresholds are explained in words, not by colour alone.
    PctLegend()
    val now = remember(rows) { Instant.now() }
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        groups.forEach { group ->
            val list = group.rows
            item(key = "group:${group.key}") { GroupHeader(group.label, list.size) }
            items(list.size, key = { list[it].row.entity.entityId }) { i ->
                Column(Modifier.padding(horizontal = 16.dp).cardSegment(first = i == 0, last = i == list.size - 1)) {
                    if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(c.divider))
                    EntityRowItem(
                        list[i].row, now, onOpenEntity, list[i].hint,
                        selected = list[i].row.entity.entityId == selectedId,
                        title = list[i].title,
                        period = period,
                    )
                }
            }
        }
        item(key = "end") { Box(Modifier.height(16.dp)) }
    }
}

/**
 * V3.4 (VAO-6): one scrolling row, two families. Availability: "Toutes", "Indisponibles · N", "Disponibles · M",
 * "Avec coupures · K" (V3.5, VAO-19); a 1 × 24 dp divider (outline, Material outline); then the type chips.
 * The checked type chip is scrolled into view on each selection and screen rebuild (VAO-30).
 * Tapping a checked chip unchecks it.
 */
@Composable
private fun ChipsRow(filter: EntityFilter, chips: List<TypeChip>, counts: AvailabilityCounts, onFilter: (EntityFilter) -> Unit) {
    val c = LocalAppColors.current
    val state = rememberLazyListState()
    LaunchedEffect(filter.type, chips) {
        typeChipIndex(filter.type, chips)?.let { state.animateScrollToItem(it) }
    }
    LazyRow(
        state = state,
        modifier = Modifier.padding(top = 12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") {
            FilterChip(stringResource(R.string.entities_chip_all), filter.isAll, { onFilter(EntityFilter.All) })
        }
        item(key = "unavailable") {
            FilterChip(
                stringResource(R.string.entities_chip_unavailable, counts.unavailable),
                filter.availability == Availability.Unavailable,
                { onFilter(filter.toggleAvailability(Availability.Unavailable)) },
                leadingIcon = AppIcons.Warning,
                leadingTint = c.error,
            )
        }
        item(key = "available") {
            FilterChip(
                stringResource(R.string.entities_chip_available, counts.available),
                filter.availability == Availability.Available,
                { onFilter(filter.toggleAvailability(Availability.Available)) },
            )
        }
        // V3.5 (VAO-19): destination of "Voir tout" in the À surveiller card.
        item(key = "withOutage") {
            FilterChip(
                stringResource(R.string.entities_chip_with_outage, counts.withOutage),
                filter.availability == Availability.WithOutage,
                { onFilter(filter.toggleAvailability(Availability.WithOutage)) },
            )
        }
        if (chips.isNotEmpty()) {
            item(key = "divider") { Box(Modifier.width(1.dp).height(24.dp).background(c.outline)) }
        }
        items(chips.size, key = { "type:${chips[it].type}" }) { i ->
            FilterChip(chips[i].label, filter.type == chips[i].type, { onFilter(filter.toggleType(chips[i].type)) })
        }
    }
}

/** VAO-25: one small line explaining the percentage colours, above the list. */
@Composable
private fun PctLegend() {
    Text(
        stringResource(R.string.entities_pct_legend),
        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 4.dp),
        style = style(12, 16, color = LocalAppColors.current.onSurfaceVariant),
    )
}

/** Group header "Caméra garage · 4": a heading on one line, ellipsis at the end (R1). */
@Composable
private fun GroupHeader(label: String, count: Int) {
    val c = LocalAppColors.current
    Text(
        stringResource(R.string.entities_group_header, label, count),
        Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
        style = style(14, 20, FontWeight.Medium, c.onSurfaceVariant),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun EntityRowItem(
    r: EntityRow,
    now: Instant,
    onOpen: (Entity) -> Unit,
    hint: String? = null,
    selected: Boolean = false,
    title: String = displayName(r.entity),
    period: Int = Thresholds.DEFAULT_PERIOD,
) {
    val c = LocalAppColors.current
    val down = isUnavailable(r)
    val off = !down && isGreyOff(r.entity)
    // VAO-110 (UX-03) : « 1 j 9 h » reste d'un bloc à la police 1,3.
    val lines = entityRowText(hint, bondUnits(rowStateText(r, now) { formatDuration(it) }))
    // V3.4 (VAO-10): on the selected row (primaryContainer), every text is onPrimaryContainer and the badge has a ring.
    val inks = entityRowInks(selected, down, r.availabilityPct)
    // VAO-25: the figure is followed by its qualifier, and TalkBack says both.
    val pctText = availabilityText(r.availabilityPct)
    val pctA11y = availabilityDescription(r.availabilityPct)
    ListRow(
        title = title,
        // VAO-29 (R1): an entity without a Home Assistant name shows its entity_id, cut in the middle.
        titleMiddleEllipsis = cutTitleInTheMiddle(r.entity),
        titleColor = inks.title.color(c),
        // V3.3: the entity shown in the detail pane (tablet in landscape) is highlighted and announced selected.
        modifier = if (selected) Modifier.background(c.primaryContainer).semantics { this.selected = true } else Modifier,
        height = 64.dp,
        // V3.2-22 (G15): two entities with the same name are told apart by the end of their entity_id; V3.4
        // (VAO-8): on its own line, cut in the middle, and the state on two lines at most (the duration stays whole).
        idLine = lines.idLine,
        subtitle = lines.state,
        subtitleMaxLines = lines.stateMaxLines,
        subtitleColor = inks.state.color(c),
        leading = {
            when {
                down -> IconBadge(entityIcon(r.entity), tint = c.onErrorContainer, background = c.errorContainer, ring = inks.badgeRing)
                off -> IconBadge(entityIcon(r.entity), tint = c.onSurfaceVariant, background = c.neutralChip, ring = inks.badgeRing)
                else -> IconBadge(entityIcon(r.entity), ring = inks.badgeRing)
            }
        },
        trailing = {
            Column(
                horizontalAlignment = Alignment.End,
                modifier = pctA11y?.let { d -> Modifier.semantics { contentDescription = d } } ?: Modifier,
            ) {
                Text(pctText, style = style(14, 20, FontWeight.Medium, inks.pct.color(c)))
                Text(periodLabel(period), style = style(12, 16, color = inks.period.color(c)))
            }
        },
        onClick = { onOpen(r.entity) },
    )
}

// V3.4 (VAO-10, R5): selected rows (available, then unavailable) and an unselected unavailable row, at font scale 1.3
// in the 420 dp of the tablet list, light and dark.
@Preview(showBackground = true, fontScale = 1.3f, widthDp = 420)
@Composable
private fun EntityRowSelectedPreview() {
    val now = Instant.parse("2026-12-11T12:00:00Z")
    fun row(id: String, name: String, state: String, pct: Double, down: Boolean) = EntityRow(
        Entity(id, id.substringBefore('.'), state, name, null, "2026-12-11T06:23:00Z", JsonObject(emptyMap())), pct, down,
    )
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) {
            Column(Modifier.background(LocalAppColors.current.surface)) {
                EntityRowItem(row("light.salon", "Salon", "on", 100.0, false), now, {}, selected = true)
                EntityRowItem(row("button.mark_calls_read", "Mark calls as read", "unavailable", 0.0, true), now, {}, selected = true)
                EntityRowItem(row("camera.garage", "IpCam_Garage", "unavailable", 0.0, true), now, {})
            }
        }
    }
}

// V3.4 (VAO-6, R5): chip row, group header and short-named rows, at font scale 1.0 (S25) and 1.3 (tablet), light and dark.
@Composable
private fun EntitiesChipsAndGroupSample() {
    val now = Instant.parse("2026-12-11T12:00:00Z")
    fun row(id: String, name: String, state: String, pct: Double, down: Boolean) = EntityRow(
        Entity(id, id.substringBefore('.'), state, name, null, "2026-12-11T06:23:00Z", JsonObject(emptyMap()), "d1", "Caméra garage"),
        pct, down,
    )
    val chips = listOf(
        TypeChip("*buttons*", "Boutons"), TypeChip("cover", "Volets"), TypeChip("binary_sensor", "Détecteurs"),
        TypeChip("sensor", "Capteurs"), TypeChip("*others*", "Autres"),
    )
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) {
            Column(Modifier.background(LocalAppColors.current.background)) {
                ChipsRow(EntityFilter(Availability.Unavailable, "cover"), chips, AvailabilityCounts(12, 174, 9)) {}
                PctLegend()
                GroupHeader("Caméra garage du fond du jardin, côté portail", 2)
                Column(Modifier.padding(horizontal = 16.dp).background(LocalAppColors.current.surface)) {
                    EntityRowItem(row("binary_sensor.cam_motion", "Caméra garage Mouvement", "unavailable", 94.2, true), now, {}, title = "Mouvement")
                    EntityRowItem(row("button.cam_pan", "Caméra garage Pan left", "unknown", 100.0, false), now, {}, title = "Pan left")
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun EntitiesChipsAndGroupPreview() = EntitiesChipsAndGroupSample()

@Preview(showBackground = true, fontScale = 1.3f, widthDp = 420)
@Composable
private fun EntitiesChipsAndGroupLargeFontPreview() = EntitiesChipsAndGroupSample()
