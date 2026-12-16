package com.example.data

import android.content.Context
import com.example.R
import com.example.model.LicenseKey
import com.example.model.LicenseKeyGenerator
import com.example.model.LicenseMode
import com.example.model.LicenseStatus
import com.example.model.UserLicenseRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface LicenseCheckResult {
    data class Unlocked(
        val isAdmin: Boolean,
        val activeKey: LicenseKey? = null
    ) : LicenseCheckResult

    data class NeedsActivation(
        val message: String? = null
    ) : LicenseCheckResult
}

class LicenseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val ADMIN_EMAIL = "mdjahangiralamx2025@gmail.com"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google first.")
    }

    fun isAdminUser(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    suspend fun ensureAdminBootstrapped(user: FirebaseUser): Result<Unit> {
        if (!isAdminUser(user)) return Result.success(Unit)
        val path = "admins/${user.uid}"
        return try {
            val ref = db.collection("admins").document(user.uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "uid" to user.uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAllLicenses(): Flow<List<LicenseKey>> = flow {
        requireUserId()
        val path = "licenses"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LicenseKey::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser != null) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun verifySavedAccess(
        user: FirebaseUser,
        deviceId: String
    ): LicenseCheckResult {
        if (isAdminUser(user)) {
            ensureAdminBootstrapped(user)
            return LicenseCheckResult.Unlocked(isAdmin = true)
        }
        val uid = user.uid
        return try {
            val userSnap = db.collection("users").document(uid).get().await()
            if (!userSnap.exists()) {
                return LicenseCheckResult.NeedsActivation()
            }
            val record = userSnap.toObject(
                UserLicenseRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val savedKey = record?.activeLicenseKey.orEmpty().trim()
            if (savedKey.isBlank()) {
                return LicenseCheckResult.NeedsActivation()
            }
            verifyExistingLicense(
                keyCode = savedKey,
                uid = uid,
                deviceId = deviceId
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid")
            LicenseCheckResult.NeedsActivation("Could not verify license. Check internet & try again.")
        }
    }

    private suspend fun verifyExistingLicense(
        keyCode: String,
        uid: String,
        deviceId: String
    ): LicenseCheckResult {
        val path = "licenses/$keyCode"
        return try {
            val snap = db.collection("licenses").document(keyCode).get().await()
            if (!snap.exists()) {
                return LicenseCheckResult.NeedsActivation("License key removed or invalid.")
            }
            val license = snap.toObject(
                LicenseKey::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return LicenseCheckResult.NeedsActivation("Invalid license data.")

            when (license.parsedStatus) {
                LicenseStatus.BLOCKED ->
                    LicenseCheckResult.NeedsActivation("This key has been blocked by Admin.")
                LicenseStatus.UNUSED ->
                    LicenseCheckResult.NeedsActivation("Key was reset by Admin. Enter key again.")
                LicenseStatus.ACTIVE -> {
                    if (license.boundUid != uid) {
                        LicenseCheckResult.NeedsActivation("Used by another account!")
                    } else if (license.parsedMode == LicenseMode.PHONE && license.boundDeviceId != deviceId) {
                        LicenseCheckResult.NeedsActivation("Already used on another phone!")
                    } else {
                        LicenseCheckResult.Unlocked(isAdmin = false, activeKey = license)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.GET, path)
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                LicenseCheckResult.NeedsActivation("This key is used on another device or blocked!")
            } else {
                LicenseCheckResult.NeedsActivation(e.localizedMessage ?: "License verification failed.")
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            LicenseCheckResult.NeedsActivation(e.localizedMessage ?: "License verification failed.")
        }
    }

    suspend fun redeemOrVerifyKey(
        rawKey: String,
        user: FirebaseUser,
        deviceId: String,
        deviceLabel: String
    ): LicenseCheckResult {
        val key = LicenseKeyGenerator.normalize(rawKey)
        if (!LicenseKeyGenerator.isValidKeyFormat(key)) {
            return LicenseCheckResult.NeedsActivation("Wrong key format! Example: JZ-94K7M2P8")
        }
        val uid = user.uid
        val path = "licenses/$key"
        return try {
            val docRef = db.collection("licenses").document(key)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return LicenseCheckResult.NeedsActivation("Wrong key! Contact Admin for a valid key.")
            }
            val license = snap.toObject(
                LicenseKey::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return LicenseCheckResult.NeedsActivation("Invalid key record.")

            when (license.parsedStatus) {
                LicenseStatus.BLOCKED -> {
                    LicenseCheckResult.NeedsActivation("This key is blocked by Admin.")
                }
                LicenseStatus.UNUSED -> {
                    docRef.update(
                        mapOf(
                            "status" to LicenseStatus.ACTIVE.name,
                            "boundUid" to uid,
                            "boundDeviceId" to deviceId,
                            "deviceLabel" to deviceLabel.take(80),
                            "activatedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    saveUserActiveKey(uid, key, deviceId)
                    val refreshed = docRef.get().await().toObject(
                        LicenseKey::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: license.copy(
                        status = LicenseStatus.ACTIVE.name,
                        boundUid = uid,
                        boundDeviceId = deviceId,
                        deviceLabel = deviceLabel.take(80)
                    )
                    LicenseCheckResult.Unlocked(isAdmin = isAdminUser(user), activeKey = refreshed)
                }
                LicenseStatus.ACTIVE -> {
                    if (license.boundUid != uid) {
                        return LicenseCheckResult.NeedsActivation("Used! This key is locked to another device.")
                    }
                    if (license.parsedMode == LicenseMode.PHONE && license.boundDeviceId != deviceId) {
                        return LicenseCheckResult.NeedsActivation("Used! Phone key only works on 1 phone.")
                    }
                    saveUserActiveKey(uid, key, deviceId)
                    LicenseCheckResult.Unlocked(isAdmin = isAdminUser(user), activeKey = license)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.WRITE, path)
            val msg = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Used or Wrong key! Already claimed on another device."
            } else {
                e.localizedMessage ?: "Activation failed. Try again."
            }
            LicenseCheckResult.NeedsActivation(msg)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            LicenseCheckResult.NeedsActivation(e.localizedMessage ?: "Activation failed.")
        }
    }

    private suspend fun saveUserActiveKey(uid: String, keyCode: String, deviceId: String) {
        val userPath = "users/$uid"
        try {
            val userRef = db.collection("users").document(uid)
            val existing = userRef.get().await()
            if (existing.exists()) {
                userRef.update(
                    mapOf(
                        "activeLicenseKey" to keyCode,
                        "deviceId" to deviceId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "activeLicenseKey" to keyCode,
                        "deviceId" to deviceId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            throw e
        }
    }

    suspend fun createLicenseKey(rawKey: String, mode: LicenseMode): Result<String> {
        val key = LicenseKeyGenerator.normalize(rawKey)
        if (!LicenseKeyGenerator.isValidKeyFormat(key)) {
            return Result.failure(IllegalArgumentException("Use 4-64 letters, numbers, '-' or '_' (e.g. JZ-94K7M2P8)"))
        }
        val path = "licenses/$key"
        return try {
            val uid = requireUserId()
            val ref = db.collection("licenses").document(key)
            val existing = ref.get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("Key '$key' already exists!"))
            }
            ref.set(
                mapOf(
                    "keyCode" to key,
                    "mode" to mode.name,
                    "status" to LicenseStatus.UNUSED.name,
                    "boundUid" to "",
                    "boundDeviceId" to "",
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetLicenseKey(keyCode: String): Result<Unit> {
        val path = "licenses/$keyCode"
        return try {
            requireUserId()
            db.collection("licenses").document(keyCode).update(
                mapOf(
                    "status" to LicenseStatus.UNUSED.name,
                    "boundUid" to "",
                    "boundDeviceId" to "",
                    "deviceLabel" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setLicenseStatus(keyCode: String, status: LicenseStatus): Result<Unit> {
        val path = "licenses/$keyCode"
        return try {
            requireUserId()
            db.collection("licenses").document(keyCode).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLicenseKey(keyCode: String): Result<Unit> {
        val path = "licenses/$keyCode"
        return try {
            requireUserId()
            db.collection("licenses").document(keyCode).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
