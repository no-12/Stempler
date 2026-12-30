package com.example.ui.components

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
import androidx.compose.ui.unit.dp

@Composable
fun TransportSelectionDialog(
    workplaceName: String,
    onDismiss: () -> Unit,
    onSelectTransport: (String) -> Unit
) {
    // Same order as TransportOptions
    val transportItems = listOf(
        Triple("Auto", Icons.Default.DirectionsCar, "Eigenes Auto / Dienstwagen"),
        Triple("Fahrrad", Icons.Default.PedalBike, "Fahrrad / E-Bike"),
        Triple("Mitfahrt", Icons.Default.People, "Bei anderen mitgefahren"),
        Triple("Motorrad", Icons.Default.TwoWheeler, "Motorrad / Roller"),
        Triple("Öffentliche Verkehrsmittel", Icons.Default.DirectionsBus, "Bahn, Bus, Tram"),
        Triple("Zu Fuß", Icons.AutoMirrored.Filled.DirectionsWalk, "Den ganzen Weg gelaufen")
    )

    AppDialog(
        title = "Transportmittel wählen",
        onDismiss = onDismiss,
        dismissTestTag = "cancel_transport_btn"
    ) {
        Text(
            text = "Mit welchem Verkehrsmittel bist du heute zum Arbeitsort „$workplaceName“ angereist?",
            style = MaterialTheme.typography.bodyMedium
        )

        transportItems.forEach { (name, icon, subtitle) ->
            AppCard(
                modifier = Modifier.testTag("transport_option_$name"),
                isCompact = true,
                onClick = { onSelectTransport(name) }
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
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        HintText(subtitle)
                    }
                }
            }
        }
    }
}
