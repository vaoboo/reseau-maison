package fr.maison.reseau

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())

private fun formatLastChanged(s: String): String =
    parseInstantOrNull(s)?.let { dateTimeFormat.format(it) } ?: s

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityDetailScreen(entity: Entity, onBack: () -> Unit) {
    val attrs = attributePairs(entity.attributes)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(displayName(entity)) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.main_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            item { Field(stringResource(R.string.entity_name), displayName(entity)) }
            item { Field(stringResource(R.string.entity_id), entity.entityId) }
            item { Field(stringResource(R.string.entity_state), displayState(entity)) }
            item { Field(stringResource(R.string.entity_last_changed), formatLastChanged(entity.lastChanged)) }
            item {
                Text(
                    stringResource(R.string.entity_attributes),
                    Modifier.padding(top = 16.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (attrs.isEmpty()) Text(stringResource(R.string.entity_no_attributes))
            }
            items(attrs, key = { it.first }) { (k, v) -> Field(k, v) }
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
