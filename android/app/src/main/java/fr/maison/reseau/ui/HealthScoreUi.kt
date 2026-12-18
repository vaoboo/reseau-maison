package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.R

@Composable private fun bandLabel(band: HealthBand): String = stringResource(when(band){
    HealthBand.Bon->R.string.health_band_bon; HealthBand.Correct->R.string.health_band_correct
    HealthBand.Degrade->R.string.health_band_degrade; HealthBand.Critique->R.string.health_band_critique })

/** VAO-94: puce santé ≥48dp dans la bannière ; « — » neutre si score null. Fond Correct dérivé de warning. */
@Composable
fun HealthChip(score: HealthScore?, onClick: () -> Unit) {
    val c = LocalAppColors.current
    val (bg, fg, icon) = when {
        score == null -> Triple(c.neutralChip, c.onSurfaceVariant, AppIcons.Warning)
        score.band == HealthBand.Bon -> Triple(c.okContainer, c.onOkContainer, AppIcons.CheckCircle)
        score.band == HealthBand.Correct -> Triple(c.warning.copy(alpha=0.25f), c.onSurface, AppIcons.CheckCircle)
        score.band == HealthBand.Degrade -> Triple(c.errorContainer, c.onErrorContainer, AppIcons.Warning)
        else -> Triple(c.errorContainer, c.onErrorContainer, AppIcons.Warning)
    }
    val text = if (score==null) stringResource(R.string.health_chip_unknown)
        else stringResource(R.string.health_chip, score.score, bandLabel(score.band))
    val desc = if (score==null) text else stringResource(R.string.health_chip_desc, score.score, bandLabel(score.band))
    Row(Modifier.heightIn(min=48.dp).clip(RoundedCornerShape(10.dp)).background(bg).clickable{onClick()}
        .padding(horizontal=12.dp, vertical=8.dp).semantics{contentDescription=desc},
        verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint=fg)
        Text(text, style=TextStyle(fontSize=14.sp, lineHeight=20.sp, fontWeight=FontWeight.Medium, color=fg))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthScoreSheet(score: HealthScore, boxAvailability30: Double?, onDismiss: () -> Unit) {
    val c = LocalAppColors.current
    ModalBottomSheet(onDismissRequest=onDismiss, sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        sheetMaxWidth=SHEET_MAX_WIDTH, containerColor=c.surface, contentColor=c.onSurface) {
        Column(Modifier.padding(bottom=24.dp)) {
            Text(stringResource(R.string.health_title), Modifier.padding(horizontal=24.dp, vertical=8.dp).semantics{heading()},
                style=TextStyle(fontSize=22.sp, lineHeight=28.sp, color=c.onSurface))
            score.contributions.forEach { contrib ->
                val label = when {
                    contrib.unknown -> stringResource(R.string.health_unknown) + " · " + when(contrib.kind){
                        HealthKind.Entities->stringResource(R.string.health_entities_ok)
                        HealthKind.Box30->stringResource(R.string.health_box_ok)
                        HealthKind.Tapo->stringResource(R.string.health_tapo_ok)
                        HealthKind.Components->stringResource(R.string.health_components_ok) }
                    contrib.kind==HealthKind.Components && contrib.points==0 -> stringResource(R.string.health_components_ok)
                    contrib.kind==HealthKind.Entities && contrib.points==0 -> stringResource(R.string.health_entities_ok)
                    contrib.kind==HealthKind.Tapo && contrib.points==0 -> stringResource(R.string.health_tapo_ok)
                    contrib.kind==HealthKind.Box30 && contrib.points==0 -> stringResource(R.string.health_box_ok)
                    contrib.kind==HealthKind.Components -> stringResource(R.string.health_components, contrib.count?:0)
                    contrib.kind==HealthKind.Entities -> stringResource(R.string.health_entities, contrib.count?:0)
                    contrib.kind==HealthKind.Tapo -> stringResource(R.string.health_tapo, contrib.count?:0)
                    else -> stringResource(R.string.health_box, boxAvailability30?.let{formatPct(it)} ?: "—")
                }
                val pointsText = if (contrib.points==0) stringResource(R.string.health_zero) else stringResource(R.string.health_points, -contrib.points)
                ListRow(label, horizontalPadding=24.dp, subtitle=pointsText,
                    leading={ IconBadge(if(contrib.points==0) AppIcons.Check else AppIcons.Warning,
                        tint=if(contrib.points==0) c.onOkContainer else c.onErrorContainer,
                        background=if(contrib.points==0) c.okContainer else c.errorContainer) })
            }
        }
    }
}
