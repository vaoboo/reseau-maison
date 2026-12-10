package fr.maison.reseau.ui

import android.content.Context
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.R
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.isValidAgentUrl

/** Version name from the installed package (not hardcoded); empty when unreadable. */
private fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
        style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = LocalAppColors.current.onSurfaceVariant),
    )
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
    onBack: (() -> Unit)?,
    onSave: (url: String, token: String) -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    var saved by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    val c = LocalAppColors.current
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

            SectionTitle(stringResource(R.string.settings_connection))
            AppCard(Modifier.padding(horizontal = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; saved = false; invalid = false },
                        isError = invalid,
                        supportingText = if (invalid) {
                            { Text(stringResource(R.string.settings_url_invalid)) }
                        } else null,
                        label = { Text(stringResource(R.string.settings_url_label)) },
                        placeholder = { Text(stringResource(R.string.settings_url_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it; saved = false },
                        label = { Text(stringResource(R.string.settings_token_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    Button(
                        onClick = {
                            if (isValidAgentUrl(url)) {
                                invalid = false
                                onSave(url.trim(), token.trim())
                                saved = true
                            } else {
                                invalid = true
                                saved = false
                            }
                        },
                        modifier = Modifier.padding(top = 16.dp),
                    ) { Text(stringResource(R.string.settings_save)) }
                    if (saved) Text(
                        stringResource(R.string.settings_saved),
                        Modifier.padding(top = 8.dp),
                        style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant),
                    )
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
