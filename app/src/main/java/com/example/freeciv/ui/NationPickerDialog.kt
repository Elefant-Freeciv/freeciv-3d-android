package com.example.freeciv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.freeciv.data.CatalogNationInfo
import com.example.freeciv.model.ClientPlayer
import com.example.freeciv.model.NationLeaderInfo
import com.example.freeciv.model.RulesetNationInfo
import com.example.freeciv.model.RulesetStyleInfo
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.classicalAccentColor

private data class PickableNationEntry(
    val key: String,
    val id: Int,
    val ruleName: String,
    val displayName: String,
    val plural: String,
    val styleId: Int,
    val styleName: String,
    val groups: List<String>,
    val isCore: Boolean,
    val leaders: List<NationLeaderInfo>,
    val isPickable: Boolean,
    val takenByPlayer: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NationPickerDialog(
    title: String,
    subtitle: String,
    catalogNations: List<CatalogNationInfo>,
    liveNations: Map<Int, RulesetNationInfo>,
    liveStyles: Map<Int, RulesetStyleInfo>,
    livePlayers: Map<Int, ClientPlayer>,
    myPlayerId: Int,
    initialNationRuleName: String,
    initialNationId: Int = -1,
    initialLeaderName: String = "",
    initialIsMale: Boolean = true,
    initialStyleName: String = "",
    initialStyleId: Int = 0,
    coreOnlyDefault: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmSelection: (
        nationId: Int,
        ruleName: String,
        displayName: String,
        leaderName: String,
        isMale: Boolean,
        styleId: Int,
        styleName: String
    ) -> Unit
) {
    val isLiveMode = liveNations.isNotEmpty()
    val takenMap = remember(livePlayers, myPlayerId) {
        livePlayers.values
            .filter { it.nationId >= 0 && it.id != myPlayerId }
            .associate { it.nationId to it.name }
    }
    val catalogByName = remember(catalogNations) {
        catalogNations.associateBy { it.displayName.lowercase() }
    }

    val styleOptions = remember(liveStyles) {
        if (liveStyles.isNotEmpty()) {
            liveStyles.values.sortedBy { it.id }
        } else {
            listOf(
                RulesetStyleInfo(0, "European", "European"),
                RulesetStyleInfo(1, "Classical", "Classical"),
                RulesetStyleInfo(2, "Tropical", "Tropical"),
                RulesetStyleInfo(3, "Asian", "Asian"),
                RulesetStyleInfo(4, "Babylonian", "Babylonian"),
                RulesetStyleInfo(5, "Celtic", "Celtic")
            )
        }
    }

    val entries = remember(catalogNations, liveNations, liveStyles, takenMap, isLiveMode) {
        if (isLiveMode) {
            liveNations.values
                .filter { it.isPlayable && it.barbarianType == 0 }
                .sortedBy { it.adjective }
                .map { n ->
                    val cat = catalogByName[n.adjective.lowercase()] ?: catalogByName[n.ruleName.lowercase()]
                    PickableNationEntry(
                        key = "live_${n.id}",
                        id = n.id,
                        ruleName = n.ruleName,
                        displayName = n.adjective,
                        plural = n.plural,
                        styleId = n.styleId,
                        styleName = liveStyles[n.styleId]?.name ?: cat?.styleName ?: "European",
                        groups = cat?.groups ?: emptyList(),
                        isCore = cat?.isCore ?: false,
                        leaders = n.leaders.ifEmpty { cat?.leaders ?: emptyList() },
                        isPickable = n.isPickable && n.id !in takenMap,
                        takenByPlayer = takenMap[n.id]
                    )
                }
        } else {
            catalogNations.mapIndexed { idx, cat ->
                val matchedStyle = styleOptions.firstOrNull {
                    it.name.equals(cat.styleName, ignoreCase = true) ||
                        it.ruleName.equals(cat.styleName, ignoreCase = true)
                }
                PickableNationEntry(
                    key = "cat_$idx",
                    id = -1,
                    ruleName = cat.ruleName,
                    displayName = cat.displayName,
                    plural = cat.plural,
                    styleId = matchedStyle?.id ?: 0,
                    styleName = cat.styleName,
                    groups = cat.groups,
                    isCore = cat.isCore,
                    leaders = cat.leaders,
                    isPickable = true
                )
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var coreOnly by remember { mutableStateOf(coreOnlyDefault) }
    var selectedEntry by remember(entries, initialNationId, initialNationRuleName) {
        mutableStateOf(
            when {
                isLiveMode && initialNationId >= 0 -> entries.firstOrNull { it.id == initialNationId }
                initialNationRuleName.isNotBlank() -> entries.firstOrNull {
                    it.ruleName.equals(initialNationRuleName, ignoreCase = true) ||
                        it.displayName.equals(initialNationRuleName, ignoreCase = true)
                }
                else -> null
            }
        )
    }
    var leaderName by remember(initialLeaderName) { mutableStateOf(initialLeaderName) }
    var isMale by remember(initialIsMale) { mutableStateOf(initialIsMale) }
    var selectedStyleId by remember(initialStyleId, initialStyleName, styleOptions) {
        mutableIntStateOf(
            if (initialStyleName.isNotBlank()) {
                styleOptions.firstOrNull {
                    it.name.equals(initialStyleName, ignoreCase = true) ||
                        it.ruleName.equals(initialStyleName, ignoreCase = true)
                }?.id ?: initialStyleId
            } else {
                initialStyleId
            }
        )
    }

    val filtered = remember(entries, searchQuery, coreOnly) {
        val q = searchQuery.trim().lowercase()
        entries.filter { entry ->
            val coreOk = !coreOnly || entry.isCore
            val queryOk = q.isEmpty() ||
                entry.displayName.lowercase().contains(q) ||
                entry.plural.lowercase().contains(q) ||
                entry.groups.any { it.lowercase().contains(q) } ||
                entry.leaders.any { it.name.lowercase().contains(q) }
            coreOk && queryOk
        }
    }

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
                title = title,
                subtitle = subtitle,
                icon = Icons.Default.Flag,
                trailing = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_nation_picker_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Nation Picker", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Column(
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search nations, eras, or leaders") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("nation_search_input")
                    )
                    if (!isLiveMode) {
                        FilterChip(
                            selected = coreOnly,
                            onClick = { coreOnly = !coreOnly },
                            label = { Text("Core") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TyrianCrimson,
                                selectedLabelColor = Color(0xFFFFF8EC)
                            ),
                            modifier = Modifier.testTag("nation_core_only_chip")
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (selectedEntry == null) TyrianCrimson else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, if (selectedEntry == null) LaurelGold else MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(MaterialTheme.shapes.small)
                        .clickable {
                            selectedEntry = null
                            leaderName = ""
                        }
                        .testTag("nation_random_option")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Casino,
                            contentDescription = null,
                            tint = if (selectedEntry == null) LaurelGold else accent
                        )
                        Column {
                            Text(
                                "Random Nation",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selectedEntry == null) Color(0xFFFFF8EC) else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Let the server assign an available civilization at game start",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selectedEntry == null) LaurelGold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.key }) { entry ->
                        val isSelected = selectedEntry?.key == entry.key
                        val enabled = entry.isPickable
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = when {
                                isSelected -> TyrianCrimson
                                !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) LaurelGold else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(MaterialTheme.shapes.small)
                                .clickable(enabled = enabled) {
                                    selectedEntry = entry
                                    val firstLeader = entry.leaders.firstOrNull()
                                    if (firstLeader != null) {
                                        leaderName = firstLeader.name
                                        isMale = firstLeader.isMale
                                    }
                                    selectedStyleId = entry.styleId
                                }
                                .testTag("nation_item_${entry.ruleName}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.displayName} (${entry.plural})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isSelected) Color(0xFFFFF8EC) else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = buildString {
                                        append(entry.styleName)
                                        if (entry.groups.isNotEmpty()) {
                                            append(" • ")
                                            append(entry.groups.take(3).joinToString(", "))
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) LaurelGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (entry.takenByPlayer != null) {
                                    Text(
                                        text = "Taken: ${entry.takenByPlayer}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                } else if (!entry.isPickable) {
                                    Text(
                                        text = "Unavailable",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedEntry != null) {
                    val activeNation = selectedEntry!!
                    ClassicalDivider()
                    OutlinedTextField(
                        value = leaderName,
                        onValueChange = { leaderName = it },
                        label = { Text("Leader Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("nation_leader_input")
                    )

                    if (activeNation.leaders.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            activeNation.leaders.take(8).forEach { leader ->
                                FilterChip(
                                    selected = leaderName == leader.name,
                                    onClick = {
                                        leaderName = leader.name
                                        isMale = leader.isMale
                                    },
                                    label = { Text(leader.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TyrianCrimson,
                                        selectedLabelColor = Color(0xFFFFF8EC)
                                    ),
                                    modifier = Modifier.testTag("leader_preset_${leader.name}")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Title:", style = MaterialTheme.typography.labelLarge)
                        FilterChip(
                            selected = isMale,
                            onClick = { isMale = true },
                            label = { Text("Male") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TyrianCrimson,
                                selectedLabelColor = Color(0xFFFFF8EC)
                            ),
                            modifier = Modifier.testTag("nation_gender_male_chip")
                        )
                        FilterChip(
                            selected = !isMale,
                            onClick = { isMale = false },
                            label = { Text("Female") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TyrianCrimson,
                                selectedLabelColor = Color(0xFFFFF8EC)
                            ),
                            modifier = Modifier.testTag("nation_gender_female_chip")
                        )
                    }

                    Text("City Style", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        styleOptions.forEach { st ->
                            FilterChip(
                                selected = selectedStyleId == st.id,
                                onClick = { selectedStyleId = st.id },
                                label = { Text(st.name) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TyrianCrimson,
                                    selectedLabelColor = Color(0xFFFFF8EC)
                                ),
                                modifier = Modifier.testTag("city_style_chip_${st.id}")
                            )
                        }
                    }
                }
            }

            ClassicalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MarbleOutlineButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("cancel_nation_picker_button")
                )
                Spacer(Modifier.widthIn(min = 10.dp))
                val chosen = selectedEntry
                val chosenStyle = styleOptions.firstOrNull { it.id == selectedStyleId } ?: styleOptions.first()
                ImperialCrimsonButton(
                    text = if (chosen == null) "Use Random" else "Select ${chosen.displayName}",
                    onClick = {
                        if (chosen == null) {
                            onConfirmSelection(-1, "", "Random", "", true, chosenStyle.id, chosenStyle.name)
                        } else {
                            val finalLeader = leaderName.trim()
                                .ifBlank { chosen.leaders.firstOrNull()?.name ?: chosen.displayName }
                            onConfirmSelection(
                                chosen.id,
                                chosen.ruleName,
                                chosen.displayName,
                                finalLeader,
                                isMale,
                                chosenStyle.id,
                                chosenStyle.name
                            )
                        }
                    },
                    icon = Icons.Default.Flag,
                    modifier = Modifier.testTag("confirm_nation_picker_button")
                )
            }
        }
    }
}
