package fr.maison.reseau.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import fr.maison.reseau.AgentApi
import fr.maison.reseau.ApiResult
import fr.maison.reseau.NetworkCounts
import fr.maison.reseau.NetworkDetailViewModel
import fr.maison.reseau.NetworkDevice
import fr.maison.reseau.NetworkEditViewModel
import fr.maison.reseau.NetworkFilter
import fr.maison.reseau.NetworkProfile
import fr.maison.reseau.NetworkResponse
import fr.maison.reseau.NETWORK_NEW_GROUP
import fr.maison.reseau.NETWORK_NO_ROOM
import fr.maison.reseau.NETWORK_ROOMS
import fr.maison.reseau.R
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.draftOf
import fr.maison.reseau.effectiveLinkLabelRes
import fr.maison.reseau.filterNetworkDevices
import fr.maison.reseau.groupNetworkDevices
import fr.maison.reseau.knownRoom
import fr.maison.reseau.networkDisplayName
import fr.maison.reseau.networkMac
import fr.maison.reseau.networkSubtitle
import fr.maison.reseau.onlineNetworkCounts
import fr.maison.reseau.onlineNetworkDevices
import fr.maison.reseau.withProfile
import fr.maison.reseau.withProfiles
import java.time.LocalDate
import java.time.ZoneId

private sealed interface NetworkUiState {
    data object Loading : NetworkUiState
    data class Data(val response: NetworkResponse) : NetworkUiState
    data object Error : NetworkUiState
}

/**
 * Network inventory: a separate screen, never a fourth/fifth tab.
 * VAO-90: grouped by room, IPv4 in monospace, and list + detail side by side in Expanded.
 */
@Composable
fun NetworkScreen(api: AgentApi, onBack: () -> Unit, onOpenSettings: () -> Unit, initialMac: String? = null) {
    var state by remember { mutableStateOf<NetworkUiState>(NetworkUiState.Loading) }
    var filter by remember { mutableStateOf(NetworkFilter.All) }
    var query by remember { mutableStateOf("") }
    var attempt by remember { mutableStateOf(0) }
    // VAO-90: the selected device by MAC; the Expanded pane keeps it, Compact shows the detail full screen.
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    // VAO-95 : MAC d'un deep link caia://reseau/<MAC> (ou extra notification) -> détail de cet appareil.
    LaunchedEffect(initialMac) { if (!initialMac.isNullOrBlank()) selected = initialMac }
    var lastDevice by remember { mutableStateOf<NetworkDevice?>(null) }
    // VAO-90: edit sheet of one device; a profile saved is applied to the list and the detail without a reload.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var editOpening by rememberSaveable { mutableIntStateOf(0) }
    val savedProfiles = remember { mutableStateMapOf<String, NetworkProfile>() }
    LaunchedEffect(api, attempt) {
        state = when (val r = api.network()) {
            is ApiResult.Ok -> NetworkUiState.Data(r.value)
            ApiResult.Unauthorized -> {
                onOpenSettings()
                NetworkUiState.Error
            }
            else -> NetworkUiState.Error
        }
    }
    val layout = LocalAppLayout.current
    val response = (state as? NetworkUiState.Data)?.response
    val device = response?.devices?.firstOrNull { networkMac(it) == selected }?.let { d ->
        d.withProfile(networkMac(d)?.let { savedProfiles[it] })
    }
    // VAO-90: keeps the last known card, so a device leaving the inventory says so instead of closing.
    LaunchedEffect(device) { if (device != null) lastDevice = device }
    val detailDevice = device ?: lastDevice?.takeIf { networkMac(it) == selected }
    val absent = selected != null && device == null && detailDevice != null
    // In the two-pane layout the selection is not a navigation step: Back leaves the screen.
    BackHandler(enabled = selected != null && layout != AppLayout.Expanded) { selected = null }
    val colors = LocalAppColors.current
    val detail: @Composable (NetworkDevice, Boolean) -> Unit = { d, inPane ->
        val mac = networkMac(d)
        val component = d.component ?: mac?.let { "net:$it" } ?: ""
        val detailVm: NetworkDetailViewModel = viewModel(
            key = "net-detail:$component",
            factory = NetworkDetailViewModel.Factory(api, component),
        )
        val editingMac = editing
        NetworkDetailScreen(
            d, detailVm, inPane = inPane,
            onEdit = {
                if (mac != null) {
                    editing = mac
                    editOpening++
                }
            },
            onBack = if (inPane) null else ({ selected = null }),
            onOpenSettings = onOpenSettings,
            absent = absent,
        )
        if (editingMac != null) {
            val editVm: NetworkEditViewModel = viewModel(
                key = "net-edit:$editingMac:$editOpening",
                factory = NetworkEditViewModel.Factory(api, editingMac, draftOf(d)),
            )
            NetworkEditSheet(
                d, editVm,
                onDismiss = { editing = null },
                onSaved = { profile ->
                    savedProfiles[editingMac] = profile
                    editing = null
                },
                onOpenSettings = onOpenSettings,
            )
        }
    }
    Box(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        if (layout == AppLayout.Expanded) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(LIST_PANE_WIDTH_DP.dp).fillMaxHeight()) {
                    NetworkListPane(state, filter, { filter = it }, query, { query = it },
                        onRetry = { attempt++ }, onRefresh = { attempt++ }, onBack = onBack,
                        onSelect = { selected = it }, profiles = savedProfiles)
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(colors.divider))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val d = detailDevice
                    if (d != null) {
                        detail(d, true)
                    } else {
                        PickDevicePane(onlineNetworkDevices(response?.devices.orEmpty()).size)
                    }
                }
            }
        } else if (detailDevice != null) {
            detail(detailDevice, false)
        } else {
            NetworkListPane(state, filter, { filter = it }, query, { query = it },
                onRetry = { attempt++ }, onRefresh = { attempt++ }, onBack = onBack,
                onSelect = { selected = it }, profiles = savedProfiles)
        }
    }
}

@Composable
private fun NetworkListPane(
    state: NetworkUiState,
    filter: NetworkFilter,
    onFilter: (NetworkFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    profiles: Map<String, NetworkProfile>,
) {
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.network_title), onBack = onBack, actions = {
            TopBarAction(AppIcons.Refresh, stringResource(R.string.network_refresh), onClick = onRefresh)
        })
        when (val s = state) {
            NetworkUiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            NetworkUiState.Error -> Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(R.string.network_error), color = LocalAppColors.current.error, fontSize = 18.sp)
                Button(onClick = onRetry, Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.stats_retry)) }
            }
            is NetworkUiState.Data -> NetworkData(s.response, filter, onFilter, query, onQuery, onRetry, onSelect, profiles)
        }
    }
}

@Composable
private fun NetworkData(
    response: NetworkResponse,
    filter: NetworkFilter,
    onFilter: (NetworkFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit,
    profiles: Map<String, NetworkProfile> = emptyMap(),
) {
    if (!response.available) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(response.error ?: stringResource(R.string.network_error), color = LocalAppColors.current.error, fontSize = 18.sp)
            Button(onClick = onRetry, Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.stats_retry)) }
        }
        return
    }
    // VAO-91 : les profils enregistrés sont appliqués avant comptage, recherche et regroupement,
    // pour que la liste (groupes compris) reflète l'enregistrement sans recharger.
    val online = onlineNetworkDevices(response.devices).withProfiles(profiles)
    val c = onlineNetworkCounts(online)
    NetworkSummary(response.polledAt, c)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // VAO-67: a change of search or chip goes back to the top, like in Entities.
    val toTop = { scope.launch { listState.scrollToItem(0) } }
    val setFilter = { f: NetworkFilter -> onFilter(f); toTop(); Unit }
    SearchField(
        query,
        stringResource(R.string.network_search, online.size),
        stringResource(R.string.network_search_clear),
    ) { onQuery(it); toTop() }
    // VAO-90: the counters follow the effective link; the row scrolls on a narrow phone.
    Row(
        Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(stringResource(R.string.network_chip_all, c.total), filter == NetworkFilter.All, onClick = { setFilter(NetworkFilter.All) })
        FilterChip(stringResource(R.string.network_chip_wired, c.wired), filter == NetworkFilter.Wired, onClick = { setFilter(NetworkFilter.Wired) })
        FilterChip(stringResource(R.string.network_chip_wifi, c.wifi), filter == NetworkFilter.Wifi, onClick = { setFilter(NetworkFilter.Wifi) })
        FilterChip(stringResource(R.string.network_chip_new, c.new), filter == NetworkFilter.New, onClick = { setFilter(NetworkFilter.New) })
    }
    // VAO-96 : puces pièce multi-sélection. Compteurs (règle BA) : en ligne + filtre lien actif,
    // hors recherche et hors sélection. « Sans pièce » masquée si vide (roomChips).
    var selectedRooms by remember { mutableStateOf(emptySet<String>()) }
    Row(
        Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fr.maison.reseau.roomChips(online, filter).forEach { chip ->
            val label = if (chip.key == NETWORK_NO_ROOM) stringResource(R.string.network_group_none)
                else knownRoom(chip.key)?.let { stringResource(it.labelRes) } ?: chip.key
            FilterChip(
                stringResource(R.string.network_room_chip, label, chip.count),
                chip.key in selectedRooms,
                onClick = {
                    selectedRooms = if (chip.key in selectedRooms) selectedRooms - chip.key else selectedRooms + chip.key
                    toTop()
                },
            )
        }
    }
    val roomLabels = roomLabels()
    // VAO-69 keeps offline devices out first; VAO-67 then applies the chip and the search.
    val devices = filterNetworkDevices(online, filter, query, roomLabels, selectedRooms)
    if (devices.isEmpty()) {
        if (query.isBlank() && selectedRooms.isNotEmpty()) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(R.string.network_room_empty), color = LocalAppColors.current.onSurfaceVariant,
                    fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
                TextButton(onClick = { selectedRooms = emptySet(); toTop() }, Modifier.padding(top = 16.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.network_rooms_clear))
                }
            }
        } else if (query.isNotBlank()) {
            // VAO-67: distinct empty state for a fruitless search, even with a chip checked (VAO-18 pattern).
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.network_empty_search, query.trim()),
                    color = LocalAppColors.current.onSurfaceVariant,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                TextButton(
                    onClick = { onQuery(""); keyboard?.hide(); focusManager.clearFocus(); toTop() },
                    Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.network_search_clear)) }
            }
        } else {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text(stringResource(R.string.network_empty), color = LocalAppColors.current.onSurfaceVariant, fontSize = 16.sp)
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 16.dp), state = listState) {
        for (group in groupNetworkDevices(devices)) {
            item(key = "header:${group.key}") { NetworkGroupHeader(group) }
            itemsIndexed(group.devices, key = { index, d -> "${group.key}:$index:${networkMac(d) ?: d.key}" }) { _, d ->
                NetworkRow(d, onClick = { onSelect(networkMac(d) ?: d.key) })
            }
        }
    }
}

/** VAO-90: "N appareils · recensé à HH:MM" when the agent says when it polled; the old summary otherwise. */
@Composable
private fun NetworkSummary(polledAt: String?, c: NetworkCounts) {
    val text = if (polledAt != null) {
        stringResource(
            R.string.network_summary_polled, c.total,
            formatSince(polledAt, ZoneId.systemDefault(), LocalDate.now()),
        )
    } else {
        stringResource(R.string.network_summary, c.total, c.wired, c.wifi)
    }
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        color = LocalAppColors.current.onSurfaceVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun roomLabels(): Map<String, String> = NETWORK_ROOMS.map { it.key to stringResource(it.labelRes) }.toMap()

@Composable
private fun NetworkGroupHeader(group: fr.maison.reseau.NetworkGroup) {
    val label = when (group.key) {
        NETWORK_NEW_GROUP -> stringResource(R.string.network_group_new)
        NETWORK_NO_ROOM -> stringResource(R.string.network_group_none)
        else -> knownRoom(group.key)?.let { stringResource(it.labelRes) } ?: group.key
    }
    Text(
        stringResource(R.string.network_group_count, label, group.devices.size),
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
        color = LocalAppColors.current.onSurfaceVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun NetworkRow(device: NetworkDevice, onClick: () -> Unit) {
    // NetworkData only passes online devices (VAO-69); the offline branches stay defensive.
    val colors = LocalAppColors.current
    val subtitle = networkSubtitle(device, stringResource(effectiveLinkLabelRes(device)))
    ListRow(
        networkDisplayName(device, stringResource(R.string.network_unknown)),
        height = 56.dp,
        subtitleStyled = subtitle,
        leading = { IconBadge(networkIcon(device.icon), size = 36.dp) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Decorative state dot: the row text already says online / new for TalkBack.
                Icon(AppIcons.Dot, null, Modifier.size(14.dp),
                    tint = if (device.online) colors.okBar else colors.error)
                if (device.isNew) StatusChip(StatusLevel.Unknown, stringResource(R.string.network_new_pill), compact = true)
                Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
        },
        onClick = onClick,
    )
}

/** VAO-90: right pane of the two-pane layout while no device is selected. */
@Composable
private fun PickDevicePane(count: Int) {
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(AppIcons.List, null, Modifier.size(48.dp), tint = colors.onSurfaceVariant)
            Text(
                stringResource(R.string.network_pick_device),
                color = colors.onSurface,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.network_devices_count, count),
                color = colors.onSurfaceVariant,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// VAO-90 (R5): the grouped list at font scale 1.3, light and dark, documentation addresses only.
@Preview(showBackground = true, fontScale = 1.3f, widthDp = 420, heightDp = 700)
@Composable
private fun NetworkGroupedListPreview() {
    fun device(name: String, ip: String?, room: String?, icon: String?, link: String = "wifi", new: Boolean = false) =
        NetworkDevice(key = name, name = name, link = link, online = true, ip = ip, mac = "AA:BB:CC:DD:EE:0" + name.length,
            icon = icon, room = room, isNew = new)
    val response = NetworkResponse(
        available = true,
        polledAt = "2026-12-17T18:42:00+00:00",
        devices = listOf(
            device("Tapo-Cam-jardin", "192.0.2.42", "jardin", "camera"),
            device("Imprimante", "192.0.2.31", "bureau", "printer", link = "wired"),
            device("Enceinte Salon", "192.0.2.12", "salon", "speaker"),
            device("Nouveau détecteur", null, null, null, new = true),
            device("Passerelle", "192.0.2.1", null, "router", link = "wired"),
        ),
    )
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) {
            Column(Modifier.background(LocalAppColors.current.background)) {
                NetworkData(response, NetworkFilter.All, {}, "", {}, {}, {})
            }
        }
    }
}
