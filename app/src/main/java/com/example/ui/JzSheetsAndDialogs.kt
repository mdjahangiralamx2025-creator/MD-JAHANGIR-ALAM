package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DeviceProfile
import com.example.model.DeviceProfileCatalog
import com.example.model.ProxyItem
import com.example.model.SheetEntry
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BtnNext
import com.example.ui.theme.BtnSheet
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDock
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyManagerSheet(
    proxies: List<ProxyItem>,
    activeProxy: ProxyItem?,
    proxyEnabled: Boolean,
    lastExitIp: String,
    isCheckingIp: Boolean,
    onDismiss: () -> Unit,
    onImportProxies: (String, Boolean) -> Unit,
    onSelectProxy: (ProxyItem, Boolean) -> Unit,
    onDisableProxy: () -> Unit,
    onTestProxy: (ProxyItem) -> Unit,
    onDeleteProxy: (String) -> Unit,
    onClearAll: () -> Unit,
    onCheckCurrentIp: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var proxyInput by remember { mutableStateOf("") }
    var replaceMode by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDock
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Proxy & IP Manager", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (proxyEnabled && activeProxy != null) {
                            "Active: ${activeProxy.displayAddress}"
                        } else {
                            "Direct connection (No proxy active)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (proxyEnabled) EmeraldLive else TextSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_proxy_sheet")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Current Exit IP", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Text(
                            text = if (isCheckingIp) "Checking..." else lastExitIp.ifBlank { "Tap Check IP to verify" },
                            style = MaterialTheme.typography.titleSmall,
                            color = CyanPrimary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (proxyEnabled) {
                            OutlinedButton(
                                onClick = onDisableProxy,
                                modifier = Modifier.testTag("disable_proxy_btn")
                            ) {
                                Text("Turn OFF")
                            }
                        }
                        Button(
                            onClick = onCheckCurrentIp,
                            enabled = !isCheckingIp,
                            modifier = Modifier.testTag("check_ip_inside_proxy_btn")
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Check IP")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = proxyInput,
                onValueChange = { proxyInput = it },
                label = { Text("Paste Proxy List (1 per line)") },
                placeholder = { Text("ip:port\nip:port:user:pass\nsocks5://user:pass@ip:port") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("proxy_bulk_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = replaceMode, onCheckedChange = { replaceMode = it })
                    Spacer(Modifier.width(6.dp))
                    Text("Replace old", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        onImportProxies(proxyInput, replaceMode)
                        proxyInput = ""
                    },
                    enabled = proxyInput.isNotBlank(),
                    modifier = Modifier.testTag("add_proxies_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Proxies")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Saved Proxies (${proxies.size})",
                    style = MaterialTheme.typography.titleSmall
                )
                if (proxies.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear All", color = CrimsonDanger)
                    }
                }
            }

            if (proxies.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceCard, RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No proxies saved yet. Add HTTP/HTTPS/SOCKS5 proxies above so each session uses a different IP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(proxies, key = { it.id }) { item ->
                        val isSelected = activeProxy?.id == item.id && proxyEnabled
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) SurfaceElevated else SurfaceCard
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) CyanPrimary else BorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProxy(item, true) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.scheme.label} • ${item.host}:${item.port}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) CyanPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    val metaParts = buildList {
                                        if (item.hasAuth) add("Auth: ${item.username}")
                                        if (item.lastTestedIp.isNotBlank()) add("IP: ${item.lastTestedIp}")
                                        if (item.lastLatencyMs != null) add("${item.lastLatencyMs}ms")
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                if (item.isAlive == true) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Working",
                                        tint = EmeraldLive,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (item.isAlive == false) {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = "Failed",
                                        tint = CrimsonDanger,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onTestProxy(item) }) {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = "Test proxy", tint = CyanPrimary)
                                }
                                IconButton(onClick = { onDeleteProxy(item.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete proxy", tint = TextMuted)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceAndIdentitySheet(
    selectedDevice: DeviceProfile,
    customUserAgent: String,
    fingerprintShield: Boolean,
    autoRotateOnNext: Boolean,
    softwareRenderMode: Boolean,
    sessionNumber: Int,
    virtualMac: String,
    deviceSerial: String,
    onDismiss: () -> Unit,
    onSelectDevice: (String, String?) -> Unit,
    onToggleShield: (Boolean) -> Unit,
    onToggleAutoRotate: (Boolean) -> Unit,
    onToggleSoftwareRender: (Boolean) -> Unit,
    onSelectSession: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customUaText by remember(customUserAgent) { mutableStateOf(customUserAgent) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDock
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Device, Profile & Shield", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Virtual MAC: $virtualMac • ID: $deviceSerial",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPrimary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldLive)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Anti-Correlation & WebRTC Shield", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Masks webdriver, randomizes canvas noise & blocks WebRTC IP leaks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(checked = fingerprintShield, onCheckedChange = onToggleShield)
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Rotate Device & Proxy on Next", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Switches device profile and next proxy whenever you tap Next",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(checked = autoRotateOnNext, onCheckedChange = onToggleAutoRotate)
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Emulator Black-Screen Fix", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Use software rendering on MuMu / BlueStacks if pages appear black",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(checked = softwareRenderMode, onCheckedChange = onToggleSoftwareRender)
                    }
                }
            }

            Text("Isolated Cookie Session Profile (S1 - S8)", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..6).forEach { num ->
                    FilterChip(
                        selected = sessionNumber == num,
                        onClick = { onSelectSession(num) },
                        label = { Text("S$num") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text("Select Device Profile", style = MaterialTheme.typography.titleSmall)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(DeviceProfileCatalog.presets, key = { it.id }) { preset ->
                    val active = selectedDevice.id == preset.id
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (active) SurfaceElevated else SurfaceCard
                        ),
                        border = BorderStroke(1.dp, if (active) CyanPrimary else BorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDevice(preset.id, null) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = if (active) CyanPrimary else TextSecondary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(preset.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${preset.osBadge} • ${preset.screenWidth}x${preset.screenHeight} • ${preset.deviceMemoryGb}GB RAM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            if (active) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = CyanPrimary)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customUaText,
                    onValueChange = { customUaText = it },
                    label = { Text("Custom User-Agent (Optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSelectDevice("custom", customUaText.trim()) },
                    enabled = customUaText.isNotBlank()
                ) {
                    Text("Apply")
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionSheetModal(
    uiState: BrowserUiState,
    onDismiss: () -> Unit,
    onSaveEntry: (String, String, String, String) -> Unit,
    onCopyText: (String, String) -> Unit,
    onRestoreCookies: (SheetEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit,
    onExportCsv: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fullName by remember(uiState.lastGeneratedName) { mutableStateOf(uiState.lastGeneratedName) }
    var username by remember(uiState.lastGeneratedUser) { mutableStateOf(uiState.lastGeneratedUser) }
    var status by remember { mutableStateOf("Live") }
    var note by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDock
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("JZ Pro Session Sheet", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${uiState.sheetEntries.size} saved record(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onExportCsv,
                        enabled = uiState.sheetEntries.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = BtnSheet),
                        modifier = Modifier.testTag("export_csv_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Save Current Session #${uiState.sessionNumber}", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Password / Note") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        listOf("Live", "Check").forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onSaveEntry(fullName, username, status, note)
                            note = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_to_sheet_confirm_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = BtnNext)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Cookies & Session to Sheet", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (uiState.sheetEntries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved Records", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = onClearAll) {
                        Text("Clear Sheet", color = CrimsonDanger)
                    }
                }
            }

            if (uiState.sheetEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceCard, RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No entries yet. Save your active Instagram session above and export as CSV anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.sheetEntries, key = { it.id }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.sessionLabel} • ${item.username.ifBlank { item.fullName.ifBlank { "Unnamed" } }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = CyanPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = item.status,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.status == "Live") EmeraldLive else AmberWarn
                                    )
                                }
                                Text(
                                    text = "${item.deviceName} • ${item.proxyUsed}${if (item.exitIp.isNotBlank()) " (${item.exitIp})" else ""} • ${dateFmt.format(Date(item.createdAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.note.isNotBlank()) {
                                    Text(
                                        text = "Note: ${item.note}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            val rowText = "${item.username}|${item.note}|${item.cookies}"
                                            onCopyText("Sheet Row", rowText)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy All")
                                    }
                                    if (item.cookies.isNotBlank()) {
                                        TextButton(
                                            onClick = { onRestoreCookies(item) }
                                        ) {
                                            Text("Login", color = EmeraldLive)
                                        }
                                        TextButton(
                                            onClick = { onCopyText("Cookies", item.cookies) }
                                        ) {
                                            Text("Cookies")
                                        }
                                    }
                                    IconButton(onClick = { onDeleteEntry(item.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete row", tint = TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
