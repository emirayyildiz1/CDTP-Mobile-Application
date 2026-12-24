package com.cdtp_project.first.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** İskelet aşamasında, içeriği henüz yazılmamış ekranın ne göstereceğini söyleyen sakin satır. */
@Composable
fun PlaceholderNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Ekranın tek birincil eylemi. Vurgu rengi yalnız burada kullanılır. */
@Composable
fun PrimaryAction(text: String, onClick: () -> Unit, enabled: Boolean = true, spoken: String = text) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { contentDescription = spoken },
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
