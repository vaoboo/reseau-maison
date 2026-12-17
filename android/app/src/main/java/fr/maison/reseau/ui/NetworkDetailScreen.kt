package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.NetworkDetailViewModel
import fr.maison.reseau.NetworkDevice
import fr.maison.reseau.R
import fr.maison.reseau.StatsPart
import fr.maison.reseau.effectiveLinkLabelRes
import fr.maison.reseau.knownRoom
import fr.maison.reseau.linkLabelRes
import fr.maison.reseau.networkDisplayName
import fr.maison.reseau.networkMac
import java.time.LocalDate
import java.time.ZoneId

private fun detailStyle(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, color = color)

/**
 * VAO-90 : fiche d'un appareil réseau. [inPane]: right pane of the two-pane layout (no back arrow,
 * tonal edit button); otherwise a full screen with the edit action in the top bar.
 * [absent]: the device left the last inventory; its last known values stay displayed.
 */
@Composable
fun NetworkDetailScreen(
    device: NetworkDevice,
    vm: NetworkDetailViewModel,
    inPane: Boolean,
    onEdit: () -> Unit,
    onBack: (() -> Unit)?,
    onOpenSettings: () -> Unit,
    absent: Boolean = false,
) {
    val c = LocalAppColors.current
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(vm) { vm.load() }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val unknown = stringResource(R.string.network_unknown_value)
    val name = networkDisplayName(device, stringResource(R.string.network_unknown))

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(name, onBack = onBack, actions = {
            if (!inPane) {
                TextButton(onClick = onEdit) { Text(stringResource(R.string.network_edit_action)) }
            }
        })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    listOfNotNull(
                        device.vendor,
                        stringResource(effectiveLinkLabelRes(device)),
                        stringResource(if (device.online) R.string.chip_online else R.string.chip_offline),
                    ).joinToString(" · "),
                    Modifier.weight(1f),
                    style = detailStyle(14, 20, color = c.onSurfaceVariant),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (inPane) {
                    FilledTonalButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.network_edit_action))
                    }
                }
            }
            if (absent) {
                AppCard {
                    Text(
                        stringResource(R.string.network_detail_absent),
                        Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        style = detailStyle(14, 20, FontWeight.Medium, c.onSurface),
                    )
                }
            }
            val lastSeen = device.lastSeenAt?.let { formatSince(it, zone, today) }
            StatusBanner(
                if (device.online) StatusLevel.Ok else StatusLevel.Error,
                stringResource(if (device.online) R.string.chip_online else R.string.chip_offline),
                if (lastSeen != null) stringResource(R.string.network_seen_at, lastSeen) else "",
                contentSpacing = 12.dp,
            )
            NetworkInfoCard(device, zone, today, unknown)
            when (val st = state.stats) {
                StatsPart.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
                is StatsPart.Data -> {
                    PresenceCard(st, state.days, zone, today, onSelectPeriod = { vm.selectPeriod(it) })
                    OutageListCard(
                        st.outages, zone, today,
                        title = stringResource(R.string.network_outages),
                        emptyText = stringResource(R.string.network_outages_none),
                    )
                }
                StatsPart.Unauthorized -> DetailErrorCard(
                    stringResource(R.string.main_unauthorized),
                    stringResource(R.string.stats_unauthorized_settings),
                    onOpenSettings,
                )
                StatsPart.NotFound -> DetailErrorCard(
                    stringResource(R.string.network_device_not_found),
                    stringResource(R.string.stats_retry),
                ) { vm.reload() }
                else -> DetailErrorCard(
                    stringResource(R.string.detail_stats_unavailable),
                    stringResource(R.string.stats_retry),
                ) { vm.reload() }
            }
        }
    }
}

@Composable
private fun DetailErrorCard(message: String, action: String, onAction: () -> Unit) {
    val c = LocalAppColors.current
    AppCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, style = detailStyle(14, 20, color = c.onSurface))
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun NetworkInfoCard(device: NetworkDevice, zone: ZoneId, today: LocalDate, unknown: String) {
    val c = LocalAppColors.current
    val mac = networkMac(device)
    val roomLabel = device.room?.let { key -> knownRoom(key)?.let { stringResource(it.labelRes) } }
        ?: stringResource(R.string.network_room_none)
    val customized = device.customLink?.takeIf { it.isNotBlank() }
    val linkValue = stringResource(effectiveLinkLabelRes(device)) +
        if (customized != null) " · " + stringResource(R.string.network_customized) else ""
    val ip = device.ip
    val ipValue = when {
        ip == null -> unknown
        !device.online -> "$ip · " + stringResource(R.string.network_ip_last_known)
        else -> ip
    }
    AppCard {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
            Text(
                stringResource(R.string.network_info_title),
                Modifier.padding(bottom = 4.dp),
                style = detailStyle(14, 20, FontWeight.Medium, c.onSurfaceVariant),
            )
            InfoRow(stringResource(R.string.network_info_original_name), device.name)
            InfoRow(stringResource(R.string.network_info_vendor), device.vendor ?: unknown)
            InfoRow(stringResource(R.string.network_info_ipv4), ipValue, mono = ip != null)
            InfoRow(stringResource(R.string.network_info_mac), mac ?: unknown, mono = mac != null)
            InfoRow(stringResource(R.string.network_info_link), linkValue)
            InfoRow(stringResource(R.string.network_info_detected_link), stringResource(linkLabelRes(device.link)))
            InfoRow(stringResource(R.string.network_info_room), roomLabel)
            InfoRow(
                stringResource(R.string.network_info_first_seen),
                device.firstSeenAt?.let { formatSince(it, zone, today) } ?: unknown,
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), style = detailStyle(14, 20, color = c.onSurfaceVariant), maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Text(
            value,
            Modifier.weight(1.2f),
            style = detailStyle(14, 20, color = c.onSurface).copy(
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            ),
            textAlign = TextAlign.End,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PresenceCard(
    st: StatsPart.Data,
    days: Int,
    zone: ZoneId,
    today: LocalDate,
    onSelectPeriod: (Int) -> Unit,
) {
    val c = LocalAppColors.current
    var sheet by rememberSaveable { mutableStateOf(false) }
    AppCard {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.network_presence),
                style = detailStyle(14, 20, FontWeight.Medium, c.onSurfaceVariant),
            )
            SegmentedSelector(
                listOf(stringResource(R.string.network_presence_30), stringResource(R.string.network_presence_60)),
                selected = if (days == 30) 0 else 1,
                onSelect = { onSelectPeriod(if (it == 0) 30 else 60) },
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatPct(st.availabilityPct), style = detailStyle(28, 36, color = pctColor(st.availabilityPct)))
                Text(
                    stringResource(
                        R.string.entity_availability_summary,
                        pluralStringResource(R.plurals.entity_outage_count, st.outageCount, st.outageCount),
                        formatDuration(st.totalDowntimeS),
                    ),
                    style = detailStyle(14, 20, color = c.onSurfaceVariant),
                )
            }
            coverageNote(st.observedPct, days, ChartGeometry.measuredDays(st.daily, days, today))?.let {
                Text(it, style = detailStyle(12, 16, color = c.onSurfaceVariant))
            }
            // Strip and its dates open the day sheet (a target taller than the 24 dp strip).
            Column(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.day_strip_open)) { sheet = true },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DayStrip(
                    days,
                    ChartGeometry.downDays(st.daily, days, today),
                    unknown = ChartGeometry.unknownDays(st.daily, days, today),
                )
                val dates = ChartGeometry.axisDates(today, days)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatShortDate(dates.first()), style = detailStyle(11, 16, color = c.onSurfaceVariant))
                    Text(formatShortDate(dates.last()), style = detailStyle(11, 16, color = c.onSurfaceVariant))
                }
            }
            if (sheet) {
                DaySheet(
                    stringResource(R.string.network_presence),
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
