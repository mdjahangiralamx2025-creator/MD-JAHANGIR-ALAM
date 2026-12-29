package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun HomeStartScreen(
    selectedBrowserId: String,
    onNavigateUrl: (String) -> Unit,
    onOpenInstagram: () -> Unit,
    onOpenFacebook: () -> Unit,
    onOpenAddAccount: () -> Unit,
    onOpenManageAccounts: () -> Unit,
    onOpenTwoFactor: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val activeBrowser = remember(selectedBrowserId) {
        if (selectedBrowserId == "custom") null
        else com.example.model.DeviceProfileCatalog.findBrowser(selectedBrowserId)
    }
    val activeBrowserName = activeBrowser?.shortName ?: "Custom UA"
    val activeBrowserLogo = activeBrowser?.logoRes ?: R.drawable.ic_browser_chrome
    val activeAccent = if (selectedBrowserId == "firefox" || selectedBrowserId == "brave" || selectedBrowserId == "opera" || selectedBrowserId == "opera_gx") {
        CoralAccent
    } else {
        CyanPrimary
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .testTag("home_start_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // Brand header
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, CyanPrimary.copy(alpha = 0.7f)),
                color = SurfaceCard,
                modifier = Modifier.size(68.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.jz_pro_logo),
                    contentDescription = "JZ PRO Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${stringResource(R.string.app_name)} Home",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            // Active Browser UA Preset quick switcher pill
            Surface(
                color = activeAccent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onOpenSettings)
                    .testTag("home_browser_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(activeBrowserLogo),
                        contentDescription = activeBrowserName,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Preset: $activeBrowserName (Tap to switch)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = activeAccent
                    )
                }
            }

            // Search / URL box
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search Google or enter website URL") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = CyanPrimary)
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanPrimary,
                    unfocusedBorderColor = BorderSubtle,
                    focusedContainerColor = SurfaceCard,
                    unfocusedContainerColor = SurfaceCard,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (query.isNotBlank()) {
                            onNavigateUrl(query.trim())
                            query = ""
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_input")
            )

            // Quick shortcuts grid (2 rows of 3)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeLogoShortcut(
                        label = "Instagram",
                        logoRes = R.drawable.ic_logo_instagram,
                        accent = Color(0xFFE1306C),
                        onClick = onOpenInstagram,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_ig")
                    )
                    HomeIconShortcut(
                        label = "Add Account",
                        icon = Icons.Rounded.PersonAdd,
                        accent = EmeraldLive,
                        onClick = onOpenAddAccount,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_add_account")
                    )
                    HomeLogoShortcut(
                        label = "Facebook",
                        logoRes = R.drawable.ic_logo_facebook,
                        accent = Color(0xFF1877F2),
                        onClick = onOpenFacebook,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_fb")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeIconShortcut(
                        label = "Accounts",
                        icon = Icons.Rounded.ManageAccounts,
                        accent = CyanPrimary,
                        onClick = onOpenManageAccounts,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_manage_accounts")
                    )
                    HomeIconShortcut(
                        label = "2FA Center",
                        icon = Icons.Rounded.Key,
                        accent = Color(0xFF8B5CF6),
                        onClick = onOpenTwoFactor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_2fa")
                    )
                    HomeIconShortcut(
                        label = "Google",
                        icon = Icons.Rounded.Public,
                        accent = CoralAccent,
                        onClick = { onNavigateUrl("https://www.google.com/") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_google")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeIconShortcut(
                        label = "Meta Account",
                        icon = Icons.Rounded.Public,
                        accent = Color(0xFF0668E1),
                        onClick = { onNavigateUrl(JzBrowserViewModel.URL_META_AUTH) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_meta_auth")
                    )
                    HomeIconShortcut(
                        label = "Meta Horizon",
                        icon = Icons.Rounded.Public,
                        accent = Color(0xFF0082FB),
                        onClick = { onNavigateUrl(JzBrowserViewModel.URL_META_HORIZON) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_meta_horizon")
                    )
                    HomeIconShortcut(
                        label = "Outlook",
                        icon = Icons.Rounded.Public,
                        accent = Color(0xFF0078D4),
                        onClick = { onNavigateUrl("https://signup.live.com/") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_shortcut_outlook")
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeLogoShortcut(
    label: String,
    logoRes: Int,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 84.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(logoRes),
                    contentDescription = label,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun HomeIconShortcut(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 84.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp
            )
        }
    }
}
