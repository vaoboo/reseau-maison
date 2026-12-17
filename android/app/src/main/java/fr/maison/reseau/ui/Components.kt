package fr.maison.reseau.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.ThemeMode

enum class StatusLevel { Ok, Error, Unknown }

private fun AppColors.container(level: StatusLevel) = when (level) {
    StatusLevel.Ok -> okContainer
    StatusLevel.Error -> errorContainer
    StatusLevel.Unknown -> neutralChip
}

internal fun AppColors.onContainer(level: StatusLevel) = when (level) {
    StatusLevel.Ok -> onOkContainer
    StatusLevel.Error -> onErrorContainer
    StatusLevel.Unknown -> onSurfaceVariant
}

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, color = color)

/** Card: surface, 1 dp outlineCard border, radius 24. The 16 dp side margin is the caller's. */
@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.clip(shape).background(c.surface, shape).border(1.dp, c.outlineCard, shape),
        content = content,
    )
}

/**
 * One row of a card split into lazy items: surface background, radius 24 on the outer corners ([first] top,
 * [last] bottom) and a 1 dp outlineCard border. The hidden part of the border is drawn outside the clip.
 */
@Composable
fun Modifier.cardSegment(first: Boolean, last: Boolean): Modifier {
    val c = LocalAppColors.current
    val r = 24.dp
    val shape = RoundedCornerShape(topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp,
        bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp)
    return this.clip(shape).background(c.surface).drawBehind {
        val ext = 2.dp.toPx()
        val top = if (first) 0f else -ext
        val bottom = if (last) 0f else ext
        val outline = shape.createOutline(Size(size.width, size.height - top + bottom), layoutDirection, this)
        translate(top = top) { drawOutline(outline, c.outlineCard, style = Stroke(2.dp.toPx())) }
    }
}

/** Status banner (radius 28, icon 44, title 28/36); [content] goes under the text block. */
@Composable
fun StatusBanner(
    level: StatusLevel,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    contentSpacing: Dp = 16.dp,
    liveTitle: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = LocalAppColors.current
    val fg = c.onContainer(level)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.container(level)).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(contentSpacing),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(if (level == StatusLevel.Ok) AppIcons.CheckCircle else AppIcons.Warning, null, Modifier.size(44.dp), tint = fg)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    if (liveTitle) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                    style = text(28, 36, color = fg),
                )
                Text(subtitle, style = text(14, 20, color = fg))
            }
        }
        content()
    }
}

/**
 * State pill: height 32, radius 8; check icon when Ok, warning when Error. [compact] (component rows of the Home
 * screen, V3.2-17) narrows the padding and the icon so the row title keeps its full width on a 390 dp screen.
 */
@Composable
fun StatusChip(level: StatusLevel, text: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = LocalAppColors.current
    val fg = c.onContainer(level)
    val icon = when (level) {
        StatusLevel.Ok -> AppIcons.Check
        StatusLevel.Error -> AppIcons.Warning
        StatusLevel.Unknown -> null
    }
    Row(
        modifier.height(32.dp).clip(RoundedCornerShape(8.dp)).background(c.container(level))
            .padding(start = if (icon != null) (if (compact) 6.dp else 8.dp) else (if (compact) 8.dp else 10.dp), end = if (compact) 8.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(if (compact) 14.dp else 16.dp), tint = fg)
        Text(text, style = text(13, 16, FontWeight.Medium, fg))
    }
}

/**
 * Round icon badge (40 for rows, 36 for outages). [ring] (V3.4, VAO-10): a 2 dp `surface` ring inside the disc, total
 * size unchanged, so that the badge stands out on a `primaryContainer` background (selected entity row); off by default.
 */
@Composable
fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = LocalAppColors.current.primary,
    background: Color = LocalAppColors.current.primaryContainer,
    ring: Boolean = false,
) {
    val ringColor = LocalAppColors.current.surface
    Box(
        modifier.size(size).clip(CircleShape).background(background)
            .let { if (ring) it.border(2.dp, ringColor, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(if (size >= 40.dp) 22.dp else 20.dp), tint = tint)
    }
}

/**
 * List row (68 components, 64 entities, 56 outages): leading slot, title 16/24, subtitle 14/20, trailing slot.
 * With [titleMaxLines] or [subtitleMaxLines] above 1 (V3.2), or an [idLine] (V3.4), [height] becomes a minimum and
 * the row grows. [idLine] (V3.4, VAO-8): an identifier on its own line between the title and the subtitle, one line,
 * cut in the middle if too long (rule R1: never broken inside the word); null by default, other screens unchanged.
 * [titleMiddleEllipsis] (VAO-65): the title itself is cut in the middle on its single line (R1), instead of the
 * default end ellipsis; false by default, other screens unchanged.
 * [titleColor] (V3.4, VAO-10): `onSurface` by default; `onPrimaryContainer` on the selected entity row.
 * [subtitleStyled] (VAO-90): an annotated subtitle (IPv4 in monospace) shown instead of [subtitle], same
 * max lines and ellipsis; null by default, other screens unchanged.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    height: Dp = 68.dp,
    horizontalPadding: Dp = 16.dp,
    subtitle: String? = null,
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 1,
    subtitleColor: Color = LocalAppColors.current.onSurfaceVariant,
    subtitleStyled: androidx.compose.ui.text.AnnotatedString? = null,
    titleMiddleEllipsis: Boolean = false,
    idLine: String? = null,
    titleColor: Color = LocalAppColors.current.onSurface,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val grows = titleMaxLines > 1 || subtitleMaxLines > 1 || idLine != null
    Row(
        modifier.fillMaxWidth().let { if (grows) it.heightIn(min = height) else it.height(height) }
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = horizontalPadding, vertical = if (grows) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = text(16, 24, color = titleColor),
                maxLines = titleMaxLines,
                softWrap = !titleMiddleEllipsis,
                overflow = if (titleMiddleEllipsis) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
            )
            if (idLine != null) {
                Text(idLine, style = text(14, 20, color = subtitleColor), maxLines = 1, softWrap = false, overflow = TextOverflow.MiddleEllipsis)
            }
            if (subtitleStyled != null) {
                Text(subtitleStyled, style = text(14, 20, color = subtitleColor), maxLines = subtitleMaxLines, overflow = TextOverflow.Ellipsis)
            } else if (subtitle != null) {
                Text(subtitle, style = text(14, 20, color = subtitleColor), maxLines = subtitleMaxLines, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

/**
 * Day strip: [days] bars filling the width, full height 24 in okBar, half height 12 in error for the indexes
 * in [down]; the indexes in [unknown] (no measure) are a low 4 dp bar in outline (visible, not by color alone).
 */
@Composable
fun DayStrip(days: Int, down: Set<Int>, modifier: Modifier = Modifier, unknown: Set<Int> = emptySet()) {
    val c = LocalAppColors.current
    val description = dayStripDescription(days, down, unknown)
    Canvas(modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description }) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (days - 1)) / days
        val radius = CornerRadius(2.dp.toPx())
        for (i in 0 until days) {
            val isDown = i in down
            val isUnknown = !isDown && i in unknown
            val h = (if (isDown) 12.dp else if (isUnknown) 4.dp else 24.dp).toPx()
            drawRoundRect(
                color = if (isDown) c.error else if (isUnknown) c.outline else c.okBar,
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = radius,
            )
        }
    }
}

/**
 * Legend of [DayStrip] (V3.2-19): a small bar drawn like the days of the strip (okBar full height, error half
 * height, outline low bar) before each label: disponible, coupure, sans mesure.
 */
@Composable
fun DayStripLegend(modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val items = listOf(
        Triple(c.okBar, 12.dp, fr.maison.reseau.R.string.day_strip_legend_ok),
        Triple(c.error, 6.dp, fr.maison.reseau.R.string.day_strip_legend_down),
        Triple(c.outline, 2.dp, fr.maison.reseau.R.string.day_strip_legend_unknown),
    )
    Row(
        modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items.forEach { (color, barHeight, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(Modifier.width(5.dp).height(12.dp)) {
                    val h = barHeight.toPx()
                    drawRoundRect(color, Offset(0f, size.height - h), Size(size.width, h), CornerRadius(1.dp.toPx()))
                }
                Text(androidx.compose.ui.res.stringResource(label), style = text(11, 16, color = c.onSurfaceVariant))
            }
        }
    }
}

/**
 * Period selector: drawing 40 dp high, radius 20, outline border; the active segment has a check on
 * primaryContainer. VAO-24: the touch target of each segment is 48 dp
 * ([minimumInteractiveComponentSize]), the 40 dp pill stays centered and unchanged.
 */
@Composable
fun SegmentedSelector(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(40.dp).align(Alignment.Center).clip(shape).border(1.dp, c.outline, shape),
        ) {
            options.forEachIndexed { i, _ ->
                val active = i == selected
                if (i > 0) Box(Modifier.fillMaxHeight().width(1.dp).background(c.outline))
                Box(Modifier.weight(1f).fillMaxHeight().background(if (active) c.primaryContainer else Color.Transparent))
            }
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEachIndexed { i, label ->
                val active = i == selected
                if (i > 0) Box(Modifier.width(1.dp))
                Row(
                    Modifier.weight(1f).minimumInteractiveComponentSize()
                        .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(i) }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    if (active) Icon(AppIcons.Check, null, Modifier.size(16.dp), tint = c.onPrimaryContainer)
                    Text(label, style = text(14, 20, FontWeight.Medium, if (active) c.onPrimaryContainer else c.onSurface))
                }
            }
        }
    }
}

/**
 * Filter chip: drawing 40 dp high, radius 10, 14 medium text. Selected: check icon on primaryContainer,
 * no border; otherwise outline border. [leadingIcon] (e.g. a red warning) shows when unselected or next
 * to the check. VAO-24: the touch target is an explicit 48 dp container ([heightIn]), drawing unchanged.
 */
@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingTint: Color = LocalAppColors.current.onSurface,
) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(10.dp)
    val fg = if (selected) c.onPrimaryContainer else c.onSurface
    val icon = if (selected) AppIcons.Check else leadingIcon
    // VAO-24: an explicit 48 dp container (heightIn) is the touch target, not the rounded minimum
    // size; the drawing stays 40 dp, centered.
    Box(
        modifier.heightIn(min = 48.dp).selectable(selected = selected, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(40.dp).clip(shape)
                .let { if (selected) it.background(c.primaryContainer) else it.border(1.dp, c.outline, shape) }
                .padding(start = if (icon != null) 10.dp else 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = if (selected) fg else leadingTint)
            Text(label, style = text(14, 20, FontWeight.Medium, fg))
        }
    }
}

/**
 * Search field shared by Entities and the network inventory (VAO-67): height 56, radius 28,
 * `neutralChip` background, hint on one line (R1, ellipsis at the end). As soon as [query] is not
 * empty, a 48 dp clear button ([clearLabel] for TalkBack) empties the field, closes the keyboard
 * and leaves the field (V3.2-20); scrolling back to the top is the caller's job.
 * VAO-24: the hint is the permanent TalkBack name of the field (kept even when it holds text) and
 * the keyboard search key closes the keyboard and leaves the field.
 */
@Composable
fun SearchField(query: String, hint: String, clearLabel: String, onChange: (String) -> Unit) {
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
            modifier = Modifier.weight(1f).semantics { contentDescription = hint },
            singleLine = true,
            textStyle = text(16, 24, color = c.onSurface),
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.clearFocus() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(hint, style = text(16, 24, color = c.onSurfaceVariant), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onChange(""); keyboard?.hide(); focusManager.clearFocus() }, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.Close, clearLabel, tint = c.onSurfaceVariant)
            }
        }
    }
}

/** Top bar, 64 dp: title 22/28 plus [actions] on the right; with [onBack] a 48 dp back button leads. */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalAppColors.current
    Row(
        modifier.fillMaxWidth().height(64.dp).padding(start = if (onBack != null) 4.dp else 24.dp, end = if (onBack != null) 16.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (onBack != null) {
            IconButton(onBack, Modifier.size(48.dp)) { Icon(AppIcons.Back, "Retour", tint = c.onSurface) }
        }
        Text(title, Modifier.weight(1f), style = text(22, 28, color = c.onSurface), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

/** 48 dp icon button for [TopBar] actions. */
@Composable
fun TopBarAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(48.dp)) { Icon(icon, description, tint = LocalAppColors.current.onSurfaceVariant) }
}

@Composable
private fun PreviewBoth(content: @Composable () -> Unit) {
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) {
            Column(Modifier.background(LocalAppColors.current.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AppCardPreview() = PreviewBoth { AppCard { ListRow("Freebox", subtitle = "42 Mb/s") } }

@Preview(showBackground = true)
@Composable
private fun StatusBannerPreview() = PreviewBoth {
    StatusBanner(StatusLevel.Ok, "Tout est en ligne", "3 composants")
    StatusBanner(StatusLevel.Error, "Indisponible", "depuis 11:04")
}

@Preview(showBackground = true)
@Composable
private fun StatusChipPreview() = PreviewBoth {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusChip(StatusLevel.Ok, "En ligne")
        StatusChip(StatusLevel.Error, "Hors ligne")
        StatusChip(StatusLevel.Unknown, "Inconnu")
    }
}

@Preview(showBackground = true)
@Composable
private fun IconBadgePreview() = PreviewBoth { IconBadge(AppIcons.Wifi) }

// V3.4 (VAO-10): badges with a ring on the selected row background (available, then unavailable).
@Preview(showBackground = true)
@Composable
private fun IconBadgeRingPreview() = PreviewBoth {
    val c = LocalAppColors.current
    Row(Modifier.background(c.primaryContainer).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        IconBadge(AppIcons.Wifi, ring = true)
        IconBadge(AppIcons.Wifi, tint = c.onErrorContainer, background = c.errorContainer, ring = true)
    }
}

@Preview(showBackground = true)
@Composable
private fun ListRowPreview() = PreviewBoth {
    ListRow("Freebox", subtitle = "42 Mb/s", leading = { IconBadge(AppIcons.Wifi) }, trailing = { StatusChip(StatusLevel.Ok, "En ligne") })
}

// V3.4 (VAO-8, R5): entity rows at font scale 1.3 in the 380 dp of the V3.3 list: the duration stays whole on two
// lines at most, the identifier of a homonym keeps its own line, cut in the middle.
@Preview(showBackground = true, fontScale = 1.3f, widthDp = 380)
@Composable
private fun ListRowLargeFontPreview() = PreviewBoth {
    AppCard {
        ListRow(
            "IpCam_Cuisine_C211", height = 64.dp, subtitle = "Indisponible depuis 5 h 37", subtitleMaxLines = 2,
            subtitleColor = LocalAppColors.current.onErrorContainer,
            leading = { IconBadge(AppIcons.Wifi) }, trailing = { Text("0,0 %", style = text(14, 20, color = LocalAppColors.current.onSurface)) },
        )
        ListRow(
            "IpCam_Garage", height = 64.dp, idLine = "ipcam_garage_c211_pan_left", subtitle = "Indisponible depuis 5 h 37",
            subtitleMaxLines = 2, subtitleColor = LocalAppColors.current.onErrorContainer,
            leading = { IconBadge(AppIcons.Wifi) }, trailing = { Text("0,0 %", style = text(14, 20, color = LocalAppColors.current.onSurface)) },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DayStripPreview() = PreviewBoth { DayStrip(60, setOf(10, 11, 40)) }

// VAO-67 (R5): the shared search field at font scale 1.3, empty (hint on one line) and filled (48 dp clear button).
@Preview(showBackground = true, fontScale = 1.3f, widthDp = 380)
@Composable
private fun SearchFieldLargeFontPreview() = PreviewBoth {
    SearchField("", "Rechercher parmi 41 appareils", "Effacer la recherche") {}
    SearchField("sonos", "Rechercher parmi 41 appareils", "Effacer la recherche") {}
}

@Preview(showBackground = true)
@Composable
private fun TopBarPreview() = PreviewBoth {
    TopBar("CAIA") { TopBarAction(AppIcons.Refresh, "Actualiser") {}; TopBarAction(AppIcons.MoreVert, "Plus d'options") {} }
    TopBar("Prise du bureau", onBack = {})
}
