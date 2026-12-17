package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.Entity
import fr.maison.reseau.FollowedUi
import fr.maison.reseau.FollowedViewModel
import fr.maison.reseau.EntityDetailViewModel
import fr.maison.reseau.OutageItem
import fr.maison.reseau.R
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.StatsPart
import fr.maison.reseau.groupAttributes
import fr.maison.reseau.isFollowed
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import fr.maison.reseau.displayName
import fr.maison.reseau.entityStateText
import fr.maison.reseau.typeLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val OUTAGES_COLLAPSED = 3

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, color = color)

/** Entity detail ([showBack]: false in the list pane of V3.3): banner, availability over the shared [period], last outages, attributes. [down]: the entity is unavailable. */
@Composable
fun EntityDetailScreen(
    viewModel: EntityDetailViewModel,
    followed: FollowedViewModel,
    down: Boolean,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit,
    showBack: Boolean = true,
    period: Int = Thresholds.DEFAULT_PERIOD,
) {
    val c = LocalAppColors.current
    val ui by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.load() }
    val entity = ui.entity
    val zone = ZoneId.systemDefault()
    val now = Instant.now()
    val today = now.atZone(zone).toLocalDate()

    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        // V3.3: no "Retour" arrow in the right pane of the list (tablet in landscape).
        TopBar(displayName(entity), onBack = if (showBack) onBack else null)
        if (ui.stats == StatsPart.NotFound) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text(
                    stringResource(R.string.entity_not_found),
                    style = style(22, 28, color = c.onSurface),
                    textAlign = TextAlign.Center,
                )
                Button(onClick = onBack) { Text(stringResource(R.string.main_back)) }
            }
            return@Column
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val level = if (down) StatusLevel.Error else StatusLevel.Ok
            StatusBanner(
                level,
                if (down) stringResource(R.string.entity_unavailable) else entityStateText(entity),
                sinceLine(entity.lastChanged, zone, now),
                contentSpacing = 12.dp,
            ) {
                val tint = if (down) c.onErrorContainer else c.onOkContainer
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.height(28.dp).clip(RoundedCornerShape(8.dp))
                            .border(1.dp, if (down) c.error else c.okBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(entity.entityId, style = style(13, 16, FontWeight.Medium, tint)) }
                    Spacer(Modifier.weight(1f))
                    // VAO-76 : bloc icône + libellé de suivi, à côté de l'état (maquette v3).
                    val followState by followed.state.collectAsStateWithLifecycle()
                    FollowAction(
                        followState,
                        entity.entityId,
                        tint = tint,
                        onToggle = { followed.toggle(entity.entityId) },
                        onRetry = { followed.retry() },
                    )
                }
            }
            when (val st = ui.stats) {
                StatsPart.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
                is StatsPart.Data -> {
                    AvailabilityCard(st, today, zone, period)
                    OutagesCard(st.outages, zone, today, period)
                }
                StatsPart.Unauthorized -> StatsErrorCard(
                    stringResource(R.string.main_unauthorized),
                    stringResource(R.string.stats_unauthorized_settings),
                    onOpenSettings,
                )
                else -> StatsErrorCard(
                    stringResource(R.string.detail_stats_unavailable),
                    stringResource(R.string.stats_retry),
                ) { viewModel.reload() }
            }
            AttributesCard(ui.entity, zone, now)
        }
    }
}

/**
 * VAO-76 : bloc « icône + libellé » de suivi (maquette v3 : 56 × 66 dp minimum, libellé 11 sp).
 * Un seul nœud fusionné pour TalkBack (l'icône est décorative, le libellé est la description).
 */
@Composable
private fun FollowAction(
    ui: FollowedUi,
    entityId: String,
    tint: Color,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
) {
    val c = LocalAppColors.current
    val followed = isFollowed(ui, entityId)
    val label = when {
        ui.failed -> stringResource(R.string.follow_failed)
        followed -> stringResource(R.string.follow_on)
        else -> stringResource(R.string.follow_off)
    }
    val action = when {
        ui.failed -> stringResource(R.string.follow_a11y_failed)
        followed -> stringResource(R.string.follow_a11y_on)
        else -> stringResource(R.string.follow_a11y_off)
    }
    val color = if (ui.failed) c.error else tint
    Column(
        Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = ui.ids != null && !ui.saving, onClickLabel = action) {
                if (ui.failed) onRetry() else onToggle()
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            if (followed) AppIcons.Eye else AppIcons.EyeOff,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = color,
        )
        Text(
            label,
            style = style(11, 14, FontWeight.Medium, color),
            maxLines = 1,
        )
    }
}

@Composable
private fun StatsErrorCard(message: String, action: String, onAction: () -> Unit) {    val c = LocalAppColors.current
    AppCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, style = style(14, 20, color = c.onSurface))
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun CardTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = style(14, 20, FontWeight.Medium, LocalAppColors.current.onSurfaceVariant))

@Composable
private fun AvailabilityCard(st: StatsPart.Data, today: LocalDate, zone: ZoneId, period: Int) {
    val c = LocalAppColors.current
    val end = today
    // VAO-25: the figure takes its threshold colour and its qualifier, announced together by TalkBack.
    val pctText = availabilityText(st.availabilityPct)
    val pctA11y = availabilityDescription(st.availabilityPct)
    AppCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardTitle(stringResource(R.string.entity_availability_title, period))
            // The qualifier makes the figure longer: it keeps its line and the summary goes below.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    pctText,
                    modifier = pctA11y?.let { d -> Modifier.semantics { contentDescription = d } } ?: Modifier,
                    style = style(28, 36, color = pctColor(st.availabilityPct)),
                )
                Text(
                    stringResource(
                        R.string.entity_availability_summary,
                        pluralStringResource(R.plurals.entity_outage_count, st.outageCount, st.outageCount),
                        formatDuration(st.totalDowntimeS),
                    ),
                    style = style(14, 20, color = c.onSurfaceVariant),
                )
            }
            coverageNote(st.observedPct, period, ChartGeometry.measuredDays(st.daily, period, end))?.let {
                Text(it, style = style(12, 16, color = c.onSurfaceVariant))
            }
            var sheet by rememberSaveable { mutableStateOf(false) }
            // Strip and its dates open the day sheet (a target taller than the 24 dp strip).
            Column(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.day_strip_open)) { sheet = true },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DayStrip(
                    period,
                    ChartGeometry.downDays(st.daily, period, end),
                    unknown = ChartGeometry.unknownDays(st.daily, period, end),
                )
                val dates = ChartGeometry.axisDates(end, period)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatShortDate(dates.first()), style = style(11, 16, color = c.onSurfaceVariant))
                    Text(formatShortDate(dates.last()), style = style(11, 16, color = c.onSurfaceVariant))
                }
            }
            if (sheet) {
                DaySheet(
                    stringResource(R.string.entity_availability_title, period),
                    st.daily,
                    onDismiss = { sheet = false },
                    outages = st.outages.map { it.outage },
                    zone = zone,
                )
            }
            DayStripLegend()
        }
    }
}

@Composable
private fun OutagesCard(outages: List<OutageItem>, zone: ZoneId, today: LocalDate, period: Int) {
    val c = LocalAppColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (expanded) outages else outages.take(OUTAGES_COLLAPSED)
    AppCard {
        Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
            CardTitle(stringResource(R.string.entity_outages_title), Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
            if (outages.isEmpty()) {
                // Always shown (V3.2): an empty card says there is nothing, rather than disappearing.
                Text(
                    stringResource(R.string.entity_outages_none, period),
                    Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                    style = style(14, 20, color = c.onSurfaceVariant),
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
                        if (expanded) stringResource(R.string.entity_outages_less)
                        else stringResource(R.string.entity_outages_more, outages.size),
                        style = style(14, 20, FontWeight.Medium, c.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun AttributesCard(entity: Entity, zone: ZoneId, now: Instant) {
    val c = LocalAppColors.current
    val first = listOf(
        stringResource(R.string.entity_name) to displayName(entity),
        stringResource(R.string.entity_type) to typeLabel(entity.domain),
        stringResource(R.string.entity_last_changed) to formatSince(entity.lastChanged, zone, now.atZone(zone).toLocalDate()),
    )
    // V3.2-22 (G14): translated attributes follow, then the raw ones under "Autres attributs" (nothing hidden).
    val groups = groupAttributes(entity.attributes)
    AppCard {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
            CardTitle(stringResource(R.string.entity_attributes), Modifier.padding(bottom = 4.dp))
            AttributeRows(first + groups.known)
            if (groups.others.isNotEmpty()) {
                CardTitle(
                    stringResource(R.string.entity_attributes_others),
                    Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
                )
                AttributeRows(groups.others)
            }
        }
    }
}

// V3.4 (VAO-9): the name takes the width it needs, up to half the row (R3), on one line (R1); a wider name gets its own
// line and the value goes below. Each name is measured once on one line and kept.
@Composable
private fun AttributeRows(rows: List<Pair<String, String>>) {
    val c = LocalAppColors.current
    val labelStyle = style(14, 20, color = c.onSurfaceVariant)
    val valueStyle = style(14, 20, color = c.onSurface)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val rowWidth = constraints.maxWidth
        val labelMax = maxWidth * ATTRIBUTE_LABEL_MAX_FRACTION
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { i, (label, value) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                val labelWidth = remember(label, labelStyle, measurer) {
                    measurer.measure(label, labelStyle, maxLines = 1, softWrap = false).size.width
                }
                when (attributeLayout(labelWidth, rowWidth)) {
                    AttributeLayout.SideBySide -> Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            label, Modifier.widthIn(max = labelMax), style = labelStyle,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            value, Modifier.weight(1f), style = valueStyle,
                            textAlign = TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AttributeLayout.Stacked -> Column(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            label, Modifier.fillMaxWidth(), style = labelStyle,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            value, Modifier.fillMaxWidth(), style = valueStyle,
                            textAlign = TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// V3.4 (VAO-9, R5): "Attributs" card with short, long and very long names, light and dark, at font scale 1.0 (S25)
// and 1.3 (tablet, phone width and landscape detail pane).
@Composable
private fun AttributeRowsSample() {
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) {
            Column(Modifier.background(LocalAppColors.current.background).padding(16.dp)) {
                AppCard {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
                        CardTitle("Attributs", Modifier.padding(bottom = 4.dp))
                        AttributeRows(
                            listOf(
                                "Nom" to "Alarme maison",
                                "Type" to "Alarme (alarm_control_panel)",
                                "Dernier changement" to "06:41",
                                "Classe d'appareil" to "motion",
                            ),
                        )
                        CardTitle("Autres attributs", Modifier.padding(top = 16.dp, bottom = 4.dp))
                        AttributeRows(
                            listOf(
                                "supported_features" to "15",
                                "code_arm_required" to "false",
                                "changed_by_user_with_a_really_long_attribute_name" to "Tableau de bord principal",
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun AttributeRowsPreview() = AttributeRowsSample()

@Preview(showBackground = true, fontScale = 1.3f, widthDp = 390)
@Composable
private fun AttributeRowsLargeFontPreview() = AttributeRowsSample()

@Preview(showBackground = true, fontScale = 1.3f, widthDp = 600)
@Composable
private fun AttributeRowsLargeFontPanePreview() = AttributeRowsSample()
