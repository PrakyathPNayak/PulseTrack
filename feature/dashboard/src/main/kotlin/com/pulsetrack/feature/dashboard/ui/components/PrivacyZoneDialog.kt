package com.pulsetrack.feature.dashboard.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.PrivacyZone
import java.util.Locale

@Composable
fun PrivacyZoneDialog(
    initialZone: PrivacyZone?,
    onDismiss: () -> Unit,
    onSave: (
        id: Long,
        label: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Double,
        isEnabled: Boolean,
    ) -> Unit,
) {
    var label by remember(initialZone) { mutableStateOf(initialZone?.label ?: "Home") }
    var latText by remember(initialZone) {
        mutableStateOf(
            initialZone?.let { String.format(Locale.US, "%.6f", it.centerLatitude) } ?: "37.774900",
        )
    }
    var lngText by remember(initialZone) {
        mutableStateOf(
            initialZone?.let { String.format(Locale.US, "%.6f", it.centerLongitude) } ?: "-122.419400",
        )
    }
    var radiusText by remember(initialZone) {
        mutableStateOf(initialZone?.radiusMeters?.toInt()?.toString() ?: "300")
    }
    var enabled by remember(initialZone) { mutableStateOf(initialZone?.isEnabled ?: true) }
    var errorText by remember(initialZone) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PulseTheme.colors.cardSurface,
        title = {
            Text(
                text = if (initialZone == null) "Add Privacy Zone" else "Edit Privacy Zone",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.xs)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; errorText = null },
                    label = { Text("Zone Label (e.g. Home)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
                ) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it; errorText = null },
                        label = { Text("Latitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it; errorText = null },
                        label = { Text("Longitude") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = radiusText,
                    onValueChange = { radiusText = it; errorText = null },
                    label = { Text("Radius (meters, 25–5000)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Trim route start/end on export",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lng = lngText.trim().toDoubleOrNull()
                    val radius = radiusText.trim().toDoubleOrNull()
                    when {
                        label.isBlank() -> errorText = "Enter a zone label."
                        lat == null || lat !in -90.0..90.0 -> errorText = "Latitude must be -90 to 90."
                        lng == null || lng !in -180.0..180.0 -> errorText = "Longitude must be -180 to 180."
                        radius == null || radius !in 25.0..5_000.0 -> errorText = "Radius must be 25–5000 m."
                        else -> onSave(
                            initialZone?.id ?: 0L,
                            label.trim(),
                            lat,
                            lng,
                            radius,
                            enabled,
                        )
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}
