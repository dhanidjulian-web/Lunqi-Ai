package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.CharacterMemoryMode

/**
 * Mutually exclusive character memory mode selector:
 * - Enabling Centralized automatically disables Individual.
 * - Enabling Individual automatically disables Centralized.
 */
@Composable
fun CharacterMemorySettingsCard(
    memoryMode: CharacterMemoryMode,
    onSelectMemoryMode: (CharacterMemoryMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isCentralized = memoryMode == CharacterMemoryMode.CENTRALIZED
    val isIndividual = memoryMode == CharacterMemoryMode.INDIVIDUAL

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("memory_mode_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengaturan Memori Karakter",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Pilih satu mode: jika salah satu aktif, mode lainnya otomatis nonaktif.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = memoryMode.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("memory_mode_active_badge")
                    )
                }
            }

            MemoryModeSwitchRow(
                icon = Icons.Filled.Hub,
                title = "Memori Terpusat (Centralized)",
                subtitle = "Semua karakter berbagi konteks & ringkasan obrolan lintas persona.",
                checked = isCentralized,
                rowTestTag = "centralized_memory_row",
                switchTestTag = "centralized_memory_switch",
                onCheckedChange = { enabled ->
                    onSelectMemoryMode(
                        if (enabled) CharacterMemoryMode.CENTRALIZED else CharacterMemoryMode.INDIVIDUAL
                    )
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            MemoryModeSwitchRow(
                icon = Icons.Filled.Person,
                title = "Memori Individual Karakter",
                subtitle = "Memori terpisah per karakter; tidak tercampur dengan karakter lain.",
                checked = isIndividual,
                rowTestTag = "individual_memory_row",
                switchTestTag = "individual_memory_switch",
                onCheckedChange = { enabled ->
                    onSelectMemoryMode(
                        if (enabled) CharacterMemoryMode.INDIVIDUAL else CharacterMemoryMode.CENTRALIZED
                    )
                }
            )
        }
    }
}

@Composable
private fun MemoryModeSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    rowTestTag: String,
    switchTestTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(rowTestTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (checked) "Aktif · $subtitle" else "Nonaktif · $subtitle",
                style = MaterialTheme.typography.bodySmall,
                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}
