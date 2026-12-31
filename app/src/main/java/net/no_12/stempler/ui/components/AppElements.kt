package net.no_12.stempler.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.domain.PeriodUnit

// Elements used on several screens, so that they look and behave the same everywhere. For dialogs see AppDialog.kt.

/**
 * Card with an optional title line.
 *
 * @param actions shown at the end of the title line
 * @param isCompact for entries of a list and dense content
 * @param selection for entries that can be marked. While entries are being marked, [onClick] is not called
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
    selection: CardSelection? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val containerColor = if (selection?.isSelected == true) MaterialTheme.colorScheme.primaryContainer else color
    val colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = MaterialTheme.colorScheme.onSurface)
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
    val cardModifier = if (selection == null) modifier else modifier.clip(shape).selectableCard(selection, onClick)
    if (onClick == null || selection != null) Card(cardModifier.fillMaxWidth(), shape, colors, content = body)
    else Card(onClick, modifier.fillMaxWidth(), shape = shape, colors = colors, content = body)
}

/**
 * Arrows to the previous and next month or year.
 *
 * @param onMove receives -1 or 1
 * @param fill whether to use the whole width
 * @param onToday leads back to the current period; without it there is no button for that
 */
@Composable
fun PeriodSwitcher(
    label: String,
    unit: PeriodUnit,
    onMove: (Int) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    fill: Boolean = true,
    onToday: (() -> Unit)? = null,
    isTodayEnabled: Boolean = true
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
            if (onToday != null) {
                // Flat to save height, the area that can be tapped is still larger
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    TextButton(
                        onClick = onToday,
                        enabled = isTodayEnabled,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.heightIn(min = 28.dp).testTag("${testTag}_today")
                    ) { Text("Heute") }
                }
            }
        }
        IconButton(onClick = { onMove(1) }, modifier = Modifier.size(40.dp).testTag("${testTag}_next")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = unit.next)
        }
    }
}

/**
 * Key figure with an explanation below it.
 *
 * @param trailing shown at the end of the first line, for example to tell that the card can be tapped
 */
@Composable
fun KpiCard(
    label: String,
    icon: ImageVector,
    value: String,
    hints: List<String>,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    color: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    AppCard(modifier = modifier, color = color, spacing = 6.dp, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            trailing()
        }
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = valueColor)
        if (hints.isNotEmpty()) Column { hints.forEach { HintText(it) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransportChips(selected: Transport?, onSelect: (Transport) -> Unit, tagPrefix: String) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Transport.entries.forEach { transport ->
            FilterChip(
                selected = selected == transport,
                onClick = { onSelect(transport) },
                label = { Text(transport.label) },
                modifier = Modifier.testTag("${tagPrefix}_transport_${transport.name}")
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

/** The whole line can be tapped. */
@Composable
fun SwitchRow(
    title: String,
    isChecked: Boolean,
    onChange: (Boolean) -> Unit,
    testTag: String,
    hint: String? = null,
    isEnabled: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
            .toggleable(isChecked, isEnabled, Role.Switch, onChange)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            hint?.let { HintText(it) }
        }
        Switch(checked = isChecked, onCheckedChange = null, enabled = isEnabled)
    }
}
