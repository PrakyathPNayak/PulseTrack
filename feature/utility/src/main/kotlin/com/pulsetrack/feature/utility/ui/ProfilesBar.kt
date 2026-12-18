package com.pulsetrack.feature.utility.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsetrack.core.designsystem.theme.PulseSpacing
import com.pulsetrack.core.designsystem.theme.PulseTheme
import com.pulsetrack.core.model.UtilityProfile
import kotlinx.collections.immutable.ImmutableList

@Composable
fun ProfilesBar(
    profiles: ImmutableList<UtilityProfile>,
    activeProfileId: Long?,
    onSelectProfile: (Long) -> Unit,
    onCreateProfileClick: () -> Unit,
    onRenameProfileClick: (UtilityProfile) -> Unit,
    onDeleteProfileClick: (UtilityProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeProfile = profiles.firstOrNull { it.id == activeProfileId }
    val pulseColors = PulseTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = PulseSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(
                items = profiles,
                key = { it.id },
                contentType = { "profile_chip" },
            ) { profile ->
                val isSelected = profile.id == activeProfileId
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectProfile(profile.id) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = profileIconForKey(profile.iconKey),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = pulseColors.cardSurface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        iconColor = pulseColors.mutedText,
                        selectedContainerColor = pulseColors.utilityViolet.copy(alpha = 0.20f),
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                        selectedLeadingIconColor = pulseColors.utilityViolet,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = pulseColors.cardBorder,
                        selectedBorderColor = pulseColors.utilityViolet,
                        borderWidth = 1.dp,
                        selectedBorderWidth = 1.5.dp,
                    ),
                )
            }

            item(key = "add_profile_chip", contentType = "add_profile") {
                AssistChip(
                    onClick = onCreateProfileClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        Text(
                            text = "New",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = pulseColors.elevatedSurface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        leadingIconContentColor = pulseColors.utilityViolet,
                    ),
                    border = AssistChipDefaults.assistChipBorder(
                        enabled = true,
                        borderColor = pulseColors.cardBorder,
                    ),
                )
            }
        }

        if (activeProfile != null) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Manage ${activeProfile.name} board" },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreHoriz,
                        contentDescription = "Manage board",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename \"${activeProfile.name}\"") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onRenameProfileClick(activeProfile)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("New Board") },
                        leadingIcon = {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            onCreateProfileClick()
                        },
                    )
                    if (profiles.size > 1) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Delete \"${activeProfile.name}\"",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDeleteProfileClick(activeProfile)
                            },
                        )
                    }
                }
            }
        }
    }
}

fun profileIconForKey(iconKey: String): ImageVector = when (iconKey) {
    "fitness_center" -> Icons.Outlined.FitnessCenter
    "bolt" -> Icons.Outlined.Bolt
    "check_circle" -> Icons.Outlined.CheckCircle
    "directions_run" -> Icons.AutoMirrored.Outlined.DirectionsRun
    "timer" -> Icons.Outlined.Timer
    else -> Icons.Outlined.FitnessCenter
}
