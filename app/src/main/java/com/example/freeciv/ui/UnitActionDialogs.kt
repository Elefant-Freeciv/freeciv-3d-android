package com.example.freeciv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientUnit
import com.example.freeciv.net.FreecivActionIds
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.classicalAccentColor

data class UnitActionCallbacks(
    val onToggleTargetMode: (UnitTargetMode) -> Unit,
    val onFoundCity: (String) -> Unit,
    val onWake: () -> Unit,
    val onAutoExplore: () -> Unit,
    val onAutoWorker: () -> Unit,
    val onFortify: () -> Unit,
    val onSentry: () -> Unit,
    val onHeal: () -> Unit,
    val onHomeCity: () -> Unit,
    val onUpgrade: () -> Unit,
    val onConvert: () -> Unit,
    val onAirlift: (Int) -> Unit,
    val onJoinCity: () -> Unit,
    val onTradeRoute: () -> Unit,
    val onMarketplace: () -> Unit,
    val onHelpWonder: () -> Unit,
    val onBoard: () -> Unit,
    val onDeboard: () -> Unit,
    val onLoadCargo: () -> Unit,
    val onUnloadCargo: () -> Unit,
    val onBuildRoad: () -> Unit,
    val onBuildIrrigation: () -> Unit,
    val onBuildMine: () -> Unit,
    val onCultivate: () -> Unit,
    val onPlant: () -> Unit,
    val onTransform: () -> Unit,
    val onBuildFortress: () -> Unit,
    val onBuildAirbase: () -> Unit,
    val onClean: () -> Unit,
    val onPillage: () -> Unit,
    val onCaptureUnits: () -> Unit,
    val onConquerCity: () -> Unit,
    val onOpenSpyDialog: () -> Unit,
    val onSpyAction: (Int, Int, Int) -> Unit,
    val onDismissSpyDialog: () -> Unit,
    val onDisbandUnit: () -> Unit,
    val onDisbandRecover: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllUnitActionsDialog(
    unit: ClientUnit,
    canFoundCity: Boolean = false,
    actions: UnitActionCallbacks,
    onOpenFoundCity: () -> Unit,
    onOpenAirliftDialog: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = classicalAccentColor()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MarbleTabletCard(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 620.dp),
            goldBorder = true,
            contentPadding = PaddingValues(0.dp)
        ) {
            CrimsonImperialBanner(
                title = "${unit.typeName} Actions",
                subtitle = "${unit.movesLeft}/${unit.maxMoves} MV  •  HP ${unit.hp}/${unit.maxHp}  •  (${unit.x},${unit.y})",
                icon = Icons.Default.Gavel,
                trailing = {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_all_actions_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActionCategorySection("Movement & Unit Orders", accent) {
                    ActionGridButton(Icons.AutoMirrored.Filled.DirectionsWalk, "Move", "unit_all_move") {
                        onDismiss(); actions.onToggleTargetMode(UnitTargetMode.MOVE)
                    }
                    ActionGridButton(Icons.Default.Refresh, "Wait / Wake", "unit_all_wake") {
                        onDismiss(); actions.onWake()
                    }
                    ActionGridButton(Icons.Default.Explore, "Auto-Explore", "unit_all_explore") {
                        onDismiss(); actions.onAutoExplore()
                    }
                    ActionGridButton(Icons.Default.Security, "Fortify", "unit_all_fortify") {
                        onDismiss(); actions.onFortify()
                    }
                    ActionGridButton(Icons.Default.Visibility, "Sentry", "unit_all_sentry") {
                        onDismiss(); actions.onSentry()
                    }
                    ActionGridButton(Icons.Default.LocalHospital, "Heal", "unit_all_heal") {
                        onDismiss(); actions.onHeal()
                    }
                    ActionGridButton(Icons.Default.Home, "Home City", "unit_all_homecity") {
                        onDismiss(); actions.onHomeCity()
                    }
                    ActionGridButton(Icons.Default.Upgrade, "Upgrade", "unit_all_upgrade") {
                        onDismiss(); actions.onUpgrade()
                    }
                    ActionGridButton(Icons.Default.FlightTakeoff, "Airlift", "unit_all_airlift") {
                        onDismiss(); onOpenAirliftDialog()
                    }
                    ActionGridButton(Icons.Default.SwapHoriz, "Convert", "unit_all_convert") {
                        onDismiss(); actions.onConvert()
                    }
                    ActionGridButton(Icons.Default.DeleteSweep, "Recycle", "unit_all_recycle") {
                        onDismiss(); actions.onDisbandRecover()
                    }
                    ActionGridButton(Icons.Default.DeleteForever, "Disband", "unit_all_disband") {
                        onDismiss(); actions.onDisbandUnit()
                    }
                }

                ClassicalDivider()
                ActionCategorySection("Combat & Special Operations", accent) {
                    ActionGridButton(Icons.Default.GpsFixed, "Attack", "unit_all_attack") {
                        onDismiss(); actions.onToggleTargetMode(UnitTargetMode.ATTACK)
                    }
                    ActionGridButton(Icons.Default.Flag, "Conquer City", "unit_all_conquer") {
                        onDismiss(); actions.onConquerCity()
                    }
                    ActionGridButton(Icons.Default.Bolt, "Bombard", "unit_all_bombard") {
                        onDismiss(); actions.onToggleTargetMode(UnitTargetMode.BOMBARD)
                    }
                    ActionGridButton(Icons.Default.FlightLand, "Paradrop", "unit_all_paradrop") {
                        onDismiss(); actions.onToggleTargetMode(UnitTargetMode.PARADROP)
                    }
                    ActionGridButton(Icons.Default.Warning, "Nuke", "unit_all_nuke") {
                        onDismiss(); actions.onToggleTargetMode(UnitTargetMode.NUKE)
                    }
                    ActionGridButton(Icons.Default.Shield, "Capture", "unit_all_capture") {
                        onDismiss(); actions.onCaptureUnits()
                    }
                }

                ClassicalDivider()
                ActionCategorySection("Worker & Terrain Improvements", accent) {
                    ActionGridButton(Icons.Default.AutoFixHigh, "Auto-Work", "unit_all_autowork") {
                        onDismiss(); actions.onAutoWorker()
                    }
                    ActionGridButton(Icons.Default.AddRoad, "Road / Rail", "unit_all_road") {
                        onDismiss(); actions.onBuildRoad()
                    }
                    ActionGridButton(Icons.Default.Agriculture, "Irrigate / Farm", "unit_all_irrigate") {
                        onDismiss(); actions.onBuildIrrigation()
                    }
                    ActionGridButton(Icons.Default.Construction, "Mine / Oil", "unit_all_mine") {
                        onDismiss(); actions.onBuildMine()
                    }
                    ActionGridButton(Icons.Default.Terrain, "Cultivate", "unit_all_cultivate") {
                        onDismiss(); actions.onCultivate()
                    }
                    ActionGridButton(Icons.Default.Park, "Plant Forest", "unit_all_plant") {
                        onDismiss(); actions.onPlant()
                    }
                    ActionGridButton(Icons.Default.Public, "Transform", "unit_all_transform") {
                        onDismiss(); actions.onTransform()
                    }
                    ActionGridButton(Icons.Default.Apartment, "Fortress", "unit_all_fortress") {
                        onDismiss(); actions.onBuildFortress()
                    }
                    ActionGridButton(Icons.Default.FlightTakeoff, "Airbase", "unit_all_airbase") {
                        onDismiss(); actions.onBuildAirbase()
                    }
                    ActionGridButton(Icons.Default.CleaningServices, "Clean", "unit_all_clean") {
                        onDismiss(); actions.onClean()
                    }
                    ActionGridButton(Icons.Default.Build, "Pillage", "unit_all_pillage") {
                        onDismiss(); actions.onPillage()
                    }
                }

                ClassicalDivider()
                ActionCategorySection("Cities, Trade & Transport", accent) {
                    if (canFoundCity) {
                        ActionGridButton(Icons.Default.AccountBalance, "Found City", "unit_all_found") {
                            onDismiss(); onOpenFoundCity()
                        }
                    }
                    ActionGridButton(Icons.Default.PersonAdd, "Join City", "unit_all_join") {
                        onDismiss(); actions.onJoinCity()
                    }
                    ActionGridButton(Icons.Default.LocalShipping, "Trade Route", "unit_all_traderoute") {
                        onDismiss(); actions.onTradeRoute()
                    }
                    ActionGridButton(Icons.Default.Storefront, "Marketplace", "unit_all_marketplace") {
                        onDismiss(); actions.onMarketplace()
                    }
                    ActionGridButton(Icons.Default.AutoAwesome, "Help Wonder", "unit_all_wonder") {
                        onDismiss(); actions.onHelpWonder()
                    }
                    ActionGridButton(Icons.Default.DirectionsBoat, "Board", "unit_all_board") {
                        onDismiss(); actions.onBoard()
                    }
                    ActionGridButton(Icons.AutoMirrored.Filled.DirectionsWalk, "Deboard", "unit_all_deboard") {
                        onDismiss(); actions.onDeboard()
                    }
                    ActionGridButton(Icons.Default.DirectionsBoat, "Load Cargo", "unit_all_load") {
                        onDismiss(); actions.onLoadCargo()
                    }
                    ActionGridButton(Icons.AutoMirrored.Filled.DirectionsWalk, "Unload Cargo", "unit_all_unload") {
                        onDismiss(); actions.onUnloadCargo()
                    }
                }

                ClassicalDivider()
                ActionCategorySection("Diplomat & Spy Missions", accent) {
                    ActionGridButton(Icons.Default.Handshake, "Spy Missions", "unit_all_spy") {
                        onDismiss(); actions.onOpenSpyDialog()
                    }
                    ActionGridButton(Icons.Default.Star, "Spy Target Tile", "unit_all_spy_target") {
                        onDismiss(); actions.onToggleTargetMode(UnitTargetMode.DIPLOMAT_ACTION)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionCategorySection(
    title: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun ActionGridButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val accent = classicalAccentColor()
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpyMissionDialog(
    unit: ClientUnit,
    targetX: Int,
    targetY: Int,
    targetCityName: String?,
    targetEnemyUnitName: String?,
    onSelectAction: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val targetDesc = listOfNotNull(
        targetCityName?.let { "City: $it" },
        targetEnemyUnitName?.let { "Unit: $it" }
    ).joinToString(" • ").ifBlank { "Tile ($targetX, $targetY)" }

    Dialog(onDismissRequest = onDismiss) {
        MarbleTabletCard(goldBorder = true, contentPadding = PaddingValues(0.dp)) {
            CrimsonImperialBanner(
                title = "${unit.typeName} Mission",
                subtitle = targetDesc,
                icon = Icons.Default.Psychology,
                trailing = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFFFF8EC))
                    }
                }
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ActionGridButton(Icons.Default.Handshake, "Establish Embassy", "spy_embassy") {
                        onSelectAction(FreecivActionIds.ESTABLISH_EMBASSY)
                    }
                    ActionGridButton(Icons.Default.Visibility, "Investigate City", "spy_investigate") {
                        onSelectAction(FreecivActionIds.SPY_INVESTIGATE_CITY)
                    }
                    ActionGridButton(Icons.Default.Science, "Steal Technology", "spy_steal_tech") {
                        onSelectAction(FreecivActionIds.SPY_STEAL_TECH)
                    }
                    ActionGridButton(Icons.Default.MonetizationOn, "Steal Gold", "spy_steal_gold") {
                        onSelectAction(FreecivActionIds.SPY_STEAL_GOLD)
                    }
                    ActionGridButton(Icons.Default.Build, "Sabotage City", "spy_sabotage_city") {
                        onSelectAction(FreecivActionIds.SPY_SABOTAGE_CITY)
                    }
                    ActionGridButton(Icons.Default.Construction, "Sabotage Production", "spy_sabotage_prod") {
                        onSelectAction(FreecivActionIds.SPY_SABOTAGE_CITY_PRODUCTION)
                    }
                    ActionGridButton(Icons.Default.Flag, "Incite Revolt", "spy_incite_city") {
                        onSelectAction(FreecivActionIds.SPY_INCITE_CITY)
                    }
                    ActionGridButton(Icons.Default.Warning, "Poison Water", "spy_poison") {
                        onSelectAction(FreecivActionIds.SPY_POISON)
                    }
                    ActionGridButton(Icons.Default.MonetizationOn, "Bribe Unit", "spy_bribe_unit") {
                        onSelectAction(FreecivActionIds.SPY_BRIBE_UNIT)
                    }
                    ActionGridButton(Icons.Default.Bolt, "Sabotage Unit", "spy_sabotage_unit") {
                        onSelectAction(FreecivActionIds.SPY_SABOTAGE_UNIT)
                    }
                    ActionGridButton(Icons.Default.GpsFixed, "Spy Attack", "spy_attack") {
                        onSelectAction(FreecivActionIds.SPY_ATTACK)
                    }
                }
            }
        }
    }
}

@Composable
fun AirliftCityDialog(
    unit: ClientUnit,
    ownCities: List<ClientCity>,
    onSelectCity: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = classicalAccentColor()
    Dialog(onDismissRequest = onDismiss) {
        MarbleTabletCard(goldBorder = true, contentPadding = PaddingValues(0.dp)) {
            CrimsonImperialBanner(
                title = "Airlift ${unit.typeName}",
                subtitle = "Select destination friendly city",
                icon = Icons.Default.FlightTakeoff,
                trailing = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFFFFF8EC))
                    }
                }
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (ownCities.isEmpty()) {
                    Text(
                        "No friendly destination cities available.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ownCities.forEach { city ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectCity(city.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.AccountBalance, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("${city.name} (Size ${city.size})", style = MaterialTheme.typography.titleSmall)
                                }
                                Text("(${city.x},${city.y})", style = MaterialTheme.typography.labelMedium, color = LaurelGold)
                            }
                        }
                    }
                }
            }
        }
    }
}
