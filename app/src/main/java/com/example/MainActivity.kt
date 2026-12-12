package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.freeciv.ui.AppRoute
import com.example.freeciv.ui.AssetViewerScreen
import com.example.freeciv.ui.CityDialogSheet
import com.example.freeciv.ui.DiplomacySheet
import com.example.freeciv.ui.FreecivViewModel
import com.example.freeciv.ui.GameMenuDialog
import com.example.freeciv.ui.LobbyScreen
import com.example.freeciv.ui.RatesDialog
import com.example.freeciv.ui.ServerConsoleSheet
import com.example.freeciv.ui.TechTreeSheet
import com.example.freeciv.ui.UnitActionCallbacks
import com.example.freeciv.ui.WorldMapScreen
import com.example.ui.theme.Freeciv3DTheme

class MainActivity : ComponentActivity() {
    private val viewModel: FreecivViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val sceneSnapshot by viewModel.sceneSnapshot.collectAsStateWithLifecycle()

            Freeciv3DTheme {
                // Back navigation for sheets, dialogs, and secondary routes
                BackHandler(
                    enabled = uiState.openCityId != null ||
                        uiState.pendingSpyTile != null ||
                        uiState.showTechSheet ||
                        uiState.showDiplomacySheet ||
                        uiState.showConsoleSheet ||
                        uiState.showRatesDialog ||
                        uiState.showGameMenu ||
                        uiState.route != AppRoute.LOBBY
                ) {
                    when {
                        uiState.openCityId != null -> viewModel.openCity(null)
                        uiState.pendingSpyTile != null -> viewModel.dismissSpyDialog()
                        uiState.showTechSheet -> viewModel.setSheetFlags(tech = false)
                        uiState.showDiplomacySheet -> viewModel.setSheetFlags(diplomacy = false)
                        uiState.showConsoleSheet -> viewModel.setSheetFlags(console = false)
                        uiState.showRatesDialog -> viewModel.setSheetFlags(rates = false)
                        uiState.showGameMenu -> viewModel.setSheetFlags(menu = false)
                        uiState.route == AppRoute.ASSET_VIEWER -> {
                            val target = if (uiState.game.mapWidth > 0) AppRoute.WORLD_MAP else AppRoute.LOBBY
                            viewModel.navigateTo(target)
                        }
                        uiState.route == AppRoute.WORLD_MAP -> viewModel.navigateTo(AppRoute.LOBBY)
                    }
                }

                when (uiState.route) {
                    AppRoute.LOBBY -> LobbyScreen(
                        uiState = uiState,
                        sceneSnapshot = sceneSnapshot,
                        onLaunchSolo = viewModel::launchEmbeddedSoloGame,
                        onConnectRemote = viewModel::connectToRemoteServer,
                        onDeleteBookmark = viewModel::deleteBookmark,
                        onRefreshMetaserver = viewModel::refreshMetaserver,
                        onOpenAssetViewer = { viewModel.navigateTo(AppRoute.ASSET_VIEWER) },
                        onSetReady = viewModel::setReady,
                        onSelectLobbyNation = viewModel::selectLobbyNation,
                        onStartEmbeddedGame = viewModel::startEmbeddedGameNow,
                        onOpenConsole = { viewModel.setSheetFlags(console = true) },
                        onDisconnect = viewModel::disconnectSession,
                        onEnterWorldMap = { viewModel.navigateTo(AppRoute.WORLD_MAP) },
                        onCameraCommand = uiState.cameraCommand
                    )

                    AppRoute.WORLD_MAP -> WorldMapScreen(
                        uiState = uiState,
                        sceneSnapshot = sceneSnapshot,
                        onTileTapped = viewModel::onTileTapped,
                        onNextIdleUnit = viewModel::selectNextIdleUnit,
                        onCycleTileUnit = viewModel::cycleUnitOnSelectedTile,
                        onFocusCoord = viewModel::focusOnCoord,
                        onResetCamera = viewModel::resetCamera,
                        onZoomIn = { viewModel.zoomCamera(true) },
                        onZoomOut = { viewModel.zoomCamera(false) },
                        unitActions = UnitActionCallbacks(
                            onToggleTargetMode = viewModel::toggleTargetMode,
                            onFoundCity = viewModel::orderUnitFoundCity,
                            onWake = viewModel::orderUnitWake,
                            onAutoExplore = viewModel::orderUnitAutoExplore,
                            onAutoWorker = viewModel::orderUnitAutoWorker,
                            onFortify = viewModel::orderUnitFortify,
                            onSentry = viewModel::orderUnitSentry,
                            onHeal = viewModel::orderUnitHeal,
                            onHomeCity = viewModel::orderUnitHomeCity,
                            onUpgrade = viewModel::orderUnitUpgrade,
                            onConvert = viewModel::orderUnitConvert,
                            onAirlift = viewModel::orderUnitAirlift,
                            onJoinCity = viewModel::orderUnitJoinCity,
                            onTradeRoute = viewModel::orderUnitTradeRoute,
                            onMarketplace = viewModel::orderUnitMarketplace,
                            onHelpWonder = viewModel::orderUnitHelpWonder,
                            onBoard = viewModel::orderUnitBoard,
                            onDeboard = viewModel::orderUnitDeboard,
                            onLoadCargo = viewModel::orderUnitLoadCargo,
                            onUnloadCargo = viewModel::orderUnitUnloadCargo,
                            onBuildRoad = viewModel::orderUnitBuildRoad,
                            onBuildIrrigation = viewModel::orderUnitBuildIrrigation,
                            onBuildMine = viewModel::orderUnitBuildMine,
                            onCultivate = viewModel::orderUnitCultivate,
                            onPlant = viewModel::orderUnitPlant,
                            onTransform = viewModel::orderUnitTransform,
                            onBuildFortress = viewModel::orderUnitBuildFortress,
                            onBuildAirbase = viewModel::orderUnitBuildAirbase,
                            onClean = viewModel::orderUnitClean,
                            onPillage = viewModel::orderUnitPillage,
                            onCaptureUnits = viewModel::orderUnitCaptureUnits,
                            onConquerCity = viewModel::orderUnitConquerCity,
                            onOpenSpyDialog = viewModel::openSpyDialogForCurrentOrTarget,
                            onSpyAction = viewModel::orderUnitSpyAction,
                            onDismissSpyDialog = viewModel::dismissSpyDialog,
                            onDisbandUnit = { viewModel.orderUnitDisband(recover = false) },
                            onDisbandRecover = { viewModel.orderUnitDisband(recover = true) }
                        ),
                        onEndTurn = viewModel::endTurn,
                        onOpenCity = { viewModel.openCity(it) },
                        onOpenTech = { viewModel.setSheetFlags(tech = true) },
                        onOpenDiplomacy = { viewModel.setSheetFlags(diplomacy = true) },
                        onOpenConsole = { viewModel.setSheetFlags(console = true) },
                        onOpenRates = { viewModel.setSheetFlags(rates = true) },
                        onOpenMenu = { viewModel.setSheetFlags(menu = true) },
                        onRequestCityNameSuggestion = viewModel::requestCityNameSuggestion
                    )

                    AppRoute.ASSET_VIEWER -> AssetViewerScreen(
                        uiState = uiState,
                        sceneSnapshot = sceneSnapshot,
                        onBack = {
                            val target = if (uiState.game.mapWidth > 0) AppRoute.WORLD_MAP else AppRoute.LOBBY
                            viewModel.navigateTo(target)
                        },
                        onUpdateViewer = viewModel::updateAssetViewer,
                        onResetCamera = viewModel::resetCamera,
                        onZoomIn = { viewModel.zoomCamera(true) },
                        onZoomOut = { viewModel.zoomCamera(false) },
                        onStatsUpdated = viewModel::onRendererStats
                    )
                }

                // Active Sheets & Dialogs
                val openCity = uiState.openCityId?.let { uiState.game.cities[it] }
                if (openCity != null) {
                    CityDialogSheet(
                        city = openCity,
                        game = uiState.game,
                        onDismiss = { viewModel.openCity(null) },
                        onChangeProduction = viewModel::cityChangeProduction,
                        onBuyProduction = viewModel::cityBuyProduction,
                        onToggleWorker = viewModel::cityToggleWorker
                    )
                }

                if (uiState.showTechSheet) {
                    TechTreeSheet(
                        game = uiState.game,
                        onDismiss = { viewModel.setSheetFlags(tech = false) },
                        onSelectTech = viewModel::setTechResearch
                    )
                }

                if (uiState.showDiplomacySheet) {
                    DiplomacySheet(
                        game = uiState.game,
                        onDismiss = { viewModel.setSheetFlags(diplomacy = false) },
                        onSendDiplomacy = viewModel::sendDiplomacy
                    )
                }

                if (uiState.showConsoleSheet) {
                    ServerConsoleSheet(
                        game = uiState.game,
                        serverLogs = uiState.serverLogs,
                        isEmbeddedServerRunning = uiState.isEmbeddedServerRunning,
                        onDismiss = { viewModel.setSheetFlags(console = false) },
                        onSendText = viewModel::sendConsoleOrChat
                    )
                }

                if (uiState.showRatesDialog) {
                    val me = uiState.game.myPlayer
                    RatesDialog(
                        initialTax = me?.taxRate ?: 30,
                        initialScience = me?.scienceRate ?: 60,
                        initialLuxury = me?.luxuryRate ?: 10,
                        onDismiss = { viewModel.setSheetFlags(rates = false) },
                        onApply = viewModel::setTaxRates
                    )
                }

                if (uiState.showGameMenu) {
                    GameMenuDialog(
                        isEmbeddedRunning = uiState.isEmbeddedServerRunning,
                        turn = uiState.game.turn,
                        onDismiss = { viewModel.setSheetFlags(menu = false) },
                        onSaveGame = viewModel::saveCurrentEmbeddedGame,
                        onOpenAssetViewer = { viewModel.navigateTo(AppRoute.ASSET_VIEWER) },
                        onDisconnect = viewModel::disconnectSession
                    )
                }
            }
        }
    }
}
