package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.WidgetCornerStyle
import com.example.model.WidgetCustomization
import com.example.model.WidgetThemeMode
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.TelemetryMonoStyle
import com.example.widget.SakoWidgetKind
import com.example.widget.SakoWidgetUpdater

@Composable
fun WidgetStudioCard(
    autoConnectEnabled: Boolean,
    appDarkTheme: Boolean,
    customization: WidgetCustomization,
    onSetAutoConnect: (Boolean) -> Unit,
    onUpdateCustomization: ((WidgetCustomization) -> WidgetCustomization) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pinUnsupportedMsg = stringResource(R.string.widget_pin_unsupported)
    var customizeExpanded by remember { mutableStateOf(false) }

    TeslaCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.section_widgets).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Auto-connect switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_connect_switch"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.pref_auto_connect),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.pref_auto_connect_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoConnectEnabled,
                    onCheckedChange = onSetAutoConnect,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = ElectricEmerald
                    )
                )
            }

            // Live mini preview reflecting current customization
            WidgetLivePreview(
                appDarkTheme = appDarkTheme,
                cfg = customization
            )

            // 2×2 Grid of all 4 stackable sizes (2×1, 4×1, 2×2, 4×2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WidgetAddTile(
                        title = stringResource(R.string.widget_mini_title),
                        desc = stringResource(R.string.widget_mini_desc),
                        tag = "add_mini_widget_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (!SakoWidgetUpdater.requestPinWidget(context, SakoWidgetKind.MINI)) {
                                Toast.makeText(context, pinUnsupportedMsg, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                    WidgetAddTile(
                        title = stringResource(R.string.widget_strip_title),
                        desc = stringResource(R.string.widget_strip_desc),
                        tag = "add_strip_widget_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (!SakoWidgetUpdater.requestPinWidget(context, SakoWidgetKind.STRIP)) {
                                Toast.makeText(context, pinUnsupportedMsg, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WidgetAddTile(
                        title = stringResource(R.string.widget_compact_title),
                        desc = stringResource(R.string.widget_compact_desc),
                        tag = "add_compact_widget_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (!SakoWidgetUpdater.requestPinWidget(context, SakoWidgetKind.COMPACT)) {
                                Toast.makeText(context, pinUnsupportedMsg, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                    WidgetAddTile(
                        title = stringResource(R.string.widget_wide_title),
                        desc = stringResource(R.string.widget_wide_desc),
                        tag = "add_wide_widget_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (!SakoWidgetUpdater.requestPinWidget(context, SakoWidgetKind.WIDE)) {
                                Toast.makeText(context, pinUnsupportedMsg, Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }

            // Expandable Widget Personalization Controls
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { customizeExpanded = !customizeExpanded }
                    .testTag("widget_customize_toggle"),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.widget_customize_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = if (customizeExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = customizeExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.widget_theme_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetThemeMode.entries.forEach { mode ->
                            SelectableChip(
                                label = mode.label,
                                selected = customization.themeMode == mode,
                                onClick = { onUpdateCustomization { it.copy(themeMode = mode) } }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.widget_corners_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetCornerStyle.entries.forEach { style ->
                            SelectableChip(
                                label = style.label,
                                selected = customization.cornerStyle == style,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateCustomization { it.copy(cornerStyle = style) } }
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.widget_metrics_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectableChip(
                                label = "Potencia",
                                selected = customization.showPower,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateCustomization { it.copy(showPower = !it.showPower) } }
                            )
                            SelectableChip(
                                label = "V / A",
                                selected = customization.showVoltageCurrent,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onUpdateCustomization { it.copy(showVoltageCurrent = !it.showVoltageCurrent) }
                                }
                            )
                            SelectableChip(
                                label = "Temp",
                                selected = customization.showTemp,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateCustomization { it.copy(showTemp = !it.showTemp) } }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectableChip(
                                label = "Δ mV",
                                selected = customization.showDelta,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateCustomization { it.copy(showDelta = !it.showDelta) } }
                            )
                            SelectableChip(
                                label = "ETA",
                                selected = customization.showEta,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateCustomization { it.copy(showEta = !it.showEta) } }
                            )
                            SelectableChip(
                                label = "Hora",
                                selected = customization.showUpdated,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateCustomization { it.copy(showUpdated = !it.showUpdated) } }
                            )
                            SelectableChip(
                                label = "Origen",
                                selected = customization.showSourceBadge,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onUpdateCustomization { it.copy(showSourceBadge = !it.showSourceBadge) }
                                }
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.widget_stack_hint),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WidgetLivePreview(
    appDarkTheme: Boolean,
    cfg: WidgetCustomization
) {
    val isDark = when (cfg.themeMode) {
        WidgetThemeMode.FOLLOW_APP -> appDarkTheme
        WidgetThemeMode.LIGHT -> false
        WidgetThemeMode.DARK -> true
        WidgetThemeMode.GLASS -> appDarkTheme
    }
    val corner = when (cfg.cornerStyle) {
        WidgetCornerStyle.ROUNDED -> 22.dp
        WidgetCornerStyle.COMPACT -> 14.dp
        WidgetCornerStyle.FLAT -> 8.dp
    }
    val bg = when {
        cfg.themeMode == WidgetThemeMode.GLASS && isDark -> Color(0xCC1C1C1E)
        cfg.themeMode == WidgetThemeMode.GLASS -> Color(0xD1FFFFFF)
        isDark -> Color(0xFF1C1C1E)
        else -> Color(0xFFFFFFFF)
    }
    val ink = if (isDark) Color.White else Color(0xFF111113)
    val sub = if (isDark) Color(0xFFAEAEB2) else Color(0xFF6C6C70)
    val accent = Color(0xFF30D158)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(corner),
        color = bg,
        border = BorderStroke(0.75.dp, if (isDark) Color(0x28FFFFFF) else Color(0x18000000))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = "78%",
                style = TelemetryMonoStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                color = ink
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Vista previa",
                        style = MaterialTheme.typography.labelLarge,
                        color = ink
                    )
                    if (cfg.showPower) {
                        Text(
                            text = "+1.2 kW",
                            style = TelemetryMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = accent
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
                val details = buildList {
                    if (cfg.showVoltageCurrent) add("53.2V · +22A")
                    if (cfg.showTemp) add("28°C")
                    if (cfg.showDelta) add("Δ12mV")
                    if (cfg.showSourceBadge) add("BLE")
                }.joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                        color = sub,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetAddTile(
    title: String,
    desc: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                modifier = Modifier.height(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tag)
            ) {
                Text(stringResource(R.string.action_add_widget), maxLines = 1)
            }
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
