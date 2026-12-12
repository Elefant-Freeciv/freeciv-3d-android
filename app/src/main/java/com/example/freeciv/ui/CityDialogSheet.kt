package com.example.freeciv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.MapTopology
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.YieldFoodGreen
import com.example.ui.theme.YieldGoldColor
import com.example.ui.theme.YieldScienceBlue
import com.example.ui.theme.YieldShieldAmber
import com.example.ui.theme.classicalAccentColor
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityDialogSheet(
    city: ClientCity,
    game: ClientGameState,
    onDismiss: () -> Unit,
    onChangeProduction: (Int, Boolean, Int) -> Unit,
    onBuyProduction: (Int) -> Unit,
    onToggleWorker: (Int, Int, Int, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sectionTab by remember { mutableIntStateOf(0) } // 0 = Citizens & City Map, 1 = Production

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
                title = "${city.name} (Size ${city.size})",
                subtitle = "Building: ${city.prodName}  •  ${city.shieldStock}/${city.prodCost} Shields",
                icon = Icons.Default.AccountBalance,
                trailing = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_city_dialog_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close City Dialog", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Spacer(Modifier.height(10.dp))

            // Resource Yield Strip
            MarbleTabletCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    YieldStat("FOOD", "${city.foodStock}/${city.foodNeed} (${signed(city.surplusFood)})", YieldFoodGreen)
                    YieldStat("SHIELDS", "${city.shieldStock}/${city.prodCost} (${signed(city.surplusShields)})", YieldShieldAmber)
                    YieldStat("GOLD", signed(city.goldPerTurn), YieldGoldColor)
                    YieldStat("SCI", "+${city.sciencePerTurn}", YieldScienceBlue)
                }
                Spacer(Modifier.height(8.dp))
                val foodProgress = (city.foodStock.toFloat() / max(1, city.foodNeed)).coerceIn(0f, 1f)
                val prodProgress = (city.shieldStock.toFloat() / max(1, city.prodCost)).coerceIn(0f, 1f)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(
                        progress = { foodProgress },
                        color = YieldFoodGreen,
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                    LinearProgressIndicator(
                        progress = { prodProgress },
                        color = YieldShieldAmber,
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val tabModifier = Modifier.weight(1f)
                if (sectionTab == 0) {
                    ImperialCrimsonButton(
                        text = "City Map",
                        onClick = { sectionTab = 0 },
                        icon = Icons.Default.Groups,
                        modifier = tabModifier.testTag("city_tab_citizens")
                    )
                    MarbleOutlineButton(
                        text = "Production",
                        onClick = { sectionTab = 1 },
                        icon = Icons.Default.Construction,
                        modifier = tabModifier.testTag("city_tab_production")
                    )
                } else {
                    MarbleOutlineButton(
                        text = "City Map",
                        onClick = { sectionTab = 0 },
                        icon = Icons.Default.Groups,
                        modifier = tabModifier.testTag("city_tab_citizens")
                    )
                    ImperialCrimsonButton(
                        text = "Production",
                        onClick = { sectionTab = 1 },
                        icon = Icons.Default.Construction,
                        modifier = tabModifier.testTag("city_tab_production")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (sectionTab == 0) {
                CityCitizenGridSection(city = city, game = game, onToggleWorker = onToggleWorker)
            } else {
                CityProductionSection(
                    city = city,
                    game = game,
                    onChangeProduction = onChangeProduction,
                    onBuyProduction = onBuyProduction
                )
            }
        }
    }
}

@Composable
private fun YieldStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CityCitizenGridSection(
    city: ClientCity,
    game: ClientGameState,
    onToggleWorker: (Int, Int, Int, Boolean) -> Unit
) {
    val mapW = max(1, game.mapWidth)
    val mapH = max(1, game.mapHeight)
    val myGold = game.myPlayer?.gold ?: 0

    MarbleTabletCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("CITY RADIUS (5×5 WORKABLE TILES)", style = MaterialTheme.typography.labelLarge, color = TyrianCrimson)
            Text(
                "Happy ${city.happyCitizens} • Content ${city.contentCitizens} • Unhappy ${city.unhappyCitizens}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))

        for (dy in -2..2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (dx in -2..2) {
                    val isCorner = abs(dx) == 2 && abs(dy) == 2
                    val isCenter = dx == 0 && dy == 0
                    if (isCorner) {
                        Spacer(modifier = Modifier.weight(1f).aspectRatio(1.15f))
                    } else {
                        val wrapped = MapTopology.wrapNative(city.x + dx, city.y + dy, mapW, mapH, game.wrapId)
                        val tile = wrapped?.let { (tx, ty) -> game.tiles.getOrNull(ty * mapW + tx) }
                        val worked = isCenter || (dx to dy) in city.workedOffsets
                        val bgColor = if (tile != null) Color(tile.visualTile.badgeColorHex).copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surfaceVariant

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.15f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(bgColor)
                                .border(
                                    width = if (worked) 2.dp else 1.dp,
                                    color = if (isCenter) TyrianCrimson else if (worked) BurnishedGold else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable(enabled = !isCenter && tile != null) {
                                    onToggleWorker(city.id, dx, dy, !worked)
                                }
                                .testTag("city_tile_${dx}_${dy}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (isCenter) "CITY" else tile?.terrainName?.take(4) ?: "?",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (worked) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                                if (tile != null) {
                                    Text(
                                        "${tile.foodYield}/${tile.shieldYield}/${tile.tradeYield}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (worked) TyrianCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "Tap any outer tile to assign or release a citizen worker. Treasury: $myGold Gold.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CityProductionSection(
    city: ClientCity,
    game: ClientGameState,
    onChangeProduction: (Int, Boolean, Int) -> Unit,
    onBuyProduction: (Int) -> Unit
) {
    val units = remember(city, game) { CityProductionHelper.filterBuildableUnits(city, game) }
    val buildings = remember(city, game) { CityProductionHelper.filterBuildableBuildings(city, game) }
    val buyCostEst = max(20, (city.prodCost - city.shieldStock) * 2)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "BUILDABLE PRODUCTION (${units.size + buildings.size})",
                style = MaterialTheme.typography.labelLarge,
                color = TyrianCrimson
            )
            ImperialCrimsonButton(
                text = "Buy (~$buyCostEst Gold)",
                onClick = { onBuyProduction(city.id) },
                icon = Icons.Default.MonetizationOn,
                enabled = city.shieldStock < city.prodCost,
                modifier = Modifier.testTag("city_buy_button")
            )
        }
        Spacer(Modifier.height(8.dp))

        if (units.isEmpty() && buildings.isEmpty()) {
            MarbleTabletCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "No units or buildings are currently available to build in ${city.name}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (units.isNotEmpty()) {
                    item(key = "hdr_units") {
                        Text(
                            "UNITS (${units.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TyrianCrimson,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                        )
                    }
                    items(units, key = { "u_${it.id}" }) { u ->
                        val active = city.prodIsUnit && city.prodKindId == u.id
                        ProductionChoiceRow(
                            title = u.name,
                            subtitle = "Unit  •  ATK ${u.attack} / DEF ${u.defense} / MV ${u.moveRate}  •  Cost ${u.buildCost}",
                            isSelected = active,
                            isUnit = true,
                            onClick = { onChangeProduction(city.id, true, u.id) },
                            testTag = "prod_unit_${u.id}"
                        )
                    }
                }
                if (buildings.isNotEmpty()) {
                    item(key = "hdr_buildings") {
                        Text(
                            "BUILDINGS & WONDERS (${buildings.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = TyrianCrimson,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    items(buildings, key = { "b_${it.id}" }) { b ->
                        val active = !city.prodIsUnit && city.prodKindId == b.id
                        val kindLabel = when (b.genus) {
                            com.example.freeciv.model.FreecivBuildingGenus.GREAT_WONDER -> "Great Wonder"
                            com.example.freeciv.model.FreecivBuildingGenus.SMALL_WONDER -> "Small Wonder"
                            com.example.freeciv.model.FreecivBuildingGenus.CONVERT -> "Special"
                            else -> if (b.isWonder) "Wonder" else "Building"
                        }
                        ProductionChoiceRow(
                            title = b.name,
                            subtitle = "$kindLabel  •  Cost ${b.buildCost}  •  Upkeep ${b.upkeep}",
                            isSelected = active,
                            isUnit = false,
                            onClick = { onChangeProduction(city.id, false, b.id) },
                            testTag = "prod_bldg_${b.id}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductionChoiceRow(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    isUnit: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) TyrianCrimson else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isUnit) Icons.Default.Shield else Icons.Default.Domain,
                contentDescription = null,
                tint = if (isSelected) TyrianCrimson else BurnishedGold,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (isSelected) {
                Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = TyrianCrimson, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun signed(v: Int): String = if (v >= 0) "+$v" else "$v"
