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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.CookieInputParser
import com.example.model.DeviceProfileCatalog
import com.example.model.ProxyItem
import com.example.model.ProxyScheme
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BtnProxyOn
import com.example.ui.theme.BtnSheet
import com.example.ui.theme.CrimsonDanger
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDock
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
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
    onDismiss: () -> Unit,
    onVerifyAndStart: (ProxyScheme, String, String, String, String) -> Unit,
    onImportBulkProxies: (String, Boolean) -> Unit,
    onSelectAndStartProxy: (ProxyItem) -> Unit,
    onDisableProxy: () -> Unit,
    onDeleteProxy: (String) -> Unit,
    onClearAll: () -> Unit,
    onCheckCurrentIp: () -> Unit,
    onClearError: () -> Unit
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
                            "Direct / TunnelBear VPN Mode (Proxy OFF)"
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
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
            }

            // Validation Error Banner (Wrong/Incorrect Proxy)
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
                        IconButton(onClick = onClearError, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color.White)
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

            // Separate Server, Port, Username, Password Boxes (no distracting placeholder popups on tap)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it; onClearError() },
                    label = { Text("Server / Host") },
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

            Button(
                onClick = { onVerifyAndStart(scheme, host, port, username, password) },
                enabled = !isValidatingProxy,
                colors = ButtonDefaults.buttonColors(containerColor = BtnProxyOn),
                modifier = Modifier
                    .fillMaxWidth()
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
    onSelectDevice: (String, String?) -> Unit,
    onToggleShield: (Boolean) -> Unit,
    onToggleAutoRotate: (Boolean) -> Unit,
    onToggleSoftwareRender: (Boolean) -> Unit,
    onSelectSession: (Int) -> Unit,
    onSignOut: () -> Unit = {}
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
                        "Browser Profiles • ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        "Virtual MAC: ${uiState.virtualIdentity.virtualMac} • ${uiState.virtualIdentity.deviceSerial}",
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
                            Text("Auto-Rotate Browser on Next", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Switches browser/device profile & proxy when tapping Next",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(checked = uiState.autoRotateOnNext, onCheckedChange = onToggleAutoRotate)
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

            Text("Select Browser (Opera / Firefox / Brave / Safari / Vivo)", style = MaterialTheme.typography.titleSmall)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(DeviceProfileCatalog.presets, key = { it.id }) { preset ->
                    val active = uiState.selectedDevice.id == preset.id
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
                                    "${preset.osBadge} • ${preset.screenWidth}x${preset.screenHeight} • ${preset.deviceMemoryGb}GB",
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
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onSignOut()
                },
                border = BorderStroke(1.dp, CrimsonDanger.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign Out / Switch Google Account", color = CrimsonDanger)
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookiesLoginModal(
    onDismiss: () -> Unit,
    onReadClipboard: () -> String,
    onLoginCookies: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var cookiesText by remember { mutableStateOf("") }
    val parsedMap = remember(cookiesText) { CookieInputParser.parseToMap(cookiesText) }
    val hasSessionId = !parsedMap["sessionid"].isNullOrBlank()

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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = EmeraldLive)
                    Column {
                        Text("Instagram Cookies Login", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Paste header string or JSON cookies to log in instantly",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = cookiesText,
                onValueChange = { cookiesText = it },
                label = { Text("Paste Instagram Cookies") },
                placeholder = { Text("sessionid=...; csrftoken=...; ds_user_id=...;") },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cookies_login_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (parsedMap.isNotEmpty()) {
                    Text(
                        text = if (hasSessionId) {
                            "${parsedMap.size} cookies • sessionid ready"
                        } else {
                            "${parsedMap.size} cookies parsed"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasSessionId) EmeraldLive else CyanPrimary
                    )
                } else {
                    Text(
                        text = "Supports key=value; and JSON array",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { cookiesText = onReadClipboard() },
                        modifier = Modifier.testTag("paste_cookies_btn")
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste")
                    }
                    if (cookiesText.isNotEmpty()) {
                        TextButton(onClick = { cookiesText = "" }) {
                            Text("Clear", color = CrimsonDanger)
                        }
                    }
                }
            }

            Button(
                onClick = { onLoginCookies(cookiesText) },
                enabled = parsedMap.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = BtnSheet),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("cookies_login_start_btn")
            ) {
                Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Login / Start Instagram", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}
