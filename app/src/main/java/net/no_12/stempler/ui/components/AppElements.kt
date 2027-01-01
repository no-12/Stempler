package net.no_12.stempler.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import net.no_12.stempler.R
import net.no_12.stempler.data.model.Transport
import net.no_12.stempler.domain.PeriodUnit
import net.no_12.stempler.ui.asString
import net.no_12.stempler.ui.label

/** Shows that tapping opens something. */
@Composable
fun OpenIcon() = Icon(
    Icons.AutoMirrored.Filled.KeyboardArrowRight,
    contentDescription = null,
    tint = MaterialTheme.colorScheme.onSurfaceVariant
)

/**
 * @param selection while entries are being marked, [onClick] is not called
 * @param showOpenIcon for cards that are not obviously tappable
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
    showOpenIcon: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val containerColor = if (selection?.isSelected == true) MaterialTheme.colorScheme.primaryContainer else color
    val colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = MaterialTheme.colorScheme.onSurface)
    val body: @Composable ColumnScope.() -> Unit = {
        CardContent(showOpenIcon && selection?.isActive != true, if (isCompact) 12.dp else 16.dp, spacing) {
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
    val cardModifier = if (selection == null) modifier else modifier.clip(shape).selectableCard(
        selection, stringResource(R.string.edit), stringResource(R.string.select), onClick
    )
    if (onClick == null || selection != null) Card(cardModifier.fillMaxWidth(), shape, colors, content = body)
    else Card(onClick, modifier.fillMaxWidth(), shape = shape, colors = colors, content = body)
}

@Composable
private fun CardContent(showOpenIcon: Boolean, padding: Dp, spacing: Dp, content: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(padding), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
        if (showOpenIcon) OpenIcon()
    }
}

private val PeriodUnit.previousLabel: Int
    get() = when (this) {
        PeriodUnit.WEEK -> R.string.previous_week
        PeriodUnit.MONTH -> R.string.previous_month
        PeriodUnit.YEAR -> R.string.previous_year
        PeriodUnit.EMPLOYMENT -> R.string.previous_employer
    }

private val PeriodUnit.nextLabel: Int
    get() = when (this) {
        PeriodUnit.WEEK -> R.string.next_week
        PeriodUnit.MONTH -> R.string.next_month
        PeriodUnit.YEAR -> R.string.next_year
        PeriodUnit.EMPLOYMENT -> R.string.next_employer
    }

/**
 * @param onMove receives -1 or 1
 * @param jump lets the user pick a year and month by tapping the title
 */
@Composable
fun PeriodSwitcher(
    label: String,
    unit: PeriodUnit,
    onMove: (Int) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onToday: (() -> Unit)? = null,
    isTodayEnabled: Boolean = true,
    jump: PeriodJump? = null,
    canMove: (Int) -> Boolean = { true }
) {
    var isPicking by rememberSaveable { mutableStateOf(false) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMove(-1) }, enabled = canMove(-1), modifier = Modifier.size(40.dp).testTag("${testTag}_previous")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(unit.previousLabel))
        }
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .then(
                        if (jump == null) Modifier.semantics(mergeDescendants = true) {}
                        else Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = stringResource(R.string.choose_period), role = Role.Button) { isPicking = true }
                            .heightIn(min = 32.dp)
                            .padding(horizontal = 8.dp)
                    )
                    .testTag("${testTag}_title")
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (jump != null) Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
            subtitle?.let { HintText(it, textAlign = TextAlign.Center) }
            if (onToday != null) {
                // The tappable area is still larger
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    TextButton(
                        onClick = onToday,
                        enabled = isTodayEnabled,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.heightIn(min = 28.dp).testTag("${testTag}_today")
                    ) { Text(stringResource(R.string.today)) }
                }
            }
        }
        IconButton(onClick = { onMove(1) }, enabled = canMove(1), modifier = Modifier.size(40.dp).testTag("${testTag}_next")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(unit.nextLabel))
        }
    }
    if (isPicking && jump != null) PeriodPickerDialog(unit, jump, onDismiss = { isPicking = false })
}

/** Buttons in one row, or chips that wrap if the labels would not fit. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    optionTestTag: (T) -> String,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth / LocalDensity.current.fontScale / options.size >= MIN_CHOICE_WIDTH) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, (option, label) ->
                    SegmentedButton(
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        icon = {}, // leaves the room to the label
                        modifier = Modifier.testTag(optionTestTag(option))
                    ) { Text(label, fontWeight = if (option == selected) FontWeight.Bold else null, maxLines = 1) }
                }
            }
        } else {
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (option, label) ->
                    FilterChip(
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        label = { Text(label) },
                        modifier = Modifier.testTag(optionTestTag(option))
                    )
                }
            }
        }
    }
}

private val MIN_CHOICE_WIDTH = 78.dp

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
                label = { Text(transport.label.asString()) },
                modifier = Modifier.testTag("${tagPrefix}_transport_${transport.name}")
            )
        }
    }
}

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

@Composable
fun InfoToggle(subject: String, isShown: Boolean, onToggle: () -> Unit, testTag: String) =
    IconButton(onClick = onToggle, modifier = Modifier.size(40.dp).testTag(testTag)) {
        Icon(
            if (isShown) Icons.Filled.Info else Icons.Outlined.Info,
            contentDescription = if (isShown) stringResource(R.string.hide_subject, subject) else stringResource(R.string.show_subject, subject)
        )
    }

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
            .toggleable(isChecked, isEnabled, Role.Switch, onValueChange = onChange)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            hint?.let { HintText(it) }
        }
        Switch(checked = isChecked, onCheckedChange = null, enabled = isEnabled)
    }
}
