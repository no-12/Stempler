package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Transport

private val Transport.icon: ImageVector
    get() = when (this) {
        Transport.CAR -> Icons.Default.DirectionsCar
        Transport.BICYCLE -> Icons.Default.PedalBike
        Transport.PASSENGER -> Icons.Default.People
        Transport.MOTORCYCLE -> Icons.Default.TwoWheeler
        Transport.PUBLIC -> Icons.Default.DirectionsBus
        Transport.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
    }

@Composable
fun TransportSelectionDialog(
    workplaceName: String,
    onDismiss: () -> Unit,
    onSelectTransport: (Transport) -> Unit
) {
    AppDialog(
        title = "Transportmittel wählen",
        onDismiss = onDismiss,
        dismissTestTag = "cancel_transport_btn"
    ) {
        Text(
            text = "Mit welchem Verkehrsmittel bist du heute zum Arbeitsort „$workplaceName“ angereist?",
            style = MaterialTheme.typography.bodyMedium
        )

        Transport.entries.forEach { transport ->
            AppCard(
                modifier = Modifier.testTag("transport_option_${transport.name}"),
                isCompact = true,
                onClick = { onSelectTransport(transport) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = transport.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = transport.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        HintText(transport.description)
                    }
                }
            }
        }
    }
}
