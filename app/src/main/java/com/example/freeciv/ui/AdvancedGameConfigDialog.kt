package com.example.freeciv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.classicalAccentColor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdvancedGameConfigDialog(
    initialConfig: SoloLaunchConfig,
    onDismiss: () -> Unit,
    onApply: (SoloLaunchConfig) -> Unit
) {
    var draft by remember(initialConfig) { mutableStateOf(initialConfig) }
    val accent = classicalAccentColor()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MarbleTabletCard(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp),
            goldBorder = true,
            contentPadding = PaddingValues(0.dp)
        ) {
            CrimsonImperialBanner(
                title = "Advanced Game Config",
                subtitle = "Freeciv 3.2.7 Server & World Parameters",
                icon = Icons.Default.Tune,
                trailing = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_advanced_config_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Advanced Config", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader("World & Topology", accent)

                Text("Map Topology", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoloTopologyMode.entries.forEach { topo ->
                        ConfigChip(
                            label = topo.label,
                            selected = draft.topology == topo,
                            onClick = { draft = draft.copy(topology = topo) },
                            testTag = "adv_topology_${topo.name}"
                        )
                    }
                }

                Text("Infinite Scroll / Map Wrapping", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoloWrapMode.entries.forEach { wrap ->
                        ConfigChip(
                            label = wrap.label,
                            selected = draft.wrap == wrap,
                            onClick = { draft = draft.copy(wrap = wrap) },
                            testTag = "adv_wrap_${wrap.name}"
                        )
                    }
                }

                Text("Map Generator", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoloGeneratorMode.entries.forEach { gen ->
                        ConfigChip(
                            label = gen.label,
                            selected = draft.generator == gen,
                            onClick = { draft = draft.copy(generator = gen) },
                            testTag = "adv_generator_${gen.name}"
                        )
                    }
                }

                LabeledIntSlider(
                    label = "Map Size",
                    valueText = "${draft.mapSizeKb * 1000} tiles",
                    value = draft.mapSizeKb.toFloat(),
                    range = 1f..16f,
                    steps = 14,
                    onChange = { draft = draft.copy(mapSizeKb = it.roundToInt().coerceIn(1, 16)) },
                    testTag = "adv_map_size_slider"
                )
                LabeledIntSlider(
                    label = "Landmass",
                    valueText = "${draft.landmassPct}%",
                    value = draft.landmassPct.toFloat(),
                    range = 15f..85f,
                    steps = 13,
                    onChange = { draft = draft.copy(landmassPct = it.roundToInt().coerceIn(15, 85)) },
                    testTag = "adv_landmass_slider"
                )
                LabeledIntSlider(
                    label = "Temperature",
                    valueText = "${draft.temperaturePct}%",
                    value = draft.temperaturePct.toFloat(),
                    range = 0f..100f,
                    steps = 9,
                    onChange = { draft = draft.copy(temperaturePct = it.roundToInt().coerceIn(0, 100)) },
                    testTag = "adv_temperature_slider"
                )
                LabeledIntSlider(
                    label = "Wetness",
                    valueText = "${draft.wetnessPct}%",
                    value = draft.wetnessPct.toFloat(),
                    range = 0f..100f,
                    steps = 9,
                    onChange = { draft = draft.copy(wetnessPct = it.roundToInt().coerceIn(0, 100)) },
                    testTag = "adv_wetness_slider"
                )
                LabeledIntSlider(
                    label = "Steepness",
                    valueText = "${draft.steepnessPct}%",
                    value = draft.steepnessPct.toFloat(),
                    range = 0f..100f,
                    steps = 9,
                    onChange = { draft = draft.copy(steepnessPct = it.roundToInt().coerceIn(0, 100)) },
                    testTag = "adv_steepness_slider"
                )

                SwitchRow(
                    title = "Tiny 1x1 Islands",
                    subtitle = "Allow single-tile islands during map generation",
                    checked = draft.tinyIsles,
                    onCheckedChange = { draft = draft.copy(tinyIsles = it) },
                    testTag = "adv_tiny_isles_switch"
                )
                SwitchRow(
                    title = "Separate Poles",
                    subtitle = "Keep polar ice caps separated from major continents",
                    checked = draft.separatePoles,
                    onCheckedChange = { draft = draft.copy(separatePoles = it) },
                    testTag = "adv_separate_poles_switch"
                )

                ClassicalDivider()
                SectionHeader("Gameplay & Balance", accent)

                LabeledIntSlider(
                    label = "AI Opponents",
                    valueText = "${draft.aiCount}",
                    value = draft.aiCount.toFloat(),
                    range = 1f..15f,
                    steps = 13,
                    onChange = { draft = draft.copy(aiCount = it.roundToInt().coerceIn(1, 15)) },
                    testTag = "adv_ai_count_slider"
                )
                LabeledIntSlider(
                    label = "Science Cost Multiplier",
                    valueText = "${draft.scienceboxPct}%",
                    value = draft.scienceboxPct.toFloat(),
                    range = 25f..300f,
                    steps = 10,
                    onChange = { draft = draft.copy(scienceboxPct = it.roundToInt().coerceIn(25, 300)) },
                    testTag = "adv_sciencebox_slider"
                )
                LabeledIntSlider(
                    label = "Starting Tech Level",
                    valueText = "${draft.techLevel}",
                    value = draft.techLevel.toFloat(),
                    range = 0f..25f,
                    steps = 24,
                    onChange = { draft = draft.copy(techLevel = it.roundToInt().coerceIn(0, 25)) },
                    testTag = "adv_techlevel_slider"
                )
                LabeledIntSlider(
                    label = "Resource Specials Density",
                    valueText = "${draft.specialsPerMil}‰",
                    value = draft.specialsPerMil.toFloat(),
                    range = 0f..1000f,
                    steps = 9,
                    onChange = { draft = draft.copy(specialsPerMil = it.roundToInt().coerceIn(0, 1000)) },
                    testTag = "adv_specials_slider"
                )
                LabeledIntSlider(
                    label = "Tribal Huts",
                    valueText = "${draft.hutsCount}",
                    value = draft.hutsCount.toFloat(),
                    range = 0f..100f,
                    steps = 9,
                    onChange = { draft = draft.copy(hutsCount = it.roundToInt().coerceIn(0, 100)) },
                    testTag = "adv_huts_slider"
                )

                Text("Barbarians", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoloBarbarianMode.entries.forEach { mode ->
                        ConfigChip(
                            label = mode.label,
                            selected = draft.barbarians == mode,
                            onClick = { draft = draft.copy(barbarians = mode) },
                            testTag = "adv_barbarians_${mode.name}"
                        )
                    }
                }

                Text("Starting Units Preset", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoloServerSettingsHelper.startUnitPresets.forEach { (code, title) ->
                        ConfigChip(
                            label = title.substringBefore(" ("),
                            selected = draft.startUnits == code,
                            onClick = { draft = draft.copy(startUnits = code) },
                            testTag = "adv_startunits_$code"
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.startUnits,
                    onValueChange = { draft = draft.copy(startUnits = it.take(16)) },
                    label = { Text("Custom startunits roles (c/w/x/d/a/f/k/s)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("adv_startunits_input")
                )

                SwitchRow(
                    title = "Fog of War",
                    subtitle = "Hide unseen enemy movements outside vision radius",
                    checked = draft.fogOfWar,
                    onCheckedChange = { draft = draft.copy(fogOfWar = it) },
                    testTag = "adv_fogofwar_switch"
                )
                SwitchRow(
                    title = "Found Starting City Automatically",
                    subtitle = "Convert initial settler into a capital city on Turn 1",
                    checked = draft.startCity,
                    onCheckedChange = { draft = draft.copy(startCity = it) },
                    testTag = "adv_startcity_switch"
                )

                ClassicalDivider()
                SectionHeader("Nations & Lobby", accent)

                Text("Nation Set", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoloNationsetMode.entries.forEach { ns ->
                        ConfigChip(
                            label = ns.label,
                            selected = draft.nationset == ns,
                            onClick = { draft = draft.copy(nationset = ns) },
                            testTag = "adv_nationset_${ns.serverValue}"
                        )
                    }
                }

                SwitchRow(
                    title = "Pause in Pregame Lobby Before Starting",
                    subtitle = "Review nation picks, AI slots, and console before starting Turn 1",
                    checked = draft.pauseInLobby,
                    onCheckedChange = { draft = draft.copy(pauseInLobby = it) },
                    testTag = "adv_pause_lobby_switch"
                )
            }

            ClassicalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MarbleOutlineButton(
                    text = "Reset Defaults",
                    onClick = {
                        draft = SoloLaunchConfig(
                            playerName = draft.playerName,
                            preferredNationRuleName = draft.preferredNationRuleName,
                            preferredNationDisplay = draft.preferredNationDisplay,
                            preferredLeaderName = draft.preferredLeaderName,
                            preferredLeaderIsMale = draft.preferredLeaderIsMale,
                            preferredStyleName = draft.preferredStyleName
                        )
                    },
                    icon = Icons.Default.RestartAlt,
                    modifier = Modifier.testTag("adv_reset_defaults_button")
                )
                Spacer(Modifier.weight(1f))
                ImperialCrimsonButton(
                    text = "Apply",
                    onClick = {
                        onApply(
                            draft.copy(
                                startUnits = SoloServerSettingsHelper.sanitizeStartUnits(draft.startUnits)
                            )
                        )
                    },
                    icon = Icons.Default.Public,
                    modifier = Modifier.testTag("adv_apply_button")
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, accent: Color) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.titleSmall,
        color = accent,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ConfigChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = TyrianCrimson,
            selectedLabelColor = Color(0xFFFFF8EC)
        ),
        modifier = Modifier.testTag(testTag)
    )
}

@Composable
private fun LabeledIntSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    testTag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                valueText,
                style = MaterialTheme.typography.labelLarge,
                color = classicalAccentColor(),
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = BurnishedGold,
                activeTrackColor = TyrianCrimson
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LaurelGold,
                checkedTrackColor = TyrianCrimson
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
