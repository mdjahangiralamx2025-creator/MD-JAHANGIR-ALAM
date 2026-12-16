package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LicenseCheckResult
import com.example.data.LicenseRepository
import com.example.model.LicenseKey
import com.example.model.LicenseMode
import com.example.model.LicenseStatus
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LicenseGateUiState {
    data object Checking : LicenseGateUiState
    data class NeedsActivation(
        val errorMessage: String? = null,
        val isSubmitting: Boolean = false
    ) : LicenseGateUiState

    data class Unlocked(
        val isAdmin: Boolean,
        val activeKey: LicenseKey? = null
    ) : LicenseGateUiState
}

sealed interface AdminLicensesUiState {
    data object Loading : AdminLicensesUiState
    data class Success(val items: List<LicenseKey>) : AdminLicensesUiState
    data class Error(val message: String) : AdminLicensesUiState
}

class LicenseGateViewModel(
    private val repository: LicenseRepository,
    private val currentUser: FirebaseUser,
    private val deviceId: String,
    private val deviceLabel: String
) : ViewModel() {

    private companion object {
        const val TAG = "LicenseGateVM"
    }

    val isAdmin: Boolean = repository.isAdminUser(currentUser)

    private val _gateState = MutableStateFlow<LicenseGateUiState>(LicenseGateUiState.Checking)
    val gateState: StateFlow<LicenseGateUiState> = _gateState.asStateFlow()

    val adminLicensesState: StateFlow<AdminLicensesUiState> = if (isAdmin) {
        repository.observeAllLicenses()
            .map<List<LicenseKey>, AdminLicensesUiState> { AdminLicensesUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing licenses", root)
                emit(AdminLicensesUiState.Error(root.message ?: "Failed to load licenses"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = AdminLicensesUiState.Loading
            )
    } else {
        flowOf<AdminLicensesUiState>(AdminLicensesUiState.Success(emptyList()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = AdminLicensesUiState.Success(emptyList())
            )
    }

    init {
        verifySavedAccess()
    }

    fun verifySavedAccess() {
        viewModelScope.launch {
            _gateState.value = LicenseGateUiState.Checking
            when (val res = repository.verifySavedAccess(currentUser, deviceId)) {
                is LicenseCheckResult.Unlocked -> {
                    _gateState.value = LicenseGateUiState.Unlocked(
                        isAdmin = res.isAdmin,
                        activeKey = res.activeKey
                    )
                }
                is LicenseCheckResult.NeedsActivation -> {
                    _gateState.value = LicenseGateUiState.NeedsActivation(
                        errorMessage = res.message,
                        isSubmitting = false
                    )
                }
            }
        }
    }

    fun activateKey(rawKey: String) {
        viewModelScope.launch {
            _gateState.value = LicenseGateUiState.NeedsActivation(
                errorMessage = null,
                isSubmitting = true
            )
            when (val res = repository.redeemOrVerifyKey(rawKey, currentUser, deviceId, deviceLabel)) {
                is LicenseCheckResult.Unlocked -> {
                    _gateState.value = LicenseGateUiState.Unlocked(
                        isAdmin = res.isAdmin,
                        activeKey = res.activeKey
                    )
                }
                is LicenseCheckResult.NeedsActivation -> {
                    _gateState.value = LicenseGateUiState.NeedsActivation(
                        errorMessage = res.message,
                        isSubmitting = false
                    )
                }
            }
        }
    }

    fun createLicenseKey(
        rawKey: String,
        mode: LicenseMode,
        onCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.createLicenseKey(rawKey, mode)
            res.onSuccess { createdKey -> onCreated(createdKey) }
                .onFailure { err -> onError(err.localizedMessage ?: "Failed to create key") }
        }
    }

    fun resetLicenseKey(keyCode: String, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            repository.resetLicenseKey(keyCode)
                .onSuccess { onMessage("Reset $keyCode — ready for 1 new device") }
                .onFailure { onMessage(it.localizedMessage ?: "Reset failed") }
        }
    }

    fun toggleBlockKey(item: LicenseKey, onMessage: (String) -> Unit) {
        val nextStatus = if (item.parsedStatus == LicenseStatus.BLOCKED) {
            if (item.boundUid.isBlank()) LicenseStatus.UNUSED else LicenseStatus.ACTIVE
        } else {
            LicenseStatus.BLOCKED
        }
        viewModelScope.launch {
            repository.setLicenseStatus(item.keyCode, nextStatus)
                .onSuccess { onMessage("${item.keyCode} -> ${nextStatus.label}") }
                .onFailure { onMessage(it.localizedMessage ?: "Update failed") }
        }
    }

    fun deleteLicenseKey(keyCode: String, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            repository.deleteLicenseKey(keyCode)
                .onSuccess { onMessage("Deleted $keyCode") }
                .onFailure { onMessage(it.localizedMessage ?: "Delete failed") }
        }
    }
}
