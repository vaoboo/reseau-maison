package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.NETWORK_ROOMS
import fr.maison.reseau.NetworkDevice
import fr.maison.reseau.NetworkEditViewModel
import fr.maison.reseau.NetworkProfile
import fr.maison.reseau.NetworkSaveError
import fr.maison.reseau.R
import fr.maison.reseau.changedFrom
import fr.maison.reseau.knownRoom
import fr.maison.reseau.linkLabelRes
import fr.maison.reseau.networkDisplayName

private const val NAME_MAX = 40

/**
 * VAO-90 : feuille unique des quatre personnalisations (icône, nom, pièce, type de connexion).
 * En échec d'envoi, les saisies restent dans le brouillon et « Réessayer » rejoue le même envoi.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NetworkEditSheet(
    device: NetworkDevice,
    vm: NetworkEditViewModel,
    onDismiss: () -> Unit,
    onSaved: (NetworkProfile) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = LocalAppColors.current
    val ui by vm.state.collectAsStateWithLifecycle()
    val layout = LocalAppLayout.current
    val draft = ui.draft
    LaunchedEffect(ui.saved) { ui.saved?.let(onSaved) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = SHEET_MAX_WIDTH)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(R.string.network_edit_title),
                fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, color = c.onSurface,
            )
            // Aperçu : icône choisie et nom qui sera affiché.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                IconBadge(networkIcon(draft.icon))
                Column(Modifier.weight(1f)) {
                    Text(
                        networkDisplayName(device.copy(customName = draft.name.trim().takeIf { it.isNotEmpty() }),
                            stringResource(R.string.network_unknown)),
                        fontSize = 16.sp, lineHeight = 24.sp, color = c.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        device.name,
                        fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            SectionTitle(stringResource(R.string.network_edit_icon))
            val columns = if (layout == AppLayout.Expanded) 6 else 4
            NETWORK_ICONS.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { choice ->
                        IconChoice(choice, selected = draft.icon == choice.key) {
                            vm.update(draft.copy(icon = choice.key))
                        }
                    }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(
                stringResource(R.string.network_edit_icon_selected, stringResource(networkIconLabel(draft.icon))),
                fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant,
            )

            OutlinedTextField(
                value = draft.name,
                onValueChange = { vm.update(draft.copy(name = it.take(NAME_MAX))) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.network_edit_name)) },
                supportingText = { Text(stringResource(R.string.network_edit_name_hint, device.name)) },
                trailingIcon = if (draft.name.isNotEmpty()) {
                    {
                        IconButton(onClick = { vm.update(draft.copy(name = "")) }) {
                            Icon(AppIcons.Close, stringResource(R.string.network_edit_name_clear))
                        }
                    }
                } else null,
                singleLine = true,
            )

            SectionTitle(stringResource(R.string.network_edit_room))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val noRoom = draft.room == null || knownRoom(draft.room) == null
                FilterChip(stringResource(R.string.network_room_none), noRoom, onClick = { vm.update(draft.copy(room = null)) })
                NETWORK_ROOMS.forEach { room ->
                    FilterChip(stringResource(room.labelRes), draft.room == room.key, onClick = {
                        vm.update(draft.copy(room = room.key))
                    })
                }
            }

            SectionTitle(stringResource(R.string.network_edit_link))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(stringResource(R.string.network_edit_link_auto), draft.link == null, onClick = {
                    vm.update(draft.copy(link = null))
                })
                listOf("wired" to R.string.network_link_wired, "wifi" to R.string.network_link_wifi,
                    "other" to R.string.network_link_other).forEach { (value, label) ->
                    FilterChip(stringResource(label), draft.link == value, onClick = {
                        vm.update(draft.copy(link = value))
                    })
                }
            }
            Text(
                stringResource(R.string.network_edit_link_help, stringResource(linkLabelRes(device.link))),
                fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant,
            )

            ui.error?.let { error ->
                val message = when (error) {
                    NetworkSaveError.Unreachable -> stringResource(R.string.network_edit_error_unreachable)
                    NetworkSaveError.Unauthorized -> stringResource(R.string.network_edit_error_unauthorized)
                    NetworkSaveError.NotFound -> stringResource(R.string.network_edit_error_not_found)
                }
                AppCard {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Text(message, fontSize = 14.sp, lineHeight = 20.sp, color = c.error)
                        TextButton(onClick = if (error == NetworkSaveError.Unauthorized) onOpenSettings else ({ vm.save(); Unit })) {
                            Text(stringResource(
                                if (error == NetworkSaveError.Unauthorized) R.string.stats_unauthorized_settings
                                else R.string.network_edit_retry,
                            ))
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.network_edit_cancel)) }
                Button(
                    onClick = { vm.save() },
                    enabled = !ui.saving && draft.changedFrom(device),
                ) {
                    Text(stringResource(if (ui.saving) R.string.network_edit_saving else R.string.network_edit_save))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
        color = LocalAppColors.current.onSurfaceVariant)
}

/** VAO-90 : une cellule de la grille d'icônes, bouton radio de 56 dp. */
@Composable
private fun IconChoice(choice: NetworkIconChoice, selected: Boolean, onClick: () -> Unit) {
    val c = LocalAppColors.current
    Box(
        Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) c.primaryContainer else c.neutralChip)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(choice.icon, null, Modifier.size(24.dp), tint = if (selected) c.onPrimaryContainer else c.onSurfaceVariant)
    }
}
