package com.example.freeciv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.freeciv.model.ClientGameState
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.YieldGoldColor
import com.example.ui.theme.YieldScienceBlue
import com.example.ui.theme.YieldShieldAmber
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerConsoleSheet(
    game: ClientGameState,
    serverLogs: List<String>,
    isEmbeddedServerRunning: Boolean,
    onDismiss: () -> Unit,
    onSendText: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember { mutableStateOf("") }

    val combinedFeed = buildList {
        game.messages.takeLast(30).forEach { msg ->
            add("[T${msg.turn}] ${msg.text}")
        }
        if (isEmbeddedServerRunning) {
            serverLogs.takeLast(40).forEach { log ->
                add("[srv] $log")
            }
        }
    }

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
                title = "Messages & Console",
                subtitle = if (isEmbeddedServerRunning) "Local Freeciv 3.2.7 Server Active" else "Server Chat & Commands",
                icon = Icons.Default.Terminal,
                trailing = {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_console_sheet_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Console", tint = Color(0xFFFFF8EC))
                    }
                }
            )

            Spacer(Modifier.height(10.dp))

            MarbleTabletCard(
                modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 360.dp),
                contentPadding = PaddingValues(10.dp)
            ) {
                if (combinedFeed.isEmpty()) {
                    Text(
                        "No messages or server logs yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(combinedFeed) { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (line.startsWith("[srv]")) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Chat or /command (e.g. /list, /help)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("console_input")
                )
                ImperialCrimsonButton(
                    text = "Send",
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendText(inputText.trim())
                            inputText = ""
                        }
                    },
                    icon = Icons.AutoMirrored.Filled.Send,
                    enabled = inputText.isNotBlank(),
                    modifier = Modifier.testTag("console_send_button")
                )
            }
        }
    }
}

@Composable
fun RatesDialog(
    initialTax: Int,
    initialScience: Int,
    initialLuxury: Int,
    onDismiss: () -> Unit,
    onApply: (Int, Int, Int) -> Unit
) {
    var tax by remember { mutableIntStateOf(initialTax) }
    var science by remember { mutableIntStateOf(initialScience) }
    val luxury = (100 - tax - science).coerceIn(0, 100)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Default.Tune, contentDescription = null, tint = TyrianCrimson) },
        title = { Text("Tax Rates", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tax: $tax%", style = MaterialTheme.typography.labelLarge, color = YieldGoldColor, fontWeight = FontWeight.Bold)
                Slider(
                    value = (tax / 10).toFloat(),
                    onValueChange = { v ->
                        val nextTax = (v.roundToInt() * 10).coerceIn(0, 100)
                        tax = nextTax
                        if (tax + science > 100) science = 100 - tax
                    },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = YieldGoldColor),
                    modifier = Modifier.testTag("rates_tax_slider")
                )

                Text("Science: $science%", style = MaterialTheme.typography.labelLarge, color = YieldScienceBlue, fontWeight = FontWeight.Bold)
                Slider(
                    value = (science / 10).toFloat(),
                    onValueChange = { v ->
                        val nextSci = (v.roundToInt() * 10).coerceIn(0, 100 - tax)
                        science = nextSci
                    },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = YieldScienceBlue),
                    modifier = Modifier.testTag("rates_science_slider")
                )

                Text("Luxury: $luxury%", style = MaterialTheme.typography.labelLarge, color = YieldShieldAmber, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            ImperialCrimsonButton(
                text = "Apply",
                onClick = { onApply(tax, science, luxury) },
                modifier = Modifier.testTag("apply_rates_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("cancel_rates_button")) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun FoundCityDialog(
    defaultName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(defaultName) }
    var hasUserEdited by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(defaultName) {
        if (!hasUserEdited && defaultName.isNotBlank()) {
            name = defaultName
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = { Icon(Icons.Default.AccountBalance, contentDescription = null, tint = TyrianCrimson) },
        title = { Text("Found New City", style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    hasUserEdited = true
                    name = it
                },
                label = { Text("City Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("found_city_name_input")
            )
        },
        confirmButton = {
            ImperialCrimsonButton(
                text = "Found City",
                onClick = { onConfirm(name) },
                modifier = Modifier.testTag("confirm_found_city_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("cancel_found_city_button")) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun GameMenuDialog(
    isEmbeddedRunning: Boolean,
    turn: Int,
    onDismiss: () -> Unit,
    onSaveGame: (String) -> Unit,
    onOpenAssetViewer: () -> Unit,
    onDisconnect: () -> Unit
) {
    var saveTitle by remember { mutableStateOf("Freeciv Turn $turn") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Game Menu", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isEmbeddedRunning) {
                    OutlinedTextField(
                        value = saveTitle,
                        onValueChange = { saveTitle = it },
                        label = { Text("Save Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("save_title_input")
                    )
                    ImperialCrimsonButton(
                        text = "Save Game",
                        onClick = {
                            onSaveGame(saveTitle)
                            onDismiss()
                        },
                        icon = Icons.Default.Save,
                        modifier = Modifier.fillMaxWidth().testTag("menu_save_game_button")
                    )
                }
                MarbleOutlineButton(
                    text = "Open 3D Asset Viewer",
                    onClick = {
                        onDismiss()
                        onOpenAssetViewer()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("menu_open_codex_button")
                )
                MarbleOutlineButton(
                    text = "Disconnect",
                    onClick = {
                        onDismiss()
                        onDisconnect()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("menu_disconnect_button")
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("close_game_menu_button")) {
                Text("Resume")
            }
        }
    )
}
