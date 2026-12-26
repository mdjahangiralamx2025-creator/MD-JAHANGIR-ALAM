package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.R
import com.example.model.CookieInputParser
import com.example.model.CookieSiteTarget
import com.example.model.DeviceProfileCatalog
import com.example.model.ProxyItem
import com.example.model.ProxyParser
import com.example.model.ProxyScheme
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BtnProxyOn
import com.example.ui.theme.BtnSheet
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDock
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyManagerSheet(
    proxies: List<ProxyItem>,
    activeProxy: ProxyItem?,
    proxyEnabled: Boolean,
    isValidatingProxy: Boolean,
    proxyValidationError: String?,
    lastExitIp: String,
    isCheckingIp: Boolean,
    autoRotateProxyOnDelete: Boolean,
    onToggleAutoRotateProxy: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onVerifyAndStart: (ProxyScheme, String, String, String, String) -> Unit,
    onImportBulkProxies: (String, Boolean) -> Unit,
    onSelectAndStartProxy: (ProxyItem) -> Unit,
    onDisableProxy: () -> Unit,
    onDeleteProxy: (String) -> Unit,
    onClearAll: () -> Unit,
    onCheckCurrentIp: () -> Unit,
    onClearError: () -> Unit,
    onCancelValidation: () -> Unit,
    onForceConnect: (ProxyScheme, String, String, String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var scheme by remember(activeProxy) { mutableStateOf(activeProxy?.scheme ?: ProxyScheme.HTTP) }
    var host by remember(activeProxy) { mutableStateOf(activeProxy?.host ?: "") }
    var port by remember(activeProxy) { mutableStateOf(activeProxy?.port?.toString() ?: "") }
    var username by remember(activeProxy) { mutableStateOf(activeProxy?.username ?: "") }
    var password by remember(activeProxy) { mutableStateOf(activeProxy?.password ?: "") }

    var showBulkBox by remember { mutableStateOf(false) }
    var bulkInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDock
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            "Direct / VPN Mode (Proxy OFF)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (proxyEnabled) EmeraldLive else TextSecondary
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_proxy_sheet")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            // Current Exit IP Banner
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (proxyEnabled) "Verified Proxy IP" else "Current Device / VPN IP",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = if (isCheckingIp) "Checking..." else lastExitIp.ifBlank { "Tap Check IP" },
                                style = MaterialTheme.typography.titleSmall,
                                color = CyanPrimary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    if (proxies.size >= 2) {
                        HorizontalDivider(color = BorderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Rotate Proxy on Delete", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Switches to another saved proxy automatically when you clear data",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = autoRotateProxyOnDelete,
                                onCheckedChange = onToggleAutoRotateProxy
                            )
                        }
                    }
                }
            }

            // Validation Error Banner
            if (!proxyValidationError.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonDanger.copy(alpha = 0.16f)),
                    border = BorderStroke(1.dp, CrimsonDanger)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CrimsonDanger
                        )
                        Text(
                            text = proxyValidationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearError) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Protocol Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProxyScheme.entries.forEach { item ->
                    FilterChip(
                        selected = scheme == item,
                        onClick = { scheme = item; onClearError() },
                        label = { Text(item.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { typed ->
                        val parsed = if (typed.contains(":") || typed.contains("@") || typed.contains(" ")) {
                            ProxyParser.parseSingle(typed.trim(), scheme)
                        } else null
                        if (parsed != null) {
                            scheme = parsed.scheme
                            host = parsed.host
                            port = parsed.port.toString()
                            if (parsed.username.isNotBlank()) username = parsed.username
                            if (parsed.password.isNotBlank()) password = parsed.password
                        } else {
                            host = typed
                        }
                        onClearError()
                    },
                    label = { Text("Server / Host (or paste host:port:user:pass)") },
                    singleLine = true,
                    trailingIcon = if (host.isNotEmpty()) {
                        {
                            IconButton(onClick = { host = ""; onClearError() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear host", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .weight(2f)
                        .testTag("proxy_host_input")
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it.filter { ch -> ch.isDigit() }; onClearError() },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    trailingIcon = if (port.isNotEmpty()) {
                        {
                            IconButton(onClick = { port = ""; onClearError() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear port", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("proxy_port_input")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; onClearError() },
                    label = { Text("Username") },
                    singleLine = true,
                    trailingIcon = if (username.isNotEmpty()) {
                        {
                            IconButton(onClick = { username = ""; onClearError() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear username", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("proxy_user_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; onClearError() },
                    label = { Text("Password") },
                    singleLine = true,
                    trailingIcon = if (password.isNotEmpty()) {
                        {
                            IconButton(onClick = { password = ""; onClearError() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear password", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("proxy_pass_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onVerifyAndStart(scheme, host, port, username, password) },
                    enabled = !isValidatingProxy,
                    colors = ButtonDefaults.buttonColors(containerColor = BtnProxyOn),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("verify_start_proxy_btn")
                ) {
                    if (isValidatingProxy) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Testing Proxy...")
                    } else {
                        Icon(Icons.Rounded.VpnLock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Verify & Start Proxy", fontWeight = FontWeight.Bold)
                    }
                }
                if (isValidatingProxy) {
                    OutlinedButton(
                        onClick = onCancelValidation,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_proxy_test_btn")
                    ) {
                        Text("Cancel")
                    }
                }
            }

            if (!proxyValidationError.isNullOrBlank() && host.isNotBlank() && port.isNotBlank() && !isValidatingProxy) {
                OutlinedButton(
                    onClick = { onForceConnect(scheme, host, port, username, password) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("force_connect_proxy_btn")
                ) {
                    Text("Connect Without Testing (Force ON)")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { showBulkBox = !showBulkBox }) {
                    Text(if (showBulkBox) "Hide Bulk Paste" else "+ Paste Bulk Proxy List")
                }
                if (proxies.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear Saved (${proxies.size})", color = CrimsonDanger)
                    }
                }
            }

            if (showBulkBox) {
                OutlinedTextField(
                    value = bulkInput,
                    onValueChange = { bulkInput = it },
                    label = { Text("Bulk Paste (1 per line)") },
                    placeholder = { Text("http://user:pass@host:port\nhost:port:user:pass") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onImportBulkProxies(bulkInput, false)
                        bulkInput = ""
                        showBulkBox = false
                    },
                    enabled = bulkInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Bulk List")
                }
            }

            if (proxies.isNotEmpty()) {
                Text("Saved Proxies (Tap to Verify & Connect)", style = MaterialTheme.typography.titleSmall)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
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
                                if (isSelected) EmeraldLive else BorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isValidatingProxy) { onSelectAndStartProxy(item) }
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
                                        color = if (isSelected) EmeraldLive else MaterialTheme.colorScheme.onSurface
                                    )
                                    val metaParts = buildList {
                                        if (item.hasAuth) add("Auth: ${item.username.take(16)}")
                                        if (item.lastTestedIp.isNotBlank()) add("IP: ${item.lastTestedIp}")
                                        if (item.lastLatencyMs != null) add("${item.lastLatencyMs}ms")
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (item.isAlive == true) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Alive",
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
                                IconButton(
                                    onClick = { onSelectAndStartProxy(item) },
                                    enabled = !isValidatingProxy
                                ) {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = "Verify & Connect", tint = CyanPrimary)
                                }
                                IconButton(onClick = { onDeleteProxy(item.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = TextMuted)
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
    uiState: BrowserUiState,
    onDismiss: () -> Unit,
    onSelectBrowser: (String, String?) -> Unit,
    onSelectPhone: (String) -> Unit,
    onSelectRandomPhone: () -> Unit,
    onToggleNativeStealth: (Boolean) -> Unit,
    onToggleShield: (Boolean) -> Unit,
    onToggleAutoMacOnDelete: (Boolean) -> Unit,
    onToggleAutoMac10s: (Boolean) -> Unit,
    onToggleSoftwareRender: (Boolean) -> Unit,
    onSelectSession: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customUaText by remember(uiState.customUserAgent) { mutableStateOf(uiState.customUserAgent) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDock
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Settings • v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        "MAC: ${uiState.virtualIdentity.virtualMac} • ${uiState.virtualIdentity.deviceSerial}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanPrimary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            val activeBrowser = remember(uiState.selectedBrowserId) {
                DeviceProfileCatalog.findBrowser(uiState.selectedBrowserId)
            }
            val activePhone = remember(uiState.selectedPhoneId) {
                DeviceProfileCatalog.findPhone(uiState.selectedPhoneId)
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(activeBrowser.logoRes),
                            contentDescription = activeBrowser.name,
                            modifier = Modifier.size(26.dp)
                        )
                        Image(
                            painter = painterResource(activePhone.logoRes),
                            contentDescription = activePhone.name,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (uiState.selectedDevice.isCustom) {
                                    "Active: Custom User-Agent"
                                } else {
                                    "${activeBrowser.name} • ${activePhone.shortName}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = CyanPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activePhone.modelCode} • ${activePhone.osLabel} • ${if (uiState.desktopMode) "Desktop ${uiState.desktopZoomPercent}%" else "Mobile ${uiState.mobileZoomPercent}%"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldLive,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = if (uiState.desktopMode) uiState.selectedDevice.desktopUserAgent else uiState.selectedDevice.mobileUserAgent,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = CyanPrimary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Real Device Stealth (Anti-Ban)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Matches your real phone profile with zero JS hooks (best for Instagram)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = uiState.nativeStealthMode,
                            onCheckedChange = onToggleNativeStealth
                        )
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldLive)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Anti-Detection & WebRTC Shield", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Masks automation and blocks WebRTC IP leaks on proxies",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(checked = uiState.fingerprintShield, onCheckedChange = onToggleShield)
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto New MAC on Delete", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Generates new MAC, Serial & Canvas ID every time you click Delete",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(checked = uiState.autoMacOnDeleteEnabled, onCheckedChange = onToggleAutoMacOnDelete)
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto MAC Timer (Every 10s)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Optional background MAC/Canvas ID rotation every 10 seconds",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(checked = uiState.autoMac10sEnabled, onCheckedChange = onToggleAutoMac10s)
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
                                "Enable if MuMu / BlueStacks renders blank pages",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(checked = uiState.softwareRenderMode, onCheckedChange = onToggleSoftwareRender)
                    }
                }
            }

            Text("Session Label (S1 - S6)", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..6).forEach { num ->
                    FilterChip(
                        selected = uiState.sessionNumber == num,
                        onClick = { onSelectSession(num) },
                        label = { Text("S$num") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 10 Real Flagship Phone Models with Brand Logos + Model/OS Details + Random Phone Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Select Phone (${DeviceProfileCatalog.phones.size} Models)",
                    style = MaterialTheme.typography.titleSmall
                )
                Button(
                    onClick = onSelectRandomPhone,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BtnSheet),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("random_phone_btn")
                ) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Random Phone", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            val phoneRows = remember { DeviceProfileCatalog.phones.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                phoneRows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { phone ->
                            val selected = uiState.selectedPhoneId == phone.id
                            Surface(
                                color = if (selected) SurfaceElevated else SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) EmeraldLive else BorderSubtle
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clickable { onSelectPhone(phone.id) }
                                    .testTag("phone_btn_${phone.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Image(
                                        painter = painterResource(phone.logoRes),
                                        contentDescription = phone.name,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = phone.shortName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) EmeraldLive else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${phone.modelCode} • ${phone.osLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.5.sp,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (uiState.selectedBrowserId == "custom" && uiState.customUserAgent.isNotBlank()) {
                Text(
                    text = "Active: Custom User-Agent (tap any preset above to switch back)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanPrimary
                )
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
                    placeholder = {
                        Text(
                            "Paste Mozilla/5.0 ... User-Agent",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        if (customUaText.isNotEmpty()) {
                            IconButton(onClick = { customUaText = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear User-Agent")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val cleaned = customUaText.trim()
                            if (cleaned.isNotEmpty()) {
                                onSelectBrowser("custom", cleaned)
                                onDismiss()
                            }
                        }
                    ),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val cleaned = customUaText.trim()
                        if (cleaned.isNotEmpty()) {
                            onSelectBrowser("custom", cleaned)
                            onDismiss()
                        }
                    },
                    enabled = customUaText.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("apply_custom_ua_btn")
                ) {
                    Text("Apply")
                }
            }
            HorizontalDivider(color = BorderSubtle)

            // Dual Built-in Browser Switcher at bottom of Settings
            Text("Browser", style = MaterialTheme.typography.titleSmall)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isFirefoxSelected = uiState.selectedBrowserId == "firefox"
                val isChromeSelected = !isFirefoxSelected && uiState.selectedBrowserId != "custom"

                // Chrome
                Surface(
                    color = if (isChromeSelected) CyanPrimary.copy(alpha = 0.10f) else SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (isChromeSelected) 1.5.dp else 1.dp,
                        if (isChromeSelected) CyanPrimary else BorderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable {
                            onSelectBrowser("chrome", null)
                            onDismiss()
                        }
                        .testTag("browser_engine_card_chrome")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = isChromeSelected,
                            onClick = {
                                onSelectBrowser("chrome", null)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = CyanPrimary)
                        )
                        Image(
                            painter = painterResource(R.drawable.ic_browser_chrome),
                            contentDescription = "Chrome",
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Chrome",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Built-in Browser",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (isChromeSelected) {
                            Surface(
                                color = CyanPrimary.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.8.dp, CyanPrimary.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CyanPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Firefox
                Surface(
                    color = if (isFirefoxSelected) CoralAccent.copy(alpha = 0.10f) else SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (isFirefoxSelected) 1.5.dp else 1.dp,
                        if (isFirefoxSelected) CoralAccent else BorderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable {
                            onSelectBrowser("firefox", null)
                            onDismiss()
                        }
                        .testTag("browser_engine_card_firefox")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadioButton(
                            selected = isFirefoxSelected,
                            onClick = {
                                onSelectBrowser("firefox", null)
                                onDismiss()
                            },
                            colors = RadioButtonDefaults.colors(selectedColor = CoralAccent)
                        )
                        Image(
                            painter = painterResource(R.drawable.ic_browser_firefox),
                            contentDescription = "Firefox",
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Firefox",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Built-in Browser",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (isFirefoxSelected) {
                            Surface(
                                color = CoralAccent.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.8.dp, CoralAccent.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = "Active",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CoralAccent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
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
fun CookiesLoginModal(
    currentSiteLabel: String,
    onDismiss: () -> Unit,
    onReadClipboard: () -> String,
    onLoginCookies: (String, CookieSiteTarget) -> Unit,
    onCopyActiveCookies: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var cookiesText by remember { mutableStateOf("") }
    var selectedTarget by remember { mutableStateOf(CookieSiteTarget.AUTO) }
    val parsedSet = remember(cookiesText) { CookieInputParser.parseRich(cookiesText) }
    val parsedMap = parsedSet.cookieMap
    val hasIgSession = !parsedMap["sessionid"].isNullOrBlank()
    val fbUid = parsedMap["c_user"].orEmpty().ifBlank { parsedMap["i_user"].orEmpty() }
    val hasFbSession = fbUid.isNotBlank() && !parsedMap["xs"].isNullOrBlank()

    val effectiveTarget = if (selectedTarget == CookieSiteTarget.AUTO) {
        parsedSet.detectedTarget
    } else {
        selectedTarget
    }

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = EmeraldLive)
                    Column {
                        Text("Cookies Login (All Sites)", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Paste Instagram, Facebook, or any site cookies (header or JSON)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            val normalizedHost = currentSiteLabel.trim().lowercase()
            val showCurrentSiteChip = normalizedHost.isNotBlank() &&
                !normalizedHost.contains("instagram") &&
                !normalizedHost.contains("facebook") &&
                !normalizedHost.contains("fb.com")
            val availableTargets = remember(showCurrentSiteChip) {
                if (showCurrentSiteChip) {
                    listOf(
                        CookieSiteTarget.AUTO,
                        CookieSiteTarget.INSTAGRAM,
                        CookieSiteTarget.FACEBOOK,
                        CookieSiteTarget.CURRENT_SITE
                    )
                } else {
                    listOf(
                        CookieSiteTarget.AUTO,
                        CookieSiteTarget.INSTAGRAM,
                        CookieSiteTarget.FACEBOOK
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableTargets.forEach { target ->
                    val isSelected = selectedTarget == target
                    val label = if (target == CookieSiteTarget.CURRENT_SITE) {
                        currentSiteLabel.removePrefix("www.").take(12)
                    } else {
                        target.label
                    }
                    Surface(
                        color = if (isSelected) CyanPrimary.copy(alpha = 0.2f) else SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.4.dp else 1.dp,
                            color = if (isSelected) CyanPrimary else BorderSubtle
                        ),
                        modifier = Modifier
                            .weight(if (target == CookieSiteTarget.AUTO) 0.78f else 1.11f)
                            .heightIn(min = 48.dp)
                            .clickable { selectedTarget = target }
                            .testTag("cookie_target_${target.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) CyanPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = cookiesText,
                onValueChange = { cookiesText = it },
                label = { Text("Paste Cookies (IG / FB / Any Site)") },
                placeholder = { Text("c_user=...; xs=...;  OR  sessionid=...; csrftoken=...;  OR  [{...}]") },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cookies_login_input")
            )

            if (parsedMap.isNotEmpty()) {
                val statusText = when {
                    hasFbSession -> "FB Ready • UID: $fbUid (${parsedMap.size})"
                    hasIgSession -> "IG Ready • sessionid (${parsedMap.size})"
                    parsedSet.customDomain.isNotBlank() -> "${parsedSet.customDomain} • ${parsedMap.size} cookies"
                    else -> "${parsedMap.size} cookies parsed (${effectiveTarget.label})"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasFbSession || hasIgSession) EmeraldLive else CyanPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "Auto-detects FB, IG, or JSON domains",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCopyActiveCookies,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("copy_active_cookies_modal_btn")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = { cookiesText = onReadClipboard() },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("paste_cookies_btn")
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Paste")
                }
                if (cookiesText.isNotEmpty()) {
                    TextButton(onClick = { cookiesText = "" }) {
                        Text("Clear", color = CrimsonDanger)
                    }
                }
            }

            Button(
                onClick = { onLoginCookies(cookiesText, selectedTarget) },
                enabled = parsedMap.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = BtnSheet),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cookies_login_start_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                val ctaLabel = when (effectiveTarget) {
                    CookieSiteTarget.FACEBOOK -> "Login & Open Facebook"
                    CookieSiteTarget.INSTAGRAM -> "Login & Open Instagram"
                    CookieSiteTarget.CURRENT_SITE -> {
                        if (parsedSet.customDomain.isNotBlank()) "Login & Open ${parsedSet.customDomain}"
                        else "Login & Open Site"
                    }
                    CookieSiteTarget.AUTO -> "Login & Open Detected Site"
                }
                Text(ctaLabel, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun JoinTelegramNoticeDialog(
    onJoinTelegram: () -> Unit,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        Surface(
            color = SurfaceDock,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, Color(0xFF29B6F6).copy(alpha = 0.75f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("startup_telegram_notice_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.jz_pro_logo),
                            contentDescription = "JZ PRO",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "JZ PRO ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = CyanPrimary
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("telegram_notice_close_x")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close notice",
                            tint = TextSecondary
                        )
                    }
                }

                Surface(
                    color = Color(0xFF0088CC).copy(alpha = 0.16f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color(0xFF29B6F6).copy(alpha = 0.6f)),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo_telegram),
                            contentDescription = "Telegram",
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Text(
                    text = "Join Our Telegram Channel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Get the latest JZ PRO updates, tips, and updates on t.me/EasyIncomeJobs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onClose,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("telegram_notice_close_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = TextSecondary
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Close",
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = onJoinTelegram,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0088CC)),
                        modifier = Modifier
                            .weight(1.35f)
                            .height(48.dp)
                            .testTag("telegram_notice_join_btn")
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo_telegram),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Join Telegram",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QuickSetBrowserDialog(
    selectedBrowserId: String,
    onSelectBrowser: (String) -> Unit,
    onOpenAllDevices: () -> Unit,
    onDismiss: () -> Unit
) {
    val browsers = remember { DeviceProfileCatalog.browsers }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceDock,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderSubtle),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_set_browser_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 8.dp, start = 8.dp, end = 8.dp)
            ) {
                Text(
                    text = "Set Browser",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
                Spacer(Modifier.height(4.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 390.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    browsers.forEach { brand ->
                        val isSelected = selectedBrowserId == brand.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectBrowser(brand.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .testTag("quick_browser_${brand.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    onSelectBrowser(brand.id)
                                    onDismiss()
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = Color(0xFF009688),
                                    unselectedColor = TextSecondary
                                )
                            )
                            Image(
                                painter = painterResource(brand.logoRes),
                                contentDescription = brand.name,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = brand.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                val brandBadgeColor = if (brand.id == "firefox") CoralAccent else CyanPrimary
                                Surface(
                                    color = brandBadgeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(
                                        0.8.dp,
                                        brandBadgeColor.copy(alpha = 0.65f)
                                    )
                                ) {
                                    Text(
                                        text = "Active",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = brandBadgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenAllDevices()
                        },
                        modifier = Modifier.testTag("quick_browser_all_btn")
                    ) {
                        Text(
                            text = "PHONES (${DeviceProfileCatalog.phones.size}) & SETTINGS",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyanPrimary
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("quick_browser_cancel_btn")
                    ) {
                        Text(
                            text = "CANCEL",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7C3AED)
                        )
                    }
                }
            }
        }
    }
}


