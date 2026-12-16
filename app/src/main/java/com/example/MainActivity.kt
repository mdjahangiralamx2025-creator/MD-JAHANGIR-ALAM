package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LicenseRepository
import com.example.model.DeviceFingerprintHelper
import com.example.ui.AdminKeyManagerSheet
import com.example.ui.GoogleAuthLockScreen
import com.example.ui.JzBrowserViewModel
import com.example.ui.LicenseActivationScreen
import com.example.ui.LicenseGateUiState
import com.example.ui.LicenseGateViewModel
import com.example.ui.MainBrowserScreen
import com.example.ui.signOutUser
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.JzProTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JzProTheme {
                JzAppRoot()
            }
        }
    }
}

@Composable
private fun JzAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        GoogleAuthLockScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            LicensedAppContent(user = user)
        }
    }
}

@Composable
private fun LicensedAppContent(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceId = remember(context) { DeviceFingerprintHelper.getDeviceId(context) }
    val deviceLabel = remember { DeviceFingerprintHelper.getDeviceLabel() }

    val gateViewModel: LicenseGateViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LicenseGateViewModel(
                    repository = LicenseRepository(db),
                    currentUser = user,
                    deviceId = deviceId,
                    deviceLabel = deviceLabel
                )
            }
        }
    )

    val gateState by gateViewModel.gateState.collectAsStateWithLifecycle()
    val adminLicensesState by gateViewModel.adminLicensesState.collectAsStateWithLifecycle()
    var showAdminKeysSheet by remember { mutableStateOf(false) }

    when (val state = gateState) {
        LicenseGateUiState.Checking -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, CyanPrimary),
                        color = Color.Black,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.jz_pro_logo),
                            contentDescription = "JZ Tools Pro Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    CircularProgressIndicator(color = CyanPrimary, modifier = Modifier.size(28.dp))
                    Text(
                        text = "Verifying device license...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        is LicenseGateUiState.NeedsActivation -> {
            LicenseActivationScreen(
                userEmail = user.email.orEmpty(),
                deviceId = deviceId,
                deviceLabel = deviceLabel,
                uiState = state,
                onActivateKey = gateViewModel::activateKey,
                onSignOut = { signOutUser(context, scope) }
            )
        }

        is LicenseGateUiState.Unlocked -> {
            val browserViewModel: JzBrowserViewModel = viewModel(key = user.uid)
            MainBrowserScreen(
                viewModel = browserViewModel,
                isAdmin = state.isAdmin,
                onOpenAdminKeys = { showAdminKeysSheet = true },
                onSignOut = { signOutUser(context, scope) }
            )

            if (state.isAdmin && showAdminKeysSheet) {
                AdminKeyManagerSheet(
                    adminState = adminLicensesState,
                    onDismiss = { showAdminKeysSheet = false },
                    onCreateKey = gateViewModel::createLicenseKey,
                    onResetKey = gateViewModel::resetLicenseKey,
                    onToggleBlock = gateViewModel::toggleBlockKey,
                    onDeleteKey = gateViewModel::deleteLicenseKey
                )
            }
        }
    }
}
