package nl.sajansen.obsscenetimer.gui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import nl.sajansen.obsscenetimer.AppState
import nl.sajansen.obsscenetimer.config.Config
import nl.sajansen.obsscenetimer.gui.components.AppTooltip
import nl.sajansen.obsscenetimer.objects.websocketScanner.ScanResult
import nl.sajansen.obsscenetimer.objects.websocketScanner.WebsocketScanner
import nl.sajansen.obsscenetimer.obs.OBSClient
import nl.sajansen.obsscenetimer.themes.LocalAppThemeColors
import org.slf4j.LoggerFactory

data class WebsocketScannerUiState(
    val status: String = "",
    val results: List<ScanResult> = emptyList(),
    val selectedIndex: Int? = null,
    val isScanning: Boolean = false,
    val noSelectionError: Boolean = false,
) {
    fun selectedAddress(): String? {
        val index = selectedIndex ?: return null
        val item = results.getOrNull(index) ?: return null
        return "ws://${item.ip}:${item.port}"
    }
}

class WebsocketScannerController(
    initialState: WebsocketScannerUiState = WebsocketScannerUiState(),
) {
    private val logger = LoggerFactory.getLogger(WebsocketScannerController::class.java.name)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var scanJob: Job? = null

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<WebsocketScannerUiState> = _state.asStateFlow()

    fun startScan(timeoutMs: Int, port: Int = Config.obsPort) {
        if (_state.value.isScanning) return

        _state.update {
            it.copy(
                status = "Starting scan...",
                results = emptyList(),
                selectedIndex = null,
                isScanning = true,
                noSelectionError = false,
            )
        }

        scanJob = scope.launch {
            try {
                val scanner = WebsocketScanner(
                    onStatus = { statusText ->
                        _state.update { it.copy(status = statusText) }
                    },
                    onResult = { scanResult ->
                        _state.update { it.copy(results = it.results + scanResult) }
                    },
                    timeout = timeoutMs,
                    port = port,
                )
                scanner.scan()
                _state.update { it.copy(status = "Scan finished", isScanning = false) }
            } catch (e: CancellationException) {
                logger.info("Network scan cancelled")
                _state.update { it.copy(status = "Scan stopped", isScanning = false) }
                throw e
            } catch (t: Throwable) {
                logger.warn("Network scan interrupted or failed: ${t.localizedMessage}")
                _state.update { it.copy(status = "Scan stopped", isScanning = false) }
            }
        }
    }

    fun selectRow(index: Int) {
        _state.update { it.copy(selectedIndex = index, noSelectionError = false) }
    }

    fun dismissNoSelectionError() {
        _state.update { it.copy(noSelectionError = false) }
    }

    fun saveSelection(): Boolean {
        val newAddress = _state.value.selectedAddress()
        if (newAddress.isNullOrEmpty()) {
            logger.info("No valid value selected")
            _state.update { it.copy(noSelectionError = true) }
            return false
        }

        logger.info("Saving new obsAddress: $newAddress")
        Config.obsHost = newAddress.substringAfter("://").substringBeforeLast(":")
        val obsPort = newAddress.substringAfterLast(":")
        if (obsPort == Config.obsHost) {
            Config.obsPort = 4455
        } else {
            Config.obsPort = obsPort.toIntOrNull() ?: 4455
        }
        Config.save()
        AppState.refreshOBSStatus()
        OBSClient.restart()
        return true
    }

    fun cancel() {
        scanJob?.cancel()
        scope.cancel()
    }
}

@Composable
fun WebsocketScannerDialog(
    onClose: () -> Unit,
) {
    val controller = remember { WebsocketScannerController() }
    val state by controller.state.collectAsState()

    DisposableEffect(Unit) {
        onDispose { controller.cancel() }
    }

    ThemedDialogWindow(
        onCloseRequest = onClose,
        size = DpSize(640.dp, 540.dp),
        title = "Network Scanner",
    ) {
        WebsocketScannerDialogContent(
            state = state,
            onStartScan = controller::startScan,
            onSelectRow = controller::selectRow,
            onSave = {
                if (controller.saveSelection()) {
                    onClose()
                }
            },
            onCancel = onClose,
            onDismissNoSelectionError = controller::dismissNoSelectionError,
            initialPort = Config.obsPort,
        )
    }
}

@Composable
fun WebsocketScannerDialogContent(
    state: WebsocketScannerUiState,
    onStartScan: (timeoutMs: Int, port: Int) -> Unit,
    onSelectRow: (Int) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDismissNoSelectionError: () -> Unit,
    initialPort: Int = 4455,
) {
    val appColors = LocalAppThemeColors.current
    var timeoutText by remember { mutableStateOf("200") }
    var portText by remember(initialPort) { mutableStateOf(initialPort.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(16.dp),
    ) {
        Text(
            text = "Websocket scanner",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = appColors.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Click scan to scan the local network for any open OBS websockets. " +
                    "The scanner will scan all available local subnets (10.*.*.*, 172.16-31.*.*, 192.168.*.*) on the target port.",
            fontSize = 13.sp,
            color = appColors.mutedText,
        )

        Spacer(Modifier.height(12.dp))

        // Table
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(appColors.surface)
                .border(1.dp, appColors.border.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(appColors.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    "Name",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = appColors.onSurface,
                    modifier = Modifier.weight(1.4f)
                )
                Text(
                    "Address",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = appColors.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "Port",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = appColors.onSurface,
                    modifier = Modifier.weight(0.6f)
                )
            }
            HorizontalDivider(color = appColors.border.copy(alpha = 0.4f))

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(state.results) { index, result ->
                    val isSelected = index == state.selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) appColors.selectionBackground else Color.Transparent)
                            .clickable { onSelectRow(index) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            result.hostName ?: "",
                            fontSize = 13.sp,
                            color = appColors.onSurface,
                            modifier = Modifier.weight(1.4f)
                        )
                        Text(result.ip, fontSize = 13.sp, color = appColors.onSurface, modifier = Modifier.weight(1f))
                        Text(
                            result.port.toString(),
                            fontSize = 13.sp,
                            color = appColors.onSurface,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    HorizontalDivider(color = appColors.border.copy(alpha = 0.2f))
                }
            }
        }

        if (state.noSelectionError) {
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                modifier = Modifier.fillMaxWidth().clickable { onDismissNoSelectionError() },
            ) {
                Text(
                    text = "No value selected to save. Please select a table row and try Save again, or use Cancel to exit.",
                    fontSize = 12.sp,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = state.status,
                fontSize = 12.sp,
                color = appColors.mutedText,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppTooltip(text = "Target OBS WebSocket port to scan") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Port:", fontSize = 12.sp, color = appColors.onSurface)
                        Spacer(Modifier.width(6.dp))
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it },
                            singleLine = true,
                            enabled = !state.isScanning,
                            modifier = Modifier.width(80.dp).testTag("scanner_port_input"),
                        )
                    }
                }

                AppTooltip(text = "Adjust this value to increase the port scanning timeout if you are on a slow network") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Timeout (ms):", fontSize = 12.sp, color = appColors.onSurface)
                        Spacer(Modifier.width(6.dp))
                        OutlinedTextField(
                            value = timeoutText,
                            onValueChange = { timeoutText = it },
                            singleLine = true,
                            enabled = !state.isScanning,
                            modifier = Modifier.width(80.dp).testTag("scanner_timeout_input"),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            Button(
                onClick = {
                    val timeout = (timeoutText.toIntOrNull() ?: 200).coerceAtLeast(1)
                    val port = (portText.toIntOrNull() ?: initialPort).coerceIn(1, 65535)
                    onStartScan(timeout, port)
                },
                enabled = !state.isScanning,
            ) {
                Text(if (state.isScanning) "Scanning..." else "Scan")
            }
            Button(onClick = onSave) {
                Text("Save")
            }
            OutlinedButton(onClick = onCancel) {
                Text("Cancel")
            }
        }
    }
}
