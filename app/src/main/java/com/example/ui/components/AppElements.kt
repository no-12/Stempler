package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.util.TimeUtils
import com.example.data.model.TransportOptions

// Elements used on several screens, so that they look and behave the same everywhere. For dialogs see AppDialog.kt.

/**
 * Card with an optional title line.
 *
 * @param actions shown at the end of the title line
 * @param isCompact for entries of a list and dense content
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector? = null,
    actions: @Composable RowScope.() -> Unit = {},
    color: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    isCompact: Boolean = false,
    spacing: Dp = if (isCompact) 8.dp else 12.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val colors = CardDefaults.cardColors(containerColor = color, contentColor = MaterialTheme.colorScheme.onSurface)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (isCompact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp).size(20.dp)
                        )
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    actions()
                }
            }
            content()
        }
    }
    if (onClick == null) Card(modifier.fillMaxWidth(), shape, colors, content = body)
    else Card(onClick, modifier.fillMaxWidth(), shape = shape, colors = colors, content = body)
}

enum class PeriodUnit(val previous: String, val next: String) {
    MONTH("Vorheriger Monat", "Nächster Monat"),
    YEAR("Vorheriges Jahr", "Nächstes Jahr")
}

/**
 * Arrows to the previous and next month or year.
 *
 * @param onMove receives -1 or 1
 * @param fill whether to use the whole width
 */
@Composable
fun PeriodSwitcher(
    label: String,
    unit: PeriodUnit,
    onMove: (Int) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    fill: Boolean = true
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMove(-1) }, modifier = Modifier.size(40.dp).testTag("${testTag}_previous")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = unit.previous)
        }
        Column(modifier = Modifier.weight(1f, fill), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("${testTag}_title")
            )
            subtitle?.let { HintText(it, textAlign = TextAlign.Center) }
        }
        IconButton(onClick = { onMove(1) }, modifier = Modifier.size(40.dp).testTag("${testTag}_next")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = unit.next)
        }
    }
}

/** Adds an entry below the title of a list. */
@Composable
fun AddEntryButton(onClick: () -> Unit, testTag: String) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
        modifier = Modifier.height(36.dp).testTag(testTag)
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Eintragen")
    }
}

/** Key figure with an explanation below it. */
@Composable
fun KpiCard(
    label: String,
    icon: ImageVector,
    value: String,
    hints: List<String>,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    color: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
) {
    AppCard(modifier = modifier, color = color, spacing = 6.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = valueColor)
        Column { hints.forEach { HintText(it) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportChips(selected: String?, onSelect: (String) -> Unit, tagPrefix: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TransportOptions.OPTIONS.forEach { transport ->
            FilterChip(
                selected = selected == transport,
                onClick = { onSelect(transport) },
                label = { Text("${TimeUtils.getTransportEmoji(transport)} $transport") },
                modifier = Modifier.testTag("${tagPrefix}_transport_$transport")
            )
        }
    }
}

/** Additional explanation or detail. */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        modifier = modifier
    )
}

@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = modifier)
}
