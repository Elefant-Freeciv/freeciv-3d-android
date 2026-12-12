package com.example.freeciv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freeciv.model.ClientGameState
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.YieldFoodGreen
import com.example.ui.theme.YieldScienceBlue
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TechTreeSheet(
    game: ClientGameState,
    onDismiss: () -> Unit,
    onSelectTech: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val player = game.myPlayer
    val known = player?.knownTechIds ?: emptySet()
    val currentTechId = player?.researchTechId ?: -1
    val currentTech = game.rulesetTechs[currentTechId]
    val bulbs = player?.researchBulbs ?: 0
    val cost = max(1, player?.researchCost ?: currentTech?.cost ?: 20)

    val techsSorted = game.rulesetTechs.values
        .filter { it.name.isNotBlank() && !it.name.equals("None", ignoreCase = true) }
        .sortedWith(
            compareBy<com.example.freeciv.model.RulesetTechInfo>(
                { it.id in known },
                { !( (it.req1 < 0 || it.req1 in known) && (it.req2 < 0 || it.req2 in known) ) },
                { it.cost },
                { it.name }
            )
        )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .padding(14.dp)
        ) {
            CrimsonImperialBanner(
                title = "Research",
                subtitle = "${known.size} Technologies Known  •  +${game.cities.values.filter { it.ownerId == game.myPlayerId }.sumOf { it.sciencePerTurn }} Bulbs/turn",
                icon = Icons.Default.Science,
                trailing = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_tech_sheet_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Tech Sheet", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Spacer(Modifier.height(10.dp))

            MarbleTabletCard(
                modifier = Modifier.fillMaxWidth(),
                goldBorder = true,
                contentPadding = PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Researching: ${currentTech?.name ?: "Select a Technology"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = YieldScienceBlue
                    )
                    Text(
                        text = "$bulbs / $cost Bulbs",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (bulbs.toFloat() / cost).coerceIn(0f, 1f) },
                    color = YieldScienceBlue,
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(techsSorted, key = { it.id }) { tech ->
                    val isKnown = tech.id in known
                    val isCurrent = tech.id == currentTechId
                    val req1Met = tech.req1 <= 0 || tech.req1 in known
                    val req2Met = tech.req2 <= 0 || tech.req2 in known
                    val available = !isKnown && req1Met && req2Met
                    val reqNames = listOfNotNull(
                        game.rulesetTechs[tech.req1]?.name?.takeIf { it.isNotBlank() && it != "None" },
                        game.rulesetTechs[tech.req2]?.name?.takeIf { it.isNotBlank() && it != "None" }
                    ).joinToString(" + ").ifBlank { "None" }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = when {
                            isCurrent -> YieldScienceBlue.copy(alpha = 0.14f)
                            isKnown -> YieldFoodGreen.copy(alpha = 0.10f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = if (isCurrent) 1.5.dp else 1.dp,
                            color = when {
                                isCurrent -> YieldScienceBlue
                                available -> BurnishedGold
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = !isKnown) { onSelectTech(tech.id) }
                            .testTag("tech_row_${tech.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tech.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Requires: $reqNames  •  Cost ${tech.cost}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            when {
                                isKnown -> Icon(Icons.Default.CheckCircle, contentDescription = "Known", tint = YieldFoodGreen)
                                isCurrent -> Text("RESEARCHING", style = MaterialTheme.typography.labelMedium, color = YieldScienceBlue, fontWeight = FontWeight.Bold)
                                available -> Text("AVAILABLE", style = MaterialTheme.typography.labelMedium, color = TyrianCrimson, fontWeight = FontWeight.Bold)
                                else -> Text("LOCKED", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
