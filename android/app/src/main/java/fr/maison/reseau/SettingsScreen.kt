package fr.maison.reseau

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(initialUrl: String, initialToken: String, onSave: (url: String, token: String) -> Unit) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    var saved by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(16.dp)) {
        Text(stringResource(R.string.settings_title))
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
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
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
        if (saved) Text(stringResource(R.string.settings_saved), Modifier.padding(top = 8.dp))
    }
}
