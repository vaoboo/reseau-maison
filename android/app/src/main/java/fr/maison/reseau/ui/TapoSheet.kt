package fr.maison.reseau.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.R

/** "Appareils Tapo" bottom sheet: offline devices first ("Indisponible"), then how many others answer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TapoSheet(tapo: ComponentStatus, names: Map<String, String>, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    val online = tapo.metrics["online"]?.toInt() ?: 0
    val total = tapo.metrics["total"]?.toInt() ?: 0
    val model = tapoSheet(tapo.offline, online, total, names, bannerStrings())
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = SHEET_MAX_WIDTH,
        containerColor = c.surface,
        contentColor = c.onSurface,
    ) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.component_tapo),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                style = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, color = c.onSurface),
            )
            if (!model.detailKnown) {
                ListRow(
                    stringResource(R.string.tapo_sheet_no_detail),
                    horizontalPadding = 24.dp,
                    subtitle = stringResource(R.string.detail_tapo, online, total),
                    leading = { IconBadge(AppIcons.Wifi, tint = c.onSurfaceVariant, background = c.neutralChip) },
                )
                return@Column
            }
            model.offline.forEach { name ->
                ListRow(
                    name,
                    horizontalPadding = 24.dp,
                    subtitle = stringResource(R.string.entity_unavailable),
                    subtitleColor = c.onErrorContainer,
                    leading = { IconBadge(AppIcons.Warning, tint = c.onErrorContainer, background = c.errorContainer) },
                )
            }
            ListRow(
                model.othersLine,
                horizontalPadding = 24.dp,
                leading = { IconBadge(AppIcons.Check, tint = c.onOkContainer, background = c.okContainer) },
            )
        }
    }
}
