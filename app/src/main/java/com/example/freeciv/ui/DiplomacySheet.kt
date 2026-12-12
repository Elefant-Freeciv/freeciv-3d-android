package com.example.freeciv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.DiplomacyPact
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.YieldFoodGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiplomacySheet(
    game: ClientGameState,
    onDismiss: () -> Unit,
    onSendDiplomacy: (Int, DiplomacyPact) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val others = game.players.values.filter { it.id != game.myPlayerId && it.isAlive }.sortedBy { it.id }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .padding(14.dp)
        ) {
            CrimsonImperialBanner(
                title = "Diplomacy",
                subtitle = "${others.size} Players",
                icon = Icons.Default.Handshake,
                trailing = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_diplomacy_sheet_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Diplomacy", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Spacer(Modifier.height(10.dp))

            if (others.isEmpty()) {
                MarbleTabletCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No other players met yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(others, key = { it.id }) { rival ->
                        val pact = game.myPlayer?.diplomacy?.get(rival.id) ?: DiplomacyPact.NEUTRAL
                        MarbleTabletCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(Color(rival.colorHex or 0xFF000000.toInt()))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("${rival.nationName} (${rival.name})", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${if (rival.isHuman) "Human" else "AI"}  •  ${rival.government}  •  Score ${rival.score}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                val pactLabel = when (pact) {
                                    DiplomacyPact.WAR -> "War"
                                    DiplomacyPact.NEUTRAL -> "No contact"
                                    DiplomacyPact.CEASEFIRE -> "Cease-fire"
                                    DiplomacyPact.PEACE -> "Peace"
                                    DiplomacyPact.ALLIANCE -> "Alliance"
                                }
                                Text(
                                    text = pactLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when (pact) {
                                        DiplomacyPact.WAR -> MaterialTheme.colorScheme.error
                                        DiplomacyPact.PEACE, DiplomacyPact.ALLIANCE -> YieldFoodGreen
                                        else -> TyrianCrimson
                                    }
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    DiplomacyPact.CEASEFIRE to "Cease-fire",
                                    DiplomacyPact.PEACE to "Peace",
                                    DiplomacyPact.ALLIANCE to "Alliance",
                                    DiplomacyPact.WAR to "War"
                                ).forEach { (action, label) ->
                                    FilterChip(
                                        selected = pact == action,
                                        onClick = { onSendDiplomacy(rival.id, action) },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (action == DiplomacyPact.WAR) MaterialTheme.colorScheme.error else TyrianCrimson,
                                            selectedLabelColor = Color.White
                                        ),
                                        modifier = Modifier.testTag("diplomacy_${rival.id}_${action.name}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
