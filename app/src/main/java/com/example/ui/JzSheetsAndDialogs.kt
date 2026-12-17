package com.example.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInNew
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewAssetLoader
import com.example.BuildConfig
import com.example.engine.ExtensionManager
import com.example.engine.JzWebExtensionBridge
import com.example.model.CookieInputParser
import com.example.model.DeviceProfileCatalog
import com.example.model.InstalledExtension
import com.example.model.ProxyItem
import com.example.model.ProxyScheme
import com.example.ui.theme.BtnExtension
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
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
    onSelectBrowser: (String, String?) -> Unit,
    onSelectPhone: (String) -> Unit,
    onSelectRandomPhone: () -> Unit,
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
                        "Browser & Phones • ${BuildConfig.VERSION_NAME}",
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

            // Real Web Browsers Only (10 real browsers in 2-column grid with logos)
            Text("Select Browser", style = MaterialTheme.typography.titleSmall)
            val browserRows = remember { DeviceProfileCatalog.browsers.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                browserRows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { browser ->
                            val selected = uiState.selectedBrowserId == browser.id
                            Surface(
                                color = if (selected) SurfaceElevated else SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) CyanPrimary else BorderSubtle
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelectBrowser(browser.id, null) }
                                    .testTag("browser_btn_${browser.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Image(
                                        painter = painterResource(browser.logoRes),
                                        contentDescription = browser.name,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = browser.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) CyanPrimary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 20 Real Phone Models with Brand Logos + Model/OS Details + Random Phone Button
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
                    onClick = { onSelectBrowser("custom", customUaText.trim()) },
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
                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Login / Start Instagram", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsManagerSheet(
    extensions: List<InstalledExtension>,
    isImporting: Boolean,
    extensionError: String?,
    onDismiss: () -> Unit,
    onAddExtensionZip: () -> Unit,
    onToggleExtension: (String, Boolean) -> Unit,
    onOpenPopup: (InstalledExtension) -> Unit,
    onDeleteExtension: (String) -> Unit,
    onClearError: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val enabledCount = extensions.count { it.enabled }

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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = CyanPrimary)
                    Column {
                        Text("Browser Extensions", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (extensions.isEmpty()) {
                                "Import Chrome / ZIP extensions"
                            } else {
                                "$enabledCount active of ${extensions.size} installed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabledCount > 0) EmeraldLive else TextSecondary
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_extensions_sheet")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Button(
                onClick = onAddExtensionZip,
                enabled = !isImporting,
                colors = ButtonDefaults.buttonColors(containerColor = BtnExtension),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_extension_zip_btn")
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Installing Extension...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Extension (.zip)", fontWeight = FontWeight.Bold)
                }
            }

            if (!extensionError.isNullOrBlank()) {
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
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CrimsonDanger)
                        Text(
                            text = extensionError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearError) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (extensions.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.FolderZip,
                            contentDescription = null,
                            tint = CyanPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            "No Extensions Installed",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            "Tap Add Extension (.zip) to select any Chrome/WebExtension ZIP package (Manifest V2/V3 content scripts, popup & storage) or script ZIP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(extensions, key = { it.id }) { ext ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (ext.enabled) SurfaceElevated else SurfaceCard
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (ext.enabled) CyanPrimary.copy(alpha = 0.7f) else BorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("extension_card_${ext.id}")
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Extension,
                                        contentDescription = null,
                                        tint = if (ext.enabled) EmeraldLive else TextMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ext.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildString {
                                            append("v${ext.version} • MV${ext.manifestVersion}")
                                            if (ext.contentScriptsCount > 0) append(" • ${ext.contentScriptsCount} scripts")
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CyanPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Switch(
                                        checked = ext.enabled,
                                        onCheckedChange = { onToggleExtension(ext.id, it) },
                                        modifier = Modifier.testTag("toggle_ext_${ext.id}")
                                    )
                                }

                                if (ext.description.isNotBlank()) {
                                    Text(
                                        text = ext.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (ext.matchesSummary.isNotEmpty()) {
                                            ext.matchesSummary.joinToString(", ")
                                        } else if (!ext.popupPath.isNullOrBlank()) {
                                            "Popup extension"
                                        } else {
                                            "Installed"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (!ext.popupPath.isNullOrBlank() && ext.enabled) {
                                            OutlinedButton(
                                                onClick = { onOpenPopup(ext) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 36.dp)
                                                    .testTag("open_ext_popup_${ext.id}")
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Open", fontSize = 12.sp)
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDeleteExtension(ext.id) },
                                            modifier = Modifier.testTag("delete_ext_${ext.id}")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Remove extension",
                                                tint = CrimsonDanger
                                            )
                                        }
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ExtensionPopupDialog(
    extension: InstalledExtension,
    createBridge: () -> JzWebExtensionBridge,
    onAttachPopupWebView: (WebView?) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extDir = remember(extension.folderName) {
        ExtensionManager.getExtensionDirectory(context, extension.folderName)
    }
    val assetLoader = remember(extDir) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/ext/", WebViewAssetLoader.InternalStoragePathHandler(context, extDir))
            .build()
    }
    val polyfillJs = remember(extension.id) {
        ExtensionManager.buildPopupPolyfillJs(context, extension)
    }
    val popupUrl = remember(extension.popupPath) {
        "https://appassets.androidplatform.net/ext/${extension.popupPath.orEmpty().trimStart('/')}"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = SurfaceDock,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CyanPrimary.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(min = 320.dp, max = 560.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceCard)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Extension, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = extension.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close popup", tint = TextPrimary)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(ObsidianBg)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                onAttachPopupWebView(this)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = true
                                addJavascriptInterface(createBridge(), "JzExtBridge")
                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): WebResourceResponse? {
                                        return ExtensionManager.interceptExtensionAsset(ctx, request.url)
                                            ?: assetLoader.shouldInterceptRequest(request.url)
                                    }

                                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        view.evaluateJavascript(polyfillJs, null)
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        super.onPageFinished(view, url)
                                        view.evaluateJavascript(polyfillJs, null)
                                    }
                                }
                                loadUrl(popupUrl)
                            }
                        },
                        onRelease = { view ->
                            onAttachPopupWebView(null)
                            view.stopLoading()
                            view.destroy()
                        }
                    )
                }
            }
        }
    }
}

