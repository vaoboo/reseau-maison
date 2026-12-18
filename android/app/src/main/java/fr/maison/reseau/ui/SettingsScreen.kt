package fr.maison.reseau.ui

import android.content.Context
import androidx.compose.foundation.background
import fr.maison.reseau.testConnection
import fr.maison.reseau.ConnectionTestResult
import fr.maison.reseau.AgentApi
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.OutlinedButton
import fr.maison.reseau.FreeboxOffer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.R
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.isValidAgentUrl
import fr.maison.reseau.settingsChanged

@Composable
private fun offerName(o: FreeboxOffer): String = stringResource(
    when (o) {
        FreeboxOffer.None -> R.string.offer_none
        FreeboxOffer.Ultra -> R.string.offer_ultra
        FreeboxOffer.UltraEssentiel -> R.string.offer_ultra_essentiel
        FreeboxOffer.Pop -> R.string.offer_pop
        FreeboxOffer.PopS -> R.string.offer_pop_s
        FreeboxOffer.RevolutionLight -> R.string.offer_revolution_light
    },
)

/** Version name from the installed package (not hardcoded); empty when unreadable. */
private fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

/** Section heading; [mention] (VAO-21) is a second, smaller line under the title (e.g. unsaved changes). */
@Composable
private fun SectionTitle(text: String, mention: String? = null) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp)) {
        Text(
            text,
            style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = LocalAppColors.current.onSurfaceVariant),
        )
        if (mention != null) Text(
            mention,
            style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = LocalAppColors.current.onSurfaceVariant),
        )
    }
}

/**
 * Settings: Apparence (theme, applied at once), Connexion à l'agent (URL + token) and À propos.
 * [onBack] is null on first launch (nothing to go back to): no arrow is shown.
 */
@Composable
fun SettingsScreen(
    initialUrl: String,
    initialToken: String,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    offer: FreeboxOffer,
    onOfferChange: (FreeboxOffer) -> Unit,
    onBack: (() -> Unit)?,
    onSave: (url: String, token: String) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    // Values last saved from this screen: the "unsaved changes" mention compares the draft to them (VAO-21).
    var savedUrl by remember { mutableStateOf(initialUrl) }
    var savedToken by remember { mutableStateOf(initialToken) }
    // Token hidden by default and re-hidden each time the screen opens (VAO-21).
    var tokenVisible by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    // "Tester la connexion": one read-only GET /status with the typed values; nothing is saved.
    var testResult by remember { mutableStateOf<ConnectionTestResult?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val urlResult = testResult?.takeIf { it == ConnectionTestResult.Unreachable || it == ConnectionTestResult.BadResponse }
    val tokenResult = testResult?.takeIf { it == ConnectionTestResult.Ok || it == ConnectionTestResult.Unauthorized }
    val c = LocalAppColors.current
    val changed = settingsChanged(url, token, savedUrl, savedToken)
    val themeNames = listOf(
        stringResource(R.string.theme_system),
        stringResource(R.string.theme_light),
        stringResource(R.string.theme_dark),
    )

    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        TopBar(stringResource(R.string.settings_title), onBack = onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionTitle(stringResource(R.string.settings_appearance))
            AppCard(Modifier.padding(horizontal = 16.dp)) {
                ListRow(
                    stringResource(R.string.settings_theme),
                    subtitle = themeNames[themeMode.ordinal],
                    leading = { IconBadge(AppIcons.Moon) },
                )
                SegmentedSelector(
                    themeNames,
                    themeMode.ordinal,
                    { onThemeChange(ThemeMode.entries[it]) },
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }

            SectionTitle(stringResource(R.string.settings_box))
            // V3.2-22 (G13): one compact row with the box icon; the six offers are in a bottom sheet.
            var offerSheet by remember { mutableStateOf(false) }
            AppCard(Modifier.padding(horizontal = 16.dp)) {
                ListRow(
                    stringResource(R.string.settings_offer),
                    subtitle = offerName(offer),
                    leading = { IconBadge(AppIcons.Server) },
                    trailing = { Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = c.onSurfaceVariant) },
                    onClick = { offerSheet = true },
                )
            }
            if (offerSheet) OfferSheet(offer, onSelect = { onOfferChange(it); offerSheet = false }, onDismiss = { offerSheet = false })

            SectionTitle(
                stringResource(R.string.settings_connection),
                mention = if (changed) stringResource(R.string.settings_unsaved) else null,
            )
            AppCard(Modifier.padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; saved = false; invalid = false; testResult = null },
                        isError = invalid || urlResult != null,
                        supportingText = when {
                            invalid -> {
                                { Text(stringResource(R.string.settings_url_invalid)) }
                            }
                            urlResult != null -> {
                                { Text(urlResult.message) }
                            }
                            else -> null
                        },
                        label = { Text(stringResource(R.string.settings_url_label)) },
                        placeholder = { Text(stringResource(R.string.settings_url_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it; saved = false; testResult = null },
                        isError = tokenResult == ConnectionTestResult.Unauthorized,
                        supportingText = tokenResult?.let { r -> { Text(r.message) } },
                        label = { Text(stringResource(R.string.settings_token_label)) },
                        singleLine = true,
                        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { tokenVisible = !tokenVisible }, modifier = Modifier.size(48.dp)) {
                                Icon(
                                    if (tokenVisible) AppIcons.EyeOff else AppIcons.Eye,
                                    contentDescription = stringResource(
                                        if (tokenVisible) R.string.settings_token_hide else R.string.settings_token_show,
                                    ),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    OutlinedButton(
                        onClick = {
                            testResult = null
                            if (!isValidAgentUrl(url)) {
                                invalid = true
                            } else {
                                invalid = false
                                testing = true
                                scope.launch {
                                    testResult = testConnection(AgentApi(url.trim(), token.trim()))
                                    testing = false
                                }
                            }
                        },
                        enabled = !testing,
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        Text(stringResource(if (testing) R.string.settings_testing else R.string.settings_test))
                    }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                if (isValidAgentUrl(url)) {
                                    invalid = false
                                    onSave(url.trim(), token.trim())
                                    savedUrl = url
                                    savedToken = token
                                    saved = true
                                } else {
                                    invalid = true
                                    saved = false
                                }
                            },
                        ) { Text(stringResource(R.string.settings_save)) }
                        // VAO-21: the confirmation sits next to the button, so it stays visible with the keyboard open.
                        if (saved) Text(
                            stringResource(R.string.settings_saved),
                            Modifier.padding(start = 12.dp),
                            style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant),
                        )
                    }
                }
            }

            // VAO-92 : carte Notifications (canal applicatif, seuil 5/15/60, pause 1 h / demain 8 h fixe).
            val notifCtx = LocalContext.current
            val notifStore = remember(notifCtx) { fr.maison.reseau.NotificationPrefsStore(notifCtx) }
            var notifState by remember { mutableStateOf(notifStore.load()) }
            fun saveNotif(s: fr.maison.reseau.NotificationPrefsState) { notifState = s; notifStore.save(s) }
            // VAO-124 : l'interrupteur général reflète la permission réelle, pas le souhait.
            val permRequired = android.os.Build.VERSION.SDK_INT >= 33
            fun hasNotifPermission(): Boolean = !permRequired ||
                notifCtx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
            var permissionRefused by remember { mutableStateOf(false) }
            val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
                val decision = fr.maison.reseau.masterSwitchDecision(
                    wanted = true, permissionGranted = granted, permissionRequired = permRequired)
                permissionRefused = decision.showPermissionRefused
                saveNotif(notifState.copy(master = decision.master))
            }
            // Reprise d'écran (retour des Réglages Android inclus) : permission réelle prime.
            val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
            androidx.compose.runtime.DisposableEffect(lifecycleOwner, notifState.master) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        val effective = fr.maison.reseau.effectiveMasterOnResume(
                            savedMaster = notifState.master,
                            permissionGranted = hasNotifPermission(),
                            permissionRequired = permRequired)
                        if (effective != notifState.master) saveNotif(notifState.copy(master = effective))
                        if (!hasNotifPermission()) {
                            if (notifState.master) permissionRefused = true
                        } else {
                            permissionRefused = false
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            SectionTitle(stringResource(R.string.settings_title) + " · " + stringResource(R.string.notif_section))
            AppCard(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    NotifSwitchRow(stringResource(R.string.notif_master), AppIcons.Bell, notifState.master) { on ->
                        if (!on) {
                            permissionRefused = false
                            saveNotif(notifState.copy(master = false))
                        } else if (permRequired && !hasNotifPermission()) {
                            // VAO-124 : ne rien sauvegarder avant le retour du dialogue ;
                            // le callback applique refus => éteint + explication.
                            permLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            permissionRefused = false
                            saveNotif(notifState.copy(master = true))
                        }
                    }
                    if (permissionRefused) {
                        Text(stringResource(R.string.notif_permission_refused),
                            Modifier.padding(top = 8.dp),
                            style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant))
                    }
                    NotifSwitchRow(stringResource(R.string.notif_component), AppIcons.Warning, notifState.component) {
                        saveNotif(notifState.copy(component = it))
                    }
                    NotifSwitchRow(stringResource(R.string.notif_entity), AppIcons.List, notifState.entity) {
                        saveNotif(notifState.copy(entity = it))
                    }
                    NotifSwitchRow(stringResource(R.string.notif_network), AppIcons.Router, notifState.network) {
                        saveNotif(notifState.copy(network = it))
                    }
                    Text(stringResource(R.string.notif_threshold), Modifier.padding(top = 12.dp),
                        style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurface))
                    SegmentedSelector(
                        fr.maison.reseau.NOTIFICATION_THRESHOLDS.map { stringResource(R.string.notif_threshold_value, it) },
                        fr.maison.reseau.NOTIFICATION_THRESHOLDS.indexOf(notifState.thresholdMinutes).coerceAtLeast(1),
                        { saveNotif(notifState.copy(thresholdMinutes = fr.maison.reseau.NOTIFICATION_THRESHOLDS[it])) },
                        Modifier.padding(top = 8.dp),
                    )
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            saveNotif(notifState.copy(pausedUntilEpochMs = fr.maison.reseau.pausedUntil(
                                fr.maison.reseau.NotificationPause.OneHour, java.time.Instant.now(), java.time.ZoneId.systemDefault())))
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.notif_pause_1h)) }
                        OutlinedButton(onClick = {
                            saveNotif(notifState.copy(pausedUntilEpochMs = fr.maison.reseau.pausedUntil(
                                fr.maison.reseau.NotificationPause.UntilTomorrow8, java.time.Instant.now(), java.time.ZoneId.systemDefault())))
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.notif_pause_tomorrow8)) }
                    }
                    if (notifState.pausedUntilEpochMs > System.currentTimeMillis()) {
                        Text(stringResource(R.string.notif_paused_until,
                            formatSince(java.time.Instant.ofEpochMilli(notifState.pausedUntilEpochMs).toString(), java.time.ZoneId.systemDefault(), java.time.LocalDate.now())),
                            Modifier.padding(top = 8.dp),
                            style = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant))
                    }
                }
            }

            SectionTitle(stringResource(R.string.settings_about))
            val version = appVersion(LocalContext.current)
            AppCard(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
                ListRow(stringResource(R.string.settings_version), height = 56.dp, trailing = {
                    Text(version, style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant))
                })
            }
        }
    }
}

/** Choice of the Freebox offer (V3.2-22): one radio row of 48 dp per offer, the check on the active one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfferSheet(offer: FreeboxOffer, onSelect: (FreeboxOffer) -> Unit, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = SHEET_MAX_WIDTH,
        containerColor = c.surface,
        contentColor = c.onSurface,
    ) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.settings_offer),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                style = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, color = c.onSurface),
            )
            Column(Modifier.selectableGroup()) {
                FreeboxOffer.entries.forEach { o ->
                    val active = o == offer
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(active, role = Role.RadioButton) { onSelect(o) }
                            .padding(horizontal = 24.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                offerName(o),
                                style = TextStyle(
                                    fontSize = 16.sp, lineHeight = 24.sp, color = c.onSurface,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                ),
                            )
                            if (o != FreeboxOffer.None) Text(
                                stringResource(R.string.offer_max_down, formatLineRate(o.maxDownMbps.toDouble()).orEmpty()),
                                style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant),
                            )
                        }
                        if (active) Icon(AppIcons.Check, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun NotifSwitchRow(label: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalAppColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Text(label, Modifier.weight(1f).padding(start = 12.dp), style = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, color = c.onSurface))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

