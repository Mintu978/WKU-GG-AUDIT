package com.example.data.repository

import android.content.Context
import com.example.data.firestore.FirestoreProvider
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.*
import com.example.data.offline.OfflineFormSyncManager
import com.example.utils.PasswordSecurityUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.tasks.await

sealed interface PortalAuthCheckResult {
    data class Verified(val profile: UserProfile) : PortalAuthCheckResult
    data object NeedsRegistration : PortalAuthCheckResult
    data class NeedsPasswordSetup(val profile: UserProfile) : PortalAuthCheckResult
    data class InvalidCredentials(val message: String) : PortalAuthCheckResult
}

class AuditRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(FirestoreProvider.getInstance(context))

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private fun <T> observeWorkspaceCollection(
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val uid = requireUid()
        val query = db.collection(collectionName)
            .whereEqualTo("workspaceId", WORKSPACE_ID)
        // Fast local-cache read so screens render immediately before network round-trip completes
        val cached = runCatching {
            query.get(Source.CACHE).await()
                .toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull()
        if (!cached.isNullOrEmpty()) {
            emit(cached)
        }
        emitAll(
            query
                .snapshots()
                .map { snap ->
                    snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .distinctUntilChanged()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, collectionName)
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    // --- USER PROFILE & APPROVAL GATE ---

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        val docRef = db.collection("users").document(uid)
        // Instant local-cache fast path ONLY when the profile actually exists in cache
        var lastKnownProfile = runCatching {
            val cachedSnap = docRef.get(Source.CACHE).await()
            if (cachedSnap.exists()) {
                cachedSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
        }.getOrNull()
        if (lastKnownProfile != null) {
            emit(lastKnownProfile)
        }
        var serverConfirmedMissing = false
        emitAll(
            docRef
                .snapshots()
                .transform { snap ->
                    if (snap.exists()) {
                        val profile = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (profile != null) {
                            lastKnownProfile = profile
                            serverConfirmedMissing = false
                            emit(profile)
                        }
                    } else if (!snap.metadata.isFromCache) {
                        // Server explicitly confirmed the user document does not exist
                        lastKnownProfile = null
                        serverConfirmedMissing = true
                        emit(null)
                    } else if (!serverConfirmedMissing && lastKnownProfile == null) {
                        // Local cache returned missing before network sync completed; verify directly with server
                        // so already-registered users NEVER see CompleteProfileScreen while data loads.
                        val serverSnap = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
                        if (serverSnap != null) {
                            if (serverSnap.exists()) {
                                val profile = serverSnap.toObject(
                                    UserProfile::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                                if (profile != null) {
                                    lastKnownProfile = profile
                                    emit(profile)
                                }
                            } else {
                                serverConfirmedMissing = true
                                emit(null)
                            }
                        }
                    }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    fun observeAllUsers(): Flow<List<UserProfile>> =
        observeWorkspaceCollection("users", UserProfile::class.java)

    suspend fun fetchMyProfileOnce(uid: String): Result<UserProfile?> {
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get(Source.DEFAULT).await()
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun verifyPortalEmailAndPassword(
        enteredEmail: String,
        enteredPassword: String
    ): Result<PortalAuthCheckResult> {
        val user = auth.currentUser
            ?: return Result.success(
                PortalAuthCheckResult.InvalidCredentials(
                    "No cloud account linked on this device yet. Tap \"Sign in with Google\" or \"Sign up\" below first."
                )
            )
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = try {
                docRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                docRef.get().await()
            }
            if (!snap.exists()) {
                return Result.success(
                    PortalAuthCheckResult.InvalidCredentials(
                        "Account not found in database. Tap \"Sign up\" below or \"Sign in with Google\" to register."
                    )
                )
            }
            val profile = snap.toObject(UserProfile::class.java)
                ?: return Result.success(
                    PortalAuthCheckResult.InvalidCredentials(
                        "Account not found in database. Tap \"Sign up\" below to register."
                    )
                )

            val trimmedEmail = enteredEmail.trim()
            if (trimmedEmail.isNotBlank() &&
                !profile.email.equals(trimmedEmail, ignoreCase = true)
            ) {
                return Result.success(
                    PortalAuthCheckResult.InvalidCredentials(
                        "Email not found for this device's linked account (${profile.email}). Tap \"Sign in with Google\" to switch accounts."
                    )
                )
            }

            if (profile.portalPasswordHash.isBlank()) {
                return Result.success(PortalAuthCheckResult.NeedsPasswordSetup(profile))
            }

            if (PasswordSecurityUtils.verifyPassword(enteredPassword, profile.portalPasswordHash)) {
                Result.success(PortalAuthCheckResult.Verified(profile))
            } else {
                Result.success(
                    PortalAuthCheckResult.InvalidCredentials(
                        "የተሳሳተ ኢሜይል ወይም የይለፍ ቃል / Incorrect email or password. If you forgot your password, contact the Department Owner to reset it."
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun registerUserProfile(
        displayName: String,
        phone: String,
        idNumber: String,
        department: String,
        batch: String,
        yenesehaAbat: String = "",
        serviceDepartment: String = "",
        responsibility: String = "",
        sex: String = "",
        portalPassword: String = ""
    ): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val settingsSnap = runCatching {
                db.collection("system_settings").document("global").get().await()
            }.getOrNull()
            val transferredOwnerUid = settingsSnap?.getString("ownerUid").orEmpty()
            val isBootstrapOwner = transferredOwnerUid.isBlank() &&
                user.email.equals(BOOTSTRAPPED_OWNER_EMAIL, ignoreCase = true) &&
                user.isEmailVerified
            val assignedRole = if (isBootstrapOwner) UserRoles.OWNER else UserRoles.VISITOR
            val assignedStatus = UserStatuses.APPROVED
            val payload = mutableMapOf<String, Any>(
                "uid" to uid,
                "workspaceId" to WORKSPACE_ID,
                "displayName" to displayName.trim().take(120).ifBlank { user.displayName ?: "WKU User" },
                "email" to (user.email ?: "user@wku.local").take(200),
                "requestedRole" to assignedRole,
                "role" to assignedRole,
                "status" to assignedStatus,
                "department" to department.trim().take(120),
                "batch" to batch.trim().take(60),
                "serviceDepartment" to serviceDepartment.trim().take(160),
                "responsibility" to responsibility.trim().take(60),
                "phone" to phone.trim().take(40),
                "sex" to sex.trim().take(30),
                "idNumber" to idNumber.trim().uppercase().take(80),
                "yenesehaAbat" to yenesehaAbat.trim().take(120),
                "assignedGroup" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (portalPassword.isNotBlank() && PasswordSecurityUtils.isValidNewPassword(portalPassword)) {
                payload["portalPasswordHash"] = PasswordSecurityUtils.hashPassword(portalPassword)
                payload["passwordUpdatedAt"] = FieldValue.serverTimestamp()
            }
            db.collection("users").document(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserProfile(targetUid: String): Result<Unit> {
        val currentUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        if (targetUid.isBlank() || targetUid == currentUid) {
            return Result.failure(IllegalArgumentException("ዋና ኃላፊ የራሱን መለያ ማስወገድ አይችልም።"))
        }
        val path = "users/$targetUid"
        return try {
            val targetDoc = db.collection("users").document(targetUid).get().await()
            if (!targetDoc.exists()) {
                return Result.failure(IllegalStateException("ተጠቃሚው አልተገኘም።"))
            }
            if (targetDoc.getString("role") == UserRoles.OWNER) {
                return Result.failure(IllegalArgumentException("ዋና ኃላፊን ማስወገድ አይቻልም።"))
            }
            db.collection("users").document(targetUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMyPersonalProfile(
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String = "",
        batch: String = "",
        serviceDepartment: String = "",
        responsibility: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = displayName.trim().take(120)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Full name is required."))
        }
        val path = "users/$uid"
        return try {
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "users",
                documentId = uid,
                updates = mapOf(
                    "displayName" to cleanName,
                    "department" to department.trim().take(120),
                    "batch" to batch.trim().take(60),
                    "serviceDepartment" to serviceDepartment.trim().take(160),
                    "responsibility" to responsibility.trim().take(60),
                    "phone" to phone.trim().take(40),
                    "sex" to sex.trim().take(30),
                    "idNumber" to idNumber.trim().take(80),
                    "yenesehaAbat" to yenesehaAbat.trim().take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የግል መረጃ ማስተካከያ"
            )
            // Keep system_settings/global.leaderNamePlaceholder synced when the Owner updates their own name
            runCatching {
                val userSnap = db.collection("users").document(uid).get().await()
                if (userSnap.getString("role") == UserRoles.OWNER) {
                    val settingsRef = db.collection("system_settings").document("global")
                    val settingsSnap = settingsRef.get().await()
                    if (settingsSnap.exists()) {
                        settingsRef.update(
                            mapOf(
                                "leaderNamePlaceholder" to cleanName,
                                "updatedBy" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun ownerUpdateUserProfile(
        targetUid: String,
        displayName: String,
        phone: String,
        sex: String,
        idNumber: String,
        yenesehaAbat: String,
        department: String = "",
        batch: String = "",
        serviceDepartment: String = "",
        responsibility: String = ""
    ): Result<Unit> {
        requireUid()
        val cleanName = displayName.trim().take(120)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Full name is required."))
        }
        val path = "users/$targetUid"
        return try {
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "users",
                documentId = targetUid,
                updates = mapOf(
                    "displayName" to cleanName,
                    "department" to department.trim().take(120),
                    "batch" to batch.trim().take(60),
                    "serviceDepartment" to serviceDepartment.trim().take(160),
                    "responsibility" to responsibility.trim().take(60),
                    "phone" to phone.trim().take(40),
                    "sex" to sex.trim().take(30),
                    "idNumber" to idNumber.trim().take(80),
                    "yenesehaAbat" to yenesehaAbat.trim().take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የተጠቃሚ መረጃ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setMyPortalPassword(newPassword: String): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("እባክዎ መጀመሪያ ይግቡ።"))
        val cleanPassword = newPassword.trim()
        if (!PasswordSecurityUtils.isValidNewPassword(cleanPassword)) {
            return Result.failure(
                IllegalArgumentException("የይለፍ ቃል ቢያንስ ${PasswordSecurityUtils.MIN_PASSWORD_LENGTH} ቁምፊ መሆን አለበት።")
            )
        }
        val path = "users/$uid"
        return try {
            val passwordHash = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PasswordSecurityUtils.hashPassword(cleanPassword)
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "portalPasswordHash" to passwordHash,
                    "passwordUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(passwordHash)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(e.localizedMessage ?: "የይለፍ ቃል ማስቀመጥ አልተቻለም።"))
        }
    }

    suspend fun ownerResetUserPassword(
        targetUid: String,
        newPassword: String
    ): Result<Unit> {
        val ownerUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("እባክዎ መጀመሪያ ይግቡ።"))
        val cleanTargetUid = targetUid.trim()
        if (cleanTargetUid.isBlank()) {
            return Result.failure(IllegalArgumentException("የተጠቃሚው መለያ አልተገኘም።"))
        }
        val cleanPassword = newPassword.trim()
        if (!PasswordSecurityUtils.isValidNewPassword(cleanPassword)) {
            return Result.failure(
                IllegalArgumentException("የይለፍ ቃል ቢያንስ ${PasswordSecurityUtils.MIN_PASSWORD_LENGTH} ቁምፊ መሆን አለበት።")
            )
        }
        val path = "users/$cleanTargetUid"
        return try {
            val docRef = db.collection("users").document(cleanTargetUid)
            val passwordHash = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                PasswordSecurityUtils.hashPassword(cleanPassword)
            }
            docRef.update(
                mapOf(
                    "portalPasswordHash" to passwordHash,
                    "passwordResetBy" to ownerUid,
                    "passwordUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException("የይለፍ ቃል መቀየር አልተቻለም፦ ${e.localizedMessage ?: "የዳታቤዝ ስህተት"}"))
        }
    }

    suspend fun clearMyPortalPassword(): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("እባክዎ መጀመሪያ ይግቡ።"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "portalPasswordHash" to "",
                    "passwordUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException(e.localizedMessage ?: "የይለፍ ቃል ማጽዳት አልተቻለም።"))
        }
    }

    suspend fun ownerClearUserPassword(targetUid: String): Result<Unit> {
        val ownerUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("እባክዎ መጀመሪያ ይግቡ።"))
        val cleanTargetUid = targetUid.trim()
        if (cleanTargetUid.isBlank()) {
            return Result.failure(IllegalArgumentException("የተጠቃሚው መለያ አልተገኘም።"))
        }
        val path = "users/$cleanTargetUid"
        return try {
            db.collection("users").document(cleanTargetUid).update(
                mapOf(
                    "portalPasswordHash" to "",
                    "passwordResetBy" to ownerUid,
                    "passwordUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(IllegalStateException("የይለፍ ቃል ማጽዳት አልተቻለም፦ ${e.localizedMessage ?: "የዳታቤዝ ስህተት"}"))
        }
    }

    suspend fun updateUserApproval(
        targetUid: String,
        newStatus: String,
        newRole: String? = null,
        assignedGroup: String? = null
    ): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            val actorUid = requireUid()
            if (newRole == UserRoles.OWNER && targetUid != actorUid) {
                return Result.failure(
                    IllegalArgumentException("Only one Owner account can exist. Assign Visitor, Auditor, or Admin.")
                )
            }
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newRole != null) {
                updates["role"] = newRole
                if (newRole == UserRoles.AUDITOR) {
                    val cleanGroup = assignedGroup?.trim()?.take(120).orEmpty()
                    if (cleanGroup.isNotBlank()) {
                        updates["assignedGroup"] = cleanGroup
                    }
                } else {
                    updates["assignedGroup"] = ""
                }
            } else if (assignedGroup != null) {
                updates["assignedGroup"] = assignedGroup.trim().take(120)
            }
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "users",
                documentId = targetUid,
                updates = updates,
                labelAmharic = "የተጠቃሚ ፈቃድ/ሚና ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun transferOwnership(
        targetUid: String,
        targetEmail: String,
        currentSettings: SystemSettings
    ): Result<Unit> {
        val currentOwnerUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in"))
        if (targetUid.isBlank() || targetUid == currentOwnerUid) {
            return Result.failure(IllegalArgumentException("ትክክለኛ ተቀባይ ተጠቃሚ ይምረጡ።"))
        }
        val path = "users/$targetUid"
        return try {
            val targetDoc = db.collection("users").document(targetUid).get().await()
            if (!targetDoc.exists()) {
                return Result.failure(IllegalArgumentException("የተመረጠው ተጠቃሚ በዳታቤዝ ውስጥ አልተገኘም።"))
            }
            val targetStatus = targetDoc.getString("status").orEmpty()
            if (targetStatus != UserStatuses.APPROVED) {
                return Result.failure(IllegalArgumentException("ባለቤትነት የሚተላለፈው ለጸደቀ ተጠቃሚ ብቻ ነው።"))
            }

            val settingsRef = db.collection("system_settings").document("global")
            val settingsSnap = settingsRef.get().await()
            val cleanTargetEmail = targetEmail.trim().take(200).ifBlank {
                targetDoc.getString("email").orEmpty().take(200)
            }
            val cleanTargetName = targetDoc.getString("displayName").orEmpty().trim().take(120)
                .ifBlank { currentSettings.leaderNamePlaceholder.trim().take(120) }

            val batch = db.batch()
            // 1. Promote target user to OWNER
            batch.update(
                db.collection("users").document(targetUid),
                mapOf(
                    "role" to UserRoles.OWNER,
                    "status" to UserStatuses.APPROVED,
                    "assignedGroup" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // 2. Demote current owner to ADMIN
            batch.update(
                db.collection("users").document(currentOwnerUid),
                mapOf(
                    "role" to UserRoles.ADMIN,
                    "status" to UserStatuses.APPROVED,
                    "assignedGroup" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // 3. Record active ownerUid + Owner head name on system_settings/global atomically
            if (settingsSnap.exists()) {
                batch.update(
                    settingsRef,
                    mapOf(
                        "ownerUid" to targetUid,
                        "ownerEmail" to cleanTargetEmail,
                        "leaderNamePlaceholder" to cleanTargetName,
                        "updatedBy" to currentOwnerUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val payload = mutableMapOf<String, Any>(
                    "workspaceId" to WORKSPACE_ID,
                    "fiscalYear" to currentSettings.fiscalYear.trim().take(40).ifBlank { "2019 ዓ.ም" },
                    "leaderTitle" to currentSettings.leaderTitle.trim().take(120).ifBlank { "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ" },
                    "leaderNamePlaceholder" to cleanTargetName,
                    "gaApprovedBudget" to currentSettings.gaApprovedBudget.coerceAtLeast(0.0),
                    "gaMinutesRef" to currentSettings.gaMinutesRef.trim().take(120),
                    "totalPlanPointsTarget" to currentSettings.totalPlanPointsTarget.coerceAtLeast(0.0),
                    "breadPriceTiers" to currentSettings.breadPriceTiers.trim().take(200).ifBlank { "9,10,11,12,15" },
                    "ownerUid" to targetUid,
                    "ownerEmail" to cleanTargetEmail,
                    "updatedBy" to currentOwnerUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(settingsRef, payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ACCESS & RECOVERY REQUESTS ---

    fun observeAccessRequests(isAdminOrOwner: Boolean, uid: String): Flow<List<AccessRequest>> = flow {
        val query = if (isAdminOrOwner) {
            db.collection("access_requests").whereEqualTo("workspaceId", WORKSPACE_ID)
        } else {
            db.collection("access_requests")
                .whereEqualTo("workspaceId", WORKSPACE_ID)
                .whereEqualTo("requesterUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(AccessRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, "access_requests")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    suspend fun submitAccessRequest(
        requesterName: String,
        requestType: String,
        details: String
    ): Result<Unit> {
        var path = "access_requests"
        return try {
            val user = auth.currentUser ?: error("User not signed in")
            val docRef = db.collection("access_requests").document()
            path = docRef.path
            val payload = mapOf(
                "workspaceId" to WORKSPACE_ID,
                "requesterUid" to user.uid,
                "requesterName" to requesterName.trim().take(120).ifBlank { user.displayName ?: "Member" },
                "requesterEmail" to (user.email ?: "user@wku.local").take(200),
                "requestType" to requestType,
                "details" to details.trim().take(1000),
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "access_requests",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የመግቢያ/ሚና ጥያቄ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveAccessRequest(requestId: String, status: String): Result<Unit> {
        val path = "access_requests/$requestId"
        return try {
            val uid = requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "access_requests",
                documentId = requestId,
                updates = mapOf(
                    "status" to status,
                    "resolvedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የጥያቄ መፍትሔ ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SYSTEM SETTINGS & WORKSPACE SEEDING ---

    fun observeSystemSettingsWithMeta(): Flow<Pair<SystemSettings, Boolean>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("system_settings").document("global")
                .snapshots()
                .map { snap ->
                    val exists = snap.exists()
                    val obj = snap.toObject(SystemSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: SystemSettings()
                    obj to exists
                }
                .distinctUntilChanged()
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, "system_settings/global")
                    }
                    throw error
                }
        )
    }.flowOn(Dispatchers.Default)

    fun observeSystemSettings(): Flow<SystemSettings> =
        observeSystemSettingsWithMeta().map { it.first }

    suspend fun saveSystemSettings(settings: SystemSettings): Result<Unit> {
        val path = "system_settings/global"
        return try {
            val uid = requireUid()
            val docRef = db.collection("system_settings").document("global")
            val existingExists = if (OfflineFormSyncManager.isCurrentlyOnline()) {
                runCatching { docRef.get().await().exists() }.getOrDefault(true)
            } else {
                true
            }
            val safeOpenDay = settings.monthlyPlanOpenDay.coerceIn(1L, 30L)
            val safeDeadlineDay = settings.monthlyPlanDeadlineDay.coerceIn(safeOpenDay, 30L)
            if (existingExists) {
                val updates = mutableMapOf<String, Any>(
                    "fiscalYear" to settings.fiscalYear.trim().take(40),
                    "leaderTitle" to settings.leaderTitle.trim().take(120),
                    "leaderNamePlaceholder" to settings.leaderNamePlaceholder.trim().take(120),
                    "gaApprovedBudget" to settings.gaApprovedBudget.coerceAtLeast(0.0),
                    "gaMinutesRef" to settings.gaMinutesRef.trim().take(120),
                    "totalPlanPointsTarget" to settings.totalPlanPointsTarget.coerceAtLeast(0.0),
                    "breadPriceTiers" to settings.breadPriceTiers.trim().take(200).ifBlank { "9,10,11,12,15" },
                    "breadNeedySupportPhotoBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(settings.breadNeedySupportPhotoBase64, 345_000),
                    "breadNeedyFeedingPhotoBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(settings.breadNeedyFeedingPhotoBase64, 345_000),
                    "gibiGubaeVision" to settings.gibiGubaeVision.trim().take(2000),
                    "gibiGubaeMission" to settings.gibiGubaeMission.trim().take(2000),
                    "gibiGubaeObjectives" to settings.gibiGubaeObjectives.trim().take(4000),
                    "gibiGubaePlan" to settings.gibiGubaePlan.trim().take(6000),
                    "monthlyPlanOpenDay" to safeOpenDay,
                    "monthlyPlanDeadlineDay" to safeDeadlineDay,
                    "monthlyPlanWindowEnabled" to settings.monthlyPlanWindowEnabled,
                    "monthlyPlanForceClosed" to settings.monthlyPlanForceClosed,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (settings.customLogoBase64.isNotBlank()) {
                    updates["customLogoBase64"] = settings.customLogoBase64.take(250000)
                }
                updates["githubUpdateRepo"] = settings.githubUpdateRepo.trim().take(200)
                if (settings.latestApkDownloadUrl.isNotBlank()) {
                    updates["latestApkDownloadUrl"] = settings.latestApkDownloadUrl.trim().take(1000)
                }
                if (settings.latestAppVersionCode > 0L) {
                    updates["latestAppVersionCode"] = settings.latestAppVersionCode.coerceIn(0L, 2_100_000_000L)
                }
                if (settings.latestAppVersionName.isNotBlank()) {
                    updates["latestAppVersionName"] = settings.latestAppVersionName.trim().take(60)
                }
                updates["appUpdateReleaseNotes"] = settings.appUpdateReleaseNotes.trim().take(1500)
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "system_settings",
                    documentId = "global",
                    updates = updates,
                    labelAmharic = "የስርዓት ቅንብር / ዓላማና ራዕይ"
                )
            } else {
                val payload = mutableMapOf<String, Any>(
                    "workspaceId" to WORKSPACE_ID,
                    "fiscalYear" to settings.fiscalYear.trim().take(40).ifBlank { "2019 ዓ.ም" },
                    "leaderTitle" to settings.leaderTitle.trim().take(120).ifBlank { "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ" },
                    "leaderNamePlaceholder" to settings.leaderNamePlaceholder.trim().take(120),
                    "gaApprovedBudget" to settings.gaApprovedBudget.coerceAtLeast(0.0),
                    "gaMinutesRef" to settings.gaMinutesRef.trim().take(120),
                    "totalPlanPointsTarget" to settings.totalPlanPointsTarget.coerceAtLeast(0.0),
                    "breadPriceTiers" to settings.breadPriceTiers.trim().take(200).ifBlank { "9,10,11,12,15" },
                    "breadNeedySupportPhotoBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(settings.breadNeedySupportPhotoBase64, 345_000),
                    "breadNeedyFeedingPhotoBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(settings.breadNeedyFeedingPhotoBase64, 345_000),
                    "gibiGubaeVision" to settings.gibiGubaeVision.trim().take(2000),
                    "gibiGubaeMission" to settings.gibiGubaeMission.trim().take(2000),
                    "gibiGubaeObjectives" to settings.gibiGubaeObjectives.trim().take(4000),
                    "gibiGubaePlan" to settings.gibiGubaePlan.trim().take(6000),
                    "monthlyPlanOpenDay" to safeOpenDay,
                    "monthlyPlanDeadlineDay" to safeDeadlineDay,
                    "monthlyPlanWindowEnabled" to settings.monthlyPlanWindowEnabled,
                    "monthlyPlanForceClosed" to settings.monthlyPlanForceClosed,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (settings.customLogoBase64.isNotBlank()) {
                    payload["customLogoBase64"] = settings.customLogoBase64.take(250000)
                }
                if (settings.githubUpdateRepo.isNotBlank()) {
                    payload["githubUpdateRepo"] = settings.githubUpdateRepo.trim().take(200)
                }
                if (settings.latestApkDownloadUrl.isNotBlank()) {
                    payload["latestApkDownloadUrl"] = settings.latestApkDownloadUrl.trim().take(1000)
                }
                if (settings.latestAppVersionCode > 0L) {
                    payload["latestAppVersionCode"] = settings.latestAppVersionCode.coerceIn(0L, 2_100_000_000L)
                }
                if (settings.latestAppVersionName.isNotBlank()) {
                    payload["latestAppVersionName"] = settings.latestAppVersionName.trim().take(60)
                }
                if (settings.appUpdateReleaseNotes.isNotBlank()) {
                    payload["appUpdateReleaseNotes"] = settings.appUpdateReleaseNotes.trim().take(1500)
                }
                OfflineFormSyncManager.setDocument(
                    db = db,
                    collection = "system_settings",
                    documentId = "global",
                    payload = payload,
                    labelAmharic = "የስርዓት ቅንብር / ዓላማና ራዕይ"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Safely updates ONLY the supplied fields on `system_settings/global` so unrelated fields
     * (vision, mission, objectives, plan, approved budget) are never accidentally overwritten.
     */
    suspend fun updateSystemSettingsFields(
        fields: Map<String, Any>,
        fallbackSettings: SystemSettings,
        labelAmharic: String
    ): Result<Unit> {
        if (fields.isEmpty()) return Result.success(Unit)
        val path = "system_settings/global"
        return try {
            val uid = requireUid()
            val docRef = db.collection("system_settings").document("global")
            val existingExists = if (OfflineFormSyncManager.isCurrentlyOnline()) {
                runCatching { docRef.get().await().exists() }.getOrDefault(true)
            } else {
                true
            }
            if (existingExists) {
                val updates = fields.toMutableMap().apply {
                    put("updatedBy", uid)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "system_settings",
                    documentId = "global",
                    updates = updates,
                    labelAmharic = labelAmharic
                )
                Result.success(Unit)
            } else {
                saveSystemSettings(fallbackSettings)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMissionVisionPlan(
        vision: String,
        mission: String,
        objectives: String,
        plan: String,
        fallbackSettings: SystemSettings
    ): Result<Unit> {
        val cleanVision = vision.trim().take(2000)
        val cleanMission = mission.trim().take(2000)
        val cleanObjectives = objectives.trim().take(4000)
        val cleanPlan = plan.trim().take(6000)
        return updateSystemSettingsFields(
            fields = mapOf(
                "gibiGubaeVision" to cleanVision,
                "gibiGubaeMission" to cleanMission,
                "gibiGubaeObjectives" to cleanObjectives,
                "gibiGubaePlan" to cleanPlan
            ),
            fallbackSettings = fallbackSettings.copy(
                gibiGubaeVision = cleanVision,
                gibiGubaeMission = cleanMission,
                gibiGubaeObjectives = cleanObjectives,
                gibiGubaePlan = cleanPlan
            ),
            labelAmharic = "የግቢ ጉባኤው ዓላማ፣ ራዕይ እና ተልዕኮ"
        )
    }

    suspend fun updateGaBudget(
        amount: Double,
        minutesRef: String,
        fallbackSettings: SystemSettings
    ): Result<Unit> {
        val safeAmount = amount.coerceAtLeast(0.0)
        val cleanRef = minutesRef.trim().take(120)
        return updateSystemSettingsFields(
            fields = mapOf(
                "gaApprovedBudget" to safeAmount,
                "gaMinutesRef" to cleanRef
            ),
            fallbackSettings = fallbackSettings.copy(
                gaApprovedBudget = safeAmount,
                gaMinutesRef = cleanRef
            ),
            labelAmharic = "የጠቅላላ ጉባኤ በጀት"
        )
    }

    suspend fun syncOwnerSettingsDefaults(
        githubRepo: String?,
        leaderName: String?,
        fallbackSettings: SystemSettings
    ): Result<Unit> {
        val updates = mutableMapOf<String, Any>()
        if (!githubRepo.isNullOrBlank()) {
            updates["githubUpdateRepo"] = githubRepo.trim().take(200)
        }
        if (!leaderName.isNullOrBlank()) {
            updates["leaderNamePlaceholder"] = leaderName.trim().take(120)
        }
        if (updates.isEmpty()) return Result.success(Unit)
        return updateSystemSettingsFields(
            fields = updates,
            fallbackSettings = fallbackSettings.copy(
                githubUpdateRepo = githubRepo?.trim()?.take(200)?.ifBlank { fallbackSettings.githubUpdateRepo }
                    ?: fallbackSettings.githubUpdateRepo,
                leaderNamePlaceholder = leaderName?.trim()?.take(120)?.ifBlank { fallbackSettings.leaderNamePlaceholder }
                    ?: fallbackSettings.leaderNamePlaceholder
            ),
            labelAmharic = "የባለቤት ነባሪ ቅንብር"
        )
    }

    suspend fun updateBreadPurposePhoto(
        slot: String,
        photoBase64: String,
        fallbackSettings: SystemSettings
    ): Result<Unit> {
        val capped = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(photoBase64, 345_000)
        val fieldName = when (slot) {
            "needy_support" -> "breadNeedySupportPhotoBase64"
            "needy_feeding" -> "breadNeedyFeedingPhotoBase64"
            else -> return Result.success(Unit)
        }
        return updateSystemSettingsFields(
            fields = mapOf(fieldName to capped),
            fallbackSettings = when (slot) {
                "needy_support" -> fallbackSettings.copy(breadNeedySupportPhotoBase64 = capped)
                else -> fallbackSettings.copy(breadNeedyFeedingPhotoBase64 = capped)
            },
            labelAmharic = "የጾም ዳቦ ዓላማ ፎቶ"
        )
    }

    /**
     * Ensures `system_settings/global.ownerUid` is populated whenever the Owner opens the app,
     * so every member and visitor can deliver real-time form-submission notifications to the Owner.
     * Never overwrites existing settings with default empty/zero values on offline cache miss.
     */
    suspend fun ensureOwnerUidInSettings(ownerUid: String, ownerEmail: String) {
        if (ownerUid.isBlank()) return
        if (!OfflineFormSyncManager.isCurrentlyOnline()) return
        runCatching {
            val docRef = db.collection("system_settings").document("global")
            val snap = docRef.get(com.google.firebase.firestore.Source.SERVER).await()
            if (snap.exists()) {
                val existingUid = snap.getString("ownerUid").orEmpty()
                if (existingUid.isBlank()) {
                    docRef.update(
                        mapOf(
                            "ownerUid" to ownerUid,
                            "ownerEmail" to ownerEmail.trim().take(200),
                            "updatedBy" to ownerUid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } else {
                docRef.set(
                    mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "fiscalYear" to "2019 ዓ.ም",
                        "leaderTitle" to "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ",
                        "leaderNamePlaceholder" to "[Editable Leader Name]",
                        "gaApprovedBudget" to 0.0,
                        "gaMinutesRef" to "",
                        "totalPlanPointsTarget" to 100.0,
                        "breadPriceTiers" to "9,10,11,12,15",
                        "ownerUid" to ownerUid,
                        "ownerEmail" to ownerEmail.trim().take(200),
                        "updatedBy" to ownerUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    /**
     * Idempotent seed initializer for Owner/Admin to populate the 10 official Gibi Gubae departments,
     * 31 Audit strategic plan tasks, Bylaw Articles 1-29, placeholder team hierarchy, and global settings.
     * ZERO hardcoded personal names or financial figures.
     */
    suspend fun initializeOfficialWorkspaceData(isOwner: Boolean): Result<Unit> {
        return try {
            val uid = requireUid()
            val batch = db.batch()
            var hasWrites = false

            // Run all existence checks in parallel instead of 5 sequential round-trips
            val settingsRef = db.collection("system_settings").document("global")
            val (settingsExists, deptsEmpty, tasksEmpty, bylawsEmpty, rosterEmpty) = coroutineScope {
                val settingsDef = if (isOwner) async { settingsRef.get().await().exists() } else async { true }
                val deptsDef = async {
                    db.collection("gibi_gubae_departments")
                        .whereEqualTo("workspaceId", WORKSPACE_ID).limit(1).get().await().isEmpty
                }
                val tasksDef = async {
                    db.collection("strategic_plan_tasks")
                        .whereEqualTo("workspaceId", WORKSPACE_ID).limit(1).get().await().isEmpty
                }
                val bylawsDef = async {
                    db.collection("bylaw_articles")
                        .whereEqualTo("workspaceId", WORKSPACE_ID).limit(1).get().await().isEmpty
                }
                val rosterDef = async {
                    db.collection("team_rosters")
                        .whereEqualTo("workspaceId", WORKSPACE_ID).limit(1).get().await().isEmpty
                }
                listOf(
                    settingsDef.await(),
                    deptsDef.await(),
                    tasksDef.await(),
                    bylawsDef.await(),
                    rosterDef.await()
                )
            }

            // 1. Seed system_settings/global if owner and missing
            if (isOwner && !settingsExists) {
                hasWrites = true
                batch.set(
                    settingsRef,
                    mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "fiscalYear" to "2019 ዓ.ም",
                        "leaderTitle" to "የኦዲትና ኢንስፔክሽን ክፍል ኃላፊ",
                        "leaderNamePlaceholder" to "[Editable Leader Name]",
                        "gaApprovedBudget" to 0.0,
                        "gaMinutesRef" to "",
                        "totalPlanPointsTarget" to 100.0,
                        "breadPriceTiers" to "9,10,11,12,15",
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val secretariatRef = db.collection("gibi_gubae_departments")
                .document(ExecutiveOfficeIds.SECRETARIAT_ID)
            val secretariatExists = runCatching { secretariatRef.get().await().exists() }.getOrDefault(false)

            // 2. Seed 10 official departments if empty
            if (deptsEmpty) {
                hasWrites = true
                SeedData.officialDepartments().forEach { dept ->
                    val ref = db.collection("gibi_gubae_departments").document(dept.id)
                    batch.set(
                        ref,
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "code" to dept.code,
                            "amharicName" to dept.amharicName,
                            "englishName" to dept.englishName,
                            "subDivisions" to dept.subDivisions,
                            "sectors" to dept.sectors,
                            "leaderNamePlaceholder" to dept.leaderNamePlaceholder,
                            "secretaryNamePlaceholder" to dept.secretaryNamePlaceholder,
                            "bylawMandates" to dept.bylawMandates,
                            "allocatedBudget" to 0.0,
                            "spentBudget" to 0.0,
                            "executionPercent" to 0.0,
                            "sortOrder" to dept.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                // Sync all 10 official Gibi Gubae departments with the official "ግቢ ጉባኤ" guide
                // while preserving user-entered budgets, execution notes, and leader placeholders.
                val existingDeptsSnap = runCatching {
                    db.collection("gibi_gubae_departments")
                        .whereEqualTo("workspaceId", WORKSPACE_ID)
                        .get().await()
                }.getOrNull()
                val officialDepts = SeedData.officialDepartments()
                val officialById = officialDepts.associateBy { it.id }
                val existingIds = mutableSetOf<String>()

                existingDeptsSnap?.documents?.forEach { doc ->
                    existingIds.add(doc.id)
                    val official = officialById[doc.id]
                    if (official != null) {
                        val storedAm = doc.getString("amharicName").orEmpty()
                        val storedEn = doc.getString("englishName").orEmpty()
                        val storedSub = (doc.get("subDivisions") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        val storedSectors = (doc.get("sectors") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        val storedMandates = (doc.get("bylawMandates") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                        val storedOrder = doc.getLong("sortOrder") ?: 0L
                        val needsSync = storedAm != official.amharicName ||
                            storedEn != official.englishName ||
                            storedSub != official.subDivisions ||
                            storedSectors != official.sectors ||
                            storedMandates != official.bylawMandates ||
                            storedOrder != official.sortOrder
                        if (needsSync) {
                            hasWrites = true
                            batch.update(
                                doc.reference,
                                mapOf(
                                    "code" to official.code,
                                    "amharicName" to official.amharicName,
                                    "englishName" to official.englishName,
                                    "subDivisions" to official.subDivisions,
                                    "sectors" to official.sectors,
                                    "bylawMandates" to official.bylawMandates,
                                    "sortOrder" to official.sortOrder,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    } else if (isOwner && doc.id != ExecutiveOfficeIds.SECRETARIAT_ID) {
                        val storedAm = doc.getString("amharicName").orEmpty()
                        val storedEn = doc.getString("englishName").orEmpty()
                        if (isLegacyMediaPrDepartmentName(storedAm) || isLegacyMediaPrDepartmentName(storedEn)) {
                            hasWrites = true
                            batch.delete(doc.reference)
                        }
                    }
                }

                // Create any missing official department out of the 10
                officialDepts.filterNot { existingIds.contains(it.id) }.forEach { dept ->
                    hasWrites = true
                    val ref = db.collection("gibi_gubae_departments").document(dept.id)
                    batch.set(
                        ref,
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "code" to dept.code,
                            "amharicName" to dept.amharicName,
                            "englishName" to dept.englishName,
                            "subDivisions" to dept.subDivisions,
                            "sectors" to dept.sectors,
                            "leaderNamePlaceholder" to dept.leaderNamePlaceholder,
                            "secretaryNamePlaceholder" to dept.secretaryNamePlaceholder,
                            "bylawMandates" to dept.bylawMandates,
                            "allocatedBudget" to 0.0,
                            "spentBudget" to 0.0,
                            "executionPercent" to 0.0,
                            "sortOrder" to dept.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // 2b. Ensure Secretariat (ጽሕፈት ቤት — superior administrative office, NOT one of the 10 departments) exists
            if (!secretariatExists) {
                hasWrites = true
                val sec = SeedData.officialSecretariatOffice()
                batch.set(
                    secretariatRef,
                    mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "code" to sec.code,
                        "amharicName" to sec.amharicName,
                        "englishName" to sec.englishName,
                        "subDivisions" to sec.subDivisions,
                        "sectors" to sec.sectors,
                        "leaderNamePlaceholder" to sec.leaderNamePlaceholder,
                        "secretaryNamePlaceholder" to sec.secretaryNamePlaceholder,
                        "bylawMandates" to sec.bylawMandates,
                        "allocatedBudget" to 0.0,
                        "spentBudget" to 0.0,
                        "executionPercent" to 0.0,
                        "sortOrder" to sec.sortOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 3. Seed 31 Strategic Plan Tasks if empty
            if (tasksEmpty) {
                hasWrites = true
                SeedData.strategicPlanTasks(uid).forEach { t ->
                    val ref = db.collection("strategic_plan_tasks").document(t.id)
                    batch.set(
                        ref,
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "divisionCode" to t.divisionCode,
                            "taskCode" to t.taskCode,
                            "departmentId" to t.departmentId,
                            "titleAmharic" to t.titleAmharic,
                            "kpiMetric" to t.kpiMetric,
                            "weightPoints" to t.weightPoints,
                            "targetCount" to t.targetCount,
                            "q1Done" to 0.0,
                            "q2Done" to 0.0,
                            "q3Done" to 0.0,
                            "q4Done" to 0.0,
                            "status" to "not_started",
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // 4. Seed Official Bylaw Articles if empty
            if (bylawsEmpty) {
                hasWrites = true
                SeedData.officialBylawArticles().forEach { art ->
                    val ref = db.collection("bylaw_articles").document(art.id)
                    batch.set(
                        ref,
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "articleNumber" to art.articleNumber,
                            "amharicTitle" to art.amharicTitle,
                            "englishTitle" to art.englishTitle,
                            "summaryAmharic" to art.summaryAmharic,
                            "departmentScope" to art.departmentScope,
                            "keyRules" to art.keyRules,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            // 5. Seed Initial Team Hierarchy Slots (editable placeholders) if empty
            if (rosterEmpty) {
                hasWrites = true
                SeedData.initialTeamRosterSlots(uid).forEach { member ->
                    val ref = db.collection("team_rosters").document(member.id)
                    batch.set(
                        ref,
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "section" to member.section,
                            "roleTitle" to member.roleTitle,
                            "memberNamePlaceholder" to member.memberNamePlaceholder,
                            "phone" to member.phone,
                            "batchDepartment" to member.batchDepartment,
                            "assignedDuties" to member.assignedDuties,
                            "shiftDay" to member.shiftDay,
                            "sortOrder" to member.sortOrder,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            if (hasWrites) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "workspace_seed_batch")
            Result.failure(e)
        }
    }

    // --- DEPARTMENTS, PLANS, BUDGETS, INSPECTION & BYLAW ---

    fun observeDepartments(): Flow<List<GibiGubaeDepartment>> =
        observeWorkspaceCollection("gibi_gubae_departments", GibiGubaeDepartment::class.java)
            .map { list ->
                list.mapNotNull { normalizeDepartmentForDisplay(it) }
                    .sortedBy { it.sortOrder }
            }

    private fun isLegacyMediaPrDepartmentName(name: String): Boolean {
        if (name.isBlank()) return false
        return name.contains("ሚድያ") ||
            name.contains("ሚዲያ") ||
            name.contains("ህዝብ ግንኙነት") ||
            name.contains("ሕዝብ ግንኙነት") ||
            name.contains("Media & PR", ignoreCase = true) ||
            name.contains("Media and PR", ignoreCase = true) ||
            name.contains("Public Relations", ignoreCase = true)
    }

    private fun normalizeDepartmentForDisplay(dept: GibiGubaeDepartment): GibiGubaeDepartment? {
        val officialIds = SeedData.officialDepartments().map { it.id }.toSet() + ExecutiveOfficeIds.SECRETARIAT_ID
        val isLegacyMedia = isLegacyMediaPrDepartmentName(dept.amharicName) ||
            isLegacyMediaPrDepartmentName(dept.englishName)
        // Drop any stray non-official "ሚድያና ህዝብ ግንኙነት" department document completely
        if (dept.id !in officialIds && isLegacyMedia) {
            return null
        }
        val charter = DepartmentSubClassCatalog.findCharterForDepartment(dept)
        if (charter != null && (dept.amharicName.isBlank() || isLegacyMedia)) {
            return dept.copy(
                amharicName = charter.officialAmharicName,
                englishName = charter.officialEnglishName,
                subDivisions = if (dept.subDivisions.isEmpty()) {
                    charter.subClasses.map { "${it.code} ${it.amharicName}" }
                } else {
                    dept.subDivisions
                }
            )
        }
        return dept
    }

    fun observeStrategicTasks(): Flow<List<StrategicPlanTask>> =
        observeWorkspaceCollection("strategic_plan_tasks", StrategicPlanTask::class.java)
            .map { list -> list.sortedBy { it.taskCode } }

    fun observeMonthlyActionPlans(): Flow<List<MonthlyActionPlan>> =
        observeWorkspaceCollection("monthly_action_plans", MonthlyActionPlan::class.java)

    fun observeBudgetRequests(): Flow<List<BudgetRequest>> =
        observeWorkspaceCollection("budget_requests", BudgetRequest::class.java)

    fun observeInspectionReports(): Flow<List<InspectionReport>> =
        observeWorkspaceCollection("inspection_reports", InspectionReport::class.java)

    fun observeBylawArticles(): Flow<List<BylawArticle>> =
        observeWorkspaceCollection("bylaw_articles", BylawArticle::class.java)
            .map { list -> list.sortedBy { it.articleNumber } }

    suspend fun updateDepartmentDetails(
        deptId: String,
        leaderName: String,
        secretaryName: String,
        allocatedBudget: Double,
        spentBudget: Double,
        executionPercent: Double
    ): Result<Unit> {
        val path = "gibi_gubae_departments/$deptId"
        return try {
            requireUid()
            val cleanLeader = leaderName.trim().take(120)
            val cleanSecretary = secretaryName.trim().take(120)
            val cleanAlloc = allocatedBudget.coerceAtLeast(0.0)
            val cleanSpent = spentBudget.coerceAtLeast(0.0)
            val cleanExec = executionPercent.coerceIn(0.0, 100.0)

            val docRef = db.collection("gibi_gubae_departments").document(deptId)
            val needsCreate = deptId == ExecutiveOfficeIds.SECRETARIAT_ID &&
                (!OfflineFormSyncManager.isCurrentlyOnline() || !runCatching { docRef.get().await().exists() }.getOrDefault(false))

            if (needsCreate) {
                val sec = SeedData.officialSecretariatOffice()
                val fullPayload = mapOf<String, Any>(
                    "workspaceId" to WORKSPACE_ID,
                    "code" to sec.code,
                    "amharicName" to sec.amharicName,
                    "englishName" to sec.englishName,
                    "subDivisions" to sec.subDivisions,
                    "sectors" to sec.sectors,
                    "leaderNamePlaceholder" to cleanLeader,
                    "secretaryNamePlaceholder" to cleanSecretary,
                    "bylawMandates" to sec.bylawMandates,
                    "allocatedBudget" to cleanAlloc,
                    "spentBudget" to cleanSpent,
                    "executionPercent" to cleanExec,
                    "sortOrder" to sec.sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                OfflineFormSyncManager.setDocument(
                    db = db,
                    collection = "gibi_gubae_departments",
                    documentId = deptId,
                    payload = fullPayload,
                    labelAmharic = "የጽሕፈት ቤት መረጃ ዝመና"
                )
            } else {
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "gibi_gubae_departments",
                    documentId = deptId,
                    updates = mapOf(
                        "leaderNamePlaceholder" to cleanLeader,
                        "secretaryNamePlaceholder" to cleanSecretary,
                        "allocatedBudget" to cleanAlloc,
                        "spentBudget" to cleanSpent,
                        "executionPercent" to cleanExec,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = if (deptId == ExecutiveOfficeIds.SECRETARIAT_ID) "የጽሕፈት ቤት መረጃ ዝመና" else "የክፍል መረጃ ዝመና"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDepartmentBudgetFromFile(
        deptId: String,
        allocatedBudget: Double,
        budgetFileName: String,
        budgetIntendedAim: String,
        budgetFileSummary: String
    ): Result<Unit> {
        val path = "gibi_gubae_departments/$deptId"
        return try {
            requireUid()
            val cleanAlloc = allocatedBudget.coerceAtLeast(0.0)
            val cleanFile = budgetFileName.trim().take(200)
            val cleanAim = budgetIntendedAim.trim().take(1000)
            val cleanSummary = budgetFileSummary.trim().take(2000)

            val docRef = db.collection("gibi_gubae_departments").document(deptId)
            val needsCreate = deptId == ExecutiveOfficeIds.SECRETARIAT_ID &&
                (!OfflineFormSyncManager.isCurrentlyOnline() || !runCatching { docRef.get().await().exists() }.getOrDefault(false))

            if (needsCreate) {
                val sec = SeedData.officialSecretariatOffice()
                val fullPayload = mapOf<String, Any>(
                    "workspaceId" to WORKSPACE_ID,
                    "code" to sec.code,
                    "amharicName" to sec.amharicName,
                    "englishName" to sec.englishName,
                    "subDivisions" to sec.subDivisions,
                    "sectors" to sec.sectors,
                    "leaderNamePlaceholder" to sec.leaderNamePlaceholder,
                    "secretaryNamePlaceholder" to sec.secretaryNamePlaceholder,
                    "bylawMandates" to sec.bylawMandates,
                    "allocatedBudget" to cleanAlloc,
                    "spentBudget" to 0.0,
                    "executionPercent" to 0.0,
                    "budgetFileName" to cleanFile,
                    "budgetIntendedAim" to cleanAim,
                    "budgetFileSummary" to cleanSummary,
                    "sortOrder" to sec.sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                OfflineFormSyncManager.setDocument(
                    db = db,
                    collection = "gibi_gubae_departments",
                    documentId = deptId,
                    payload = fullPayload,
                    labelAmharic = "የጽሕፈት ቤት በጀት ሰነድ"
                )
            } else {
                OfflineFormSyncManager.updateDocument(
                    db = db,
                    collection = "gibi_gubae_departments",
                    documentId = deptId,
                    updates = mapOf(
                        "allocatedBudget" to cleanAlloc,
                        "budgetFileName" to cleanFile,
                        "budgetIntendedAim" to cleanAim,
                        "budgetFileSummary" to cleanSummary,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    labelAmharic = "የክፍል ዓመታዊ በጀት ድልድል"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createStrategicTask(task: StrategicPlanTask): Result<Unit> {
        var path = "strategic_plan_tasks"
        return try {
            val uid = requireUid()
            val docRef = db.collection("strategic_plan_tasks").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "divisionCode" to task.divisionCode,
                "taskCode" to task.taskCode.trim().take(30).ifBlank { "G-1" },
                "departmentId" to task.departmentId.trim().take(80),
                "titleAmharic" to task.titleAmharic.trim().take(400),
                "kpiMetric" to task.kpiMetric.trim().take(200),
                "weightPoints" to task.weightPoints.coerceIn(0.0, 1000.0),
                "targetCount" to task.targetCount.coerceAtLeast(0.0),
                "q1Done" to task.q1Done.coerceAtLeast(0.0),
                "q2Done" to task.q2Done.coerceAtLeast(0.0),
                "q3Done" to task.q3Done.coerceAtLeast(0.0),
                "q4Done" to task.q4Done.coerceAtLeast(0.0),
                "status" to task.status,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (task.notes.isNotBlank()) payload["notes"] = task.notes.take(1000)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "strategic_plan_tasks",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የስትራቴጂክ ዕቅድ ተግባር"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStrategicTaskProgress(
        taskId: String,
        q1: Double,
        q2: Double,
        q3: Double,
        q4: Double,
        status: String,
        notes: String,
        weightPoints: Double? = null,
        targetCount: Double? = null
    ): Result<Unit> {
        val path = "strategic_plan_tasks/$taskId"
        return try {
            requireUid()
            val updates = mutableMapOf<String, Any>(
                "q1Done" to q1.coerceAtLeast(0.0),
                "q2Done" to q2.coerceAtLeast(0.0),
                "q3Done" to q3.coerceAtLeast(0.0),
                "q4Done" to q4.coerceAtLeast(0.0),
                "status" to status,
                "notes" to notes.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (weightPoints != null) updates["weightPoints"] = weightPoints.coerceIn(0.0, 1000.0)
            if (targetCount != null) updates["targetCount"] = targetCount.coerceAtLeast(0.0)
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "strategic_plan_tasks",
                documentId = taskId,
                updates = updates,
                labelAmharic = "የዕቅድ አፈጻጸም ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createMonthlyActionPlan(plan: MonthlyActionPlan): Result<Unit> {
        var path = "monthly_action_plans"
        return try {
            val uid = requireUid()
            val docRef = db.collection("monthly_action_plans").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "departmentId" to plan.departmentId,
                "departmentName" to plan.departmentName.take(160),
                "monthAmharic" to plan.monthAmharic.take(40),
                "fiscalYear" to plan.fiscalYear.take(40),
                "activityTitle" to plan.activityTitle.trim().ifBlank { plan.monthlyObjective.trim().ifBlank { "ወርሐዊ የድርጊት ዕቅድ" } }.take(300),
                "expectedOutcome" to plan.expectedOutcome.trim().take(1000),
                "plannedBudget" to plan.plannedBudget.coerceAtLeast(0.0),
                "actualProgressPercent" to plan.actualProgressPercent.coerceIn(0.0, 100.0),
                "status" to plan.status,
                "departmentHeadName" to plan.departmentHeadName.trim().take(120),
                "preparedDate" to plan.preparedDate.trim().take(40),
                "monthlyObjective" to plan.monthlyObjective.trim().take(1000),
                "actionItemsTable" to plan.actionItemsTable.trim().take(8000),
                "requiredResourcesTable" to plan.requiredResourcesTable.trim().take(4000),
                "deptChallenges" to plan.deptChallenges.trim().take(2000),
                "deptSolutionsNextSteps" to plan.deptSolutionsNextSteps.trim().take(2000),
                "preparedBySignature" to plan.preparedBySignature.trim().take(160),
                "auditAlignmentScore" to plan.auditAlignmentScore.trim().take(80),
                "auditFindingsComments" to plan.auditFindingsComments.trim().take(2000),
                "auditNextMonthDirection" to plan.auditNextMonthDirection.trim().take(2000),
                "reviewedByNameDate" to plan.reviewedByNameDate.trim().take(160),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (plan.attachmentBase64.isNotBlank()) {
                payload["attachmentBase64"] = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    plan.attachmentBase64,
                    590_000
                )
            }
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "monthly_action_plans",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "ወርሐዊ የድርጊት ዕቅድ (${plan.monthAmharic})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMonthlyActionPlan(planId: String, plan: MonthlyActionPlan): Result<Unit> {
        val path = "monthly_action_plans/$planId"
        return try {
            requireUid()
            val payload = mutableMapOf<String, Any>(
                "departmentId" to plan.departmentId,
                "departmentName" to plan.departmentName.take(160),
                "monthAmharic" to plan.monthAmharic.take(40),
                "fiscalYear" to plan.fiscalYear.take(40),
                "activityTitle" to plan.activityTitle.trim().ifBlank { plan.monthlyObjective.trim().ifBlank { "ወርሐዊ የድርጊት ዕቅድ" } }.take(300),
                "expectedOutcome" to plan.expectedOutcome.trim().take(1000),
                "plannedBudget" to plan.plannedBudget.coerceAtLeast(0.0),
                "actualProgressPercent" to plan.actualProgressPercent.coerceIn(0.0, 100.0),
                "status" to plan.status,
                "departmentHeadName" to plan.departmentHeadName.trim().take(120),
                "preparedDate" to plan.preparedDate.trim().take(40),
                "monthlyObjective" to plan.monthlyObjective.trim().take(1000),
                "actionItemsTable" to plan.actionItemsTable.trim().take(8000),
                "requiredResourcesTable" to plan.requiredResourcesTable.trim().take(4000),
                "deptChallenges" to plan.deptChallenges.trim().take(2000),
                "deptSolutionsNextSteps" to plan.deptSolutionsNextSteps.trim().take(2000),
                "preparedBySignature" to plan.preparedBySignature.trim().take(160),
                "auditAlignmentScore" to plan.auditAlignmentScore.trim().take(80),
                "auditFindingsComments" to plan.auditFindingsComments.trim().take(2000),
                "auditNextMonthDirection" to plan.auditNextMonthDirection.trim().take(2000),
                "reviewedByNameDate" to plan.reviewedByNameDate.trim().take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (plan.attachmentBase64.isNotBlank()) {
                payload["attachmentBase64"] = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    plan.attachmentBase64,
                    590_000
                )
            }
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "monthly_action_plans",
                documentId = planId,
                updates = payload,
                labelAmharic = "ወርሐዊ ዕቅድ ማስተካከያ (${plan.monthAmharic})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMonthlyActionPlan(planId: String): Result<Unit> {
        val path = "monthly_action_plans/$planId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "monthly_action_plans",
                documentId = planId,
                labelAmharic = "ወርሐዊ ዕቅድ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createBudgetRequest(req: BudgetRequest): Result<Unit> {
        var path = "budget_requests"
        return try {
            val uid = requireUid()
            val docRef = db.collection("budget_requests").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "workspaceId" to WORKSPACE_ID,
                "departmentId" to req.departmentId,
                "departmentName" to req.departmentName.take(160),
                "lineItem" to req.lineItem.trim().take(200),
                "requestedAmount" to req.requestedAmount.coerceAtLeast(0.0),
                "purpose" to req.purpose.trim().take(1000),
                "minutesRef" to req.minutesRef.trim().take(120),
                "status" to "pending",
                "auditorCompliant" to req.auditorCompliant,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (req.docPhotoBase64.isNotBlank()) {
                payload["docPhotoBase64"] = com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                    req.docPhotoBase64,
                    590_000
                )
            }
            if (req.auditorNotes.isNotBlank()) payload["auditorNotes"] = req.auditorNotes.take(1000)
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "budget_requests",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የበጀት ጥያቄ ቅጽ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBudgetRequestReview(
        requestId: String,
        status: String?,
        auditorCompliant: Boolean,
        auditorNotes: String
    ): Result<Unit> {
        val path = "budget_requests/$requestId"
        return try {
            requireUid()
            val updates = mutableMapOf<String, Any>(
                "auditorCompliant" to auditorCompliant,
                "auditorNotes" to auditorNotes.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status != null) updates["status"] = status
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "budget_requests",
                documentId = requestId,
                updates = updates,
                labelAmharic = "የበጀት ግምገማ ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBudgetRequestPhoto(
        requestId: String,
        docPhotoBase64: String
    ): Result<Unit> {
        val path = "budget_requests/$requestId"
        return try {
            requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "budget_requests",
                documentId = requestId,
                updates = mapOf(
                    "docPhotoBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                        docPhotoBase64,
                        590_000
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የበጀት ጥያቄ ፎቶ ማያያዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createInspectionReport(report: InspectionReport): Result<Unit> {
        var path = "inspection_reports"
        return try {
            val uid = requireUid()
            val docRef = db.collection("inspection_reports").document()
            path = docRef.path
            val safeTitle = report.meetingTitle.trim()
                .ifBlank { report.auditedDepartment.trim() }
                .ifBlank { "Internal Audit & Inspection Report" }
                .take(200)
            val safeScope = if (report.auditScopeType in listOf("regular", "emergency")) {
                report.auditScopeType
            } else "regular"
            val safeOverall = if (report.overallAuditRating in listOf("satisfactory", "needs_improvement", "unsatisfactory")) {
                report.overallAuditRating
            } else "satisfactory"
            val payload = mapOf(
                "workspaceId" to WORKSPACE_ID,
                "documentRefNo" to report.documentRefNo.trim().ifBlank { "EOTC/INT-AUDIT/File/2018" }.take(120),
                "meetingTitle" to safeTitle,
                "meetingDate" to report.meetingDate.trim().take(40),
                "auditTime" to report.auditTime.trim().take(60),
                "venue" to report.venue.trim().take(160),
                "auditedDepartment" to report.auditedDepartment.trim().take(200),
                "auditScopeType" to safeScope,
                "invitedCount" to report.invitedCount.coerceAtLeast(0L),
                "presentCount" to report.presentCount.coerceAtLeast(0L),
                "quorumMet" to report.quorumMet,
                "approvedAgendas" to report.approvedAgendas.trim().take(2500),
                "findingExecution" to report.findingExecution.trim().take(2000),
                "findingParticipation" to report.findingParticipation.trim().take(2000),
                "findingMinutes" to report.findingMinutes.trim().take(2000),
                "findingFinancial" to report.findingFinancial.trim().take(2000),
                "rootCauses" to report.rootCauses.trim().take(2000),
                "riskRating" to report.riskRating,
                "overallAuditRating" to safeOverall,
                "correctiveActions" to report.correctiveActions.trim().take(4000),
                "auditorNamePlaceholder" to report.auditorNamePlaceholder.trim().take(120),
                "auditorTitle" to report.auditorTitle.trim().take(120),
                "auditorSignDate" to report.auditorSignDate.trim().take(40),
                "chairpersonNamePlaceholder" to report.chairpersonNamePlaceholder.trim().take(120),
                "approverTitle" to report.approverTitle.trim().take(120),
                "approverSignDate" to report.approverSignDate.trim().take(40),
                "status" to "submitted",
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "inspection_reports",
                documentId = docRef.id,
                payload = payload,
                labelAmharic = "የስብሰባ ኢንስፔክሽን ቅጽ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateInspectionReport(
        reportId: String,
        report: InspectionReport
    ): Result<Unit> {
        val path = "inspection_reports/$reportId"
        return try {
            requireUid()
            val safeTitle = report.meetingTitle.trim()
                .ifBlank { report.auditedDepartment.trim() }
                .ifBlank { "Internal Audit & Inspection Report" }
                .take(200)
            val safeScope = if (report.auditScopeType in listOf("regular", "emergency")) {
                report.auditScopeType
            } else "regular"
            val safeOverall = if (report.overallAuditRating in listOf("satisfactory", "needs_improvement", "unsatisfactory")) {
                report.overallAuditRating
            } else "satisfactory"
            val safeRisk = if (report.riskRating in listOf("low", "medium", "high")) {
                report.riskRating
            } else "medium"
            val safeStatus = if (report.status in listOf("submitted", "reviewed", "resolved")) {
                report.status
            } else "submitted"
            val updates = mapOf<String, Any>(
                "documentRefNo" to report.documentRefNo.trim().ifBlank { "EOTC/INT-AUDIT/File/2018" }.take(120),
                "meetingTitle" to safeTitle,
                "meetingDate" to report.meetingDate.trim().take(40),
                "auditTime" to report.auditTime.trim().take(60),
                "venue" to report.venue.trim().take(160),
                "auditedDepartment" to report.auditedDepartment.trim().take(200),
                "auditScopeType" to safeScope,
                "invitedCount" to report.invitedCount.coerceAtLeast(0L),
                "presentCount" to report.presentCount.coerceAtLeast(0L),
                "quorumMet" to report.quorumMet,
                "approvedAgendas" to report.approvedAgendas.trim().take(2500),
                "findingExecution" to report.findingExecution.trim().take(2000),
                "findingParticipation" to report.findingParticipation.trim().take(2000),
                "findingMinutes" to report.findingMinutes.trim().take(2000),
                "findingFinancial" to report.findingFinancial.trim().take(2000),
                "rootCauses" to report.rootCauses.trim().take(2000),
                "riskRating" to safeRisk,
                "overallAuditRating" to safeOverall,
                "correctiveActions" to report.correctiveActions.trim().take(4000),
                "auditorNamePlaceholder" to report.auditorNamePlaceholder.trim().take(120),
                "auditorTitle" to report.auditorTitle.trim().take(120),
                "auditorSignDate" to report.auditorSignDate.trim().take(40),
                "chairpersonNamePlaceholder" to report.chairpersonNamePlaceholder.trim().take(120),
                "approverTitle" to report.approverTitle.trim().take(120),
                "approverSignDate" to report.approverSignDate.trim().take(40),
                "status" to safeStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "inspection_reports",
                documentId = reportId,
                updates = updates,
                labelAmharic = "የኢንስፔክሽን ቅጽ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun overrideInspectionReport(
        reportId: String,
        riskRating: String,
        status: String,
        correctiveActions: String,
        overrideEntry: String?
    ): Result<Unit> {
        val path = "inspection_reports/$reportId"
        return try {
            requireUid()
            val updates = mutableMapOf<String, Any>(
                "riskRating" to riskRating,
                "status" to status,
                "correctiveActions" to correctiveActions.trim().take(4000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (overrideEntry != null) {
                updates["overrideHistory"] = overrideEntry.take(3000)
            }
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "inspection_reports",
                documentId = reportId,
                updates = updates,
                labelAmharic = "የኢንስፔክሽን ሁኔታ ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInspectionReport(reportId: String): Result<Unit> {
        val path = "inspection_reports/$reportId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "inspection_reports",
                documentId = reportId,
                labelAmharic = "የኢንስፔክሽን ቅጽ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- APPEND-ONLY DEPARTMENT ANNUAL PLAN & BUDGET DOCUMENTS ---

    fun observeDepartmentAnnualDocuments(): Flow<List<DepartmentAnnualDocument>> =
        observeWorkspaceCollection("department_annual_documents", DepartmentAnnualDocument::class.java)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    suspend fun addDepartmentAnnualDocument(doc: DepartmentAnnualDocument): Result<Unit> {
        var path = "department_annual_documents"
        return try {
            val uid = requireUid()
            val cleanPlan = doc.extractedPlan.trim().take(10000)
            val fallbackAnalysis = com.example.utils.AnnualPlanAnalyzer.analyzeRawText(
                fileName = doc.fileName.ifBlank { doc.documentTitle },
                rawText = cleanPlan
            )
            val finalWorkDesc = doc.workDescription.trim()
                .ifBlank { fallbackAnalysis.workDescription }
                .take(4000)
            val finalScheduleJson = doc.scheduledTasksJson.trim()
                .takeIf { it.isNotBlank() && it != "[]" }
                ?: fallbackAnalysis.scheduledTasksJson
            val cleanBudget = doc.extractedBudget.trim().take(10000)
            val cleanFileName = doc.fileName.trim().ifBlank { "annual_plan_budget.txt" }.take(240)
            val cleanDocTitle = doc.documentTitle.trim().ifBlank { cleanFileName }.take(200)

            val docRef = db.collection("department_annual_documents").document()
            path = docRef.path
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "department_annual_documents",
                documentId = docRef.id,
                payload = mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "departmentId" to doc.departmentId.trim().take(80),
                    "departmentName" to doc.departmentName.trim().take(160),
                    "fiscalYear" to doc.fiscalYear.trim().ifBlank { "2019 ዓ.ም" }.take(40),
                    "documentTitle" to cleanDocTitle,
                    "fileName" to cleanFileName,
                    "extractedPlan" to cleanPlan,
                    "extractedBudget" to cleanBudget,
                    "workDescription" to finalWorkDesc,
                    "scheduledTasksJson" to finalScheduleJson.take(16000),
                    "allocatedBudgetBirr" to doc.allocatedBudgetBirr.coerceAtLeast(0.0),
                    "uploadedByName" to doc.uploadedByName.trim().ifBlank { "Audit Admin" }.take(120),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የዓመቱ ተግባርና በጀት ሰነድ"
            )

            // Automatically analyze and update the target department's work description & plan aim
            val deptId = doc.departmentId.trim()
            if (deptId.isNotBlank() && finalWorkDesc.isNotBlank()) {
                val deptRef = db.collection("gibi_gubae_departments").document(deptId)
                val deptExists = runCatching { deptRef.get().await().exists() }.getOrDefault(false)
                val descSummary = cleanPlan.ifBlank { finalWorkDesc }.take(2000)
                val aimText = finalWorkDesc.take(1000)

                if (deptExists) {
                    val deptUpdates = mutableMapOf<String, Any>(
                        "workDescription" to finalWorkDesc,
                        "budgetFileName" to cleanFileName.take(200),
                        "budgetIntendedAim" to aimText,
                        "budgetFileSummary" to descSummary,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (doc.allocatedBudgetBirr > 0.0) {
                        deptUpdates["allocatedBudget"] = doc.allocatedBudgetBirr
                    }
                    runCatching {
                        OfflineFormSyncManager.updateDocument(
                            db = db,
                            collection = "gibi_gubae_departments",
                            documentId = deptId,
                            updates = deptUpdates,
                            labelAmharic = "የክፍሉ የሥራ መግለጫ ዝመና"
                        )
                    }
                } else if (deptId == ExecutiveOfficeIds.SECRETARIAT_ID) {
                    val sec = SeedData.officialSecretariatOffice()
                    val fullPayload = mapOf<String, Any>(
                        "workspaceId" to WORKSPACE_ID,
                        "code" to sec.code,
                        "amharicName" to sec.amharicName,
                        "englishName" to sec.englishName,
                        "subDivisions" to sec.subDivisions,
                        "sectors" to sec.sectors,
                        "leaderNamePlaceholder" to sec.leaderNamePlaceholder,
                        "secretaryNamePlaceholder" to sec.secretaryNamePlaceholder,
                        "bylawMandates" to sec.bylawMandates,
                        "allocatedBudget" to doc.allocatedBudgetBirr.coerceAtLeast(0.0),
                        "spentBudget" to 0.0,
                        "executionPercent" to 0.0,
                        "budgetFileName" to cleanFileName.take(200),
                        "budgetIntendedAim" to aimText,
                        "budgetFileSummary" to descSummary,
                        "workDescription" to finalWorkDesc,
                        "sortOrder" to sec.sortOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    runCatching {
                        OfflineFormSyncManager.setDocument(
                            db = db,
                            collection = "gibi_gubae_departments",
                            documentId = deptId,
                            payload = fullPayload,
                            labelAmharic = "የጽሕፈት ቤት የሥራ መግለጫ ዝመና"
                        )
                    }
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDepartmentAnnualScheduleJson(
        docId: String,
        scheduledTasksJson: String
    ): Result<Unit> {
        val path = "department_annual_documents/$docId"
        return try {
            requireUid()
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "department_annual_documents",
                documentId = docId,
                updates = mapOf(
                    "scheduledTasksJson" to scheduledTasksJson.take(16000),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የዓመታዊ ዕቅድ ክንውን ዝመና"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDepartmentAnnualDocument(docId: String): Result<Unit> {
        val path = "department_annual_documents/$docId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "department_annual_documents",
                documentId = docId,
                labelAmharic = "የዓመቱ ሰነድ መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Scrubs legacy raw PDF drawing operators/artifacts out of persisted annual documents
     * and department summary fields so corrupted text never reappears on dashboards or exports.
     */
    suspend fun cleanCorruptedAnnualDocuments(
        docs: List<DepartmentAnnualDocument>,
        departments: List<GibiGubaeDepartment>
    ): Result<Int> {
        return try {
            requireUid()
            var cleanedCount = 0
            docs.forEach { doc ->
                val updates = mutableMapOf<String, Any>()
                if (com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(doc.workDescription)) {
                    updates["workDescription"] = com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(doc.workDescription).take(4000)
                }
                if (com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(doc.extractedPlan)) {
                    updates["extractedPlan"] = com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(doc.extractedPlan).take(12000)
                }
                if (com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(doc.extractedBudget)) {
                    updates["extractedBudget"] = com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(doc.extractedBudget).take(12000)
                }
                val (cleanedJson, removedCount) = com.example.utils.AnnualPlanAnalyzer.cleanScheduledTasksJson(doc.scheduledTasksJson)
                if (removedCount > 0) {
                    updates["scheduledTasksJson"] = cleanedJson.take(16000)
                }
                if (updates.isNotEmpty() && doc.id.isNotBlank()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    OfflineFormSyncManager.updateDocument(
                        db = db,
                        collection = "department_annual_documents",
                        documentId = doc.id,
                        updates = updates,
                        labelAmharic = "የተበላሸ ሰነድ ጽሑፍ ማጽዳት"
                    )
                    cleanedCount++
                }
            }
            departments.forEach { dept ->
                val updates = mutableMapOf<String, Any>()
                if (com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(dept.workDescription)) {
                    updates["workDescription"] = com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(dept.workDescription).take(4000)
                }
                if (com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(dept.budgetFileSummary)) {
                    updates["budgetFileSummary"] = com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(dept.budgetFileSummary).take(2000)
                }
                if (com.example.utils.AnnualPlanAnalyzer.hasCorruptedPdfText(dept.budgetIntendedAim)) {
                    updates["budgetIntendedAim"] = com.example.utils.AnnualPlanAnalyzer.sanitizeDisplayText(dept.budgetIntendedAim).take(1000)
                }
                if (updates.isNotEmpty() && dept.id.isNotBlank()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    OfflineFormSyncManager.updateDocument(
                        db = db,
                        collection = "gibi_gubae_departments",
                        documentId = dept.id,
                        updates = updates,
                        labelAmharic = "የክፍል መግለጫ ማጽዳት"
                    )
                    cleanedCount++
                }
            }
            Result.success(cleanedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "department_annual_documents")
            Result.failure(e)
        }
    }

    // --- MONTHLY CONSOLIDATED INTERNAL AUDIT SUMMARY REPORTS (የወርሃዊ ውስጣዊ ኦዲትና ቁጥጥር ማጠቃለያ ሪፖርት) ---

    fun observeMonthlyAuditSummaries(): Flow<List<MonthlyAuditSummaryReport>> =
        observeWorkspaceCollection("monthly_audit_summaries", MonthlyAuditSummaryReport::class.java)
            .map { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }

    suspend fun createMonthlyAuditSummary(report: MonthlyAuditSummaryReport): Result<Unit> {
        var path = "monthly_audit_summaries"
        return try {
            val uid = requireUid()
            val docRef = db.collection("monthly_audit_summaries").document()
            path = docRef.path
            val safeRating = if (report.overallCenterRating in listOf("satisfactory", "needs_improvement", "unsatisfactory")) {
                report.overallCenterRating
            } else "satisfactory"
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "monthly_audit_summaries",
                documentId = docRef.id,
                payload = mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "documentRefNo" to report.documentRefNo.trim().ifBlank { "EOTC/INT-AUDIT/SUM-MONTHLY/2019" }.take(120),
                    "auditMonth" to report.auditMonth.trim().ifBlank { "መስከረም" }.take(40),
                    "fiscalYear" to report.fiscalYear.trim().ifBlank { "2019 ዓ.ም" }.take(40),
                    "completionDate" to report.completionDate.trim().take(40),
                    "auditedDepartmentsCount" to report.auditedDepartmentsCount.coerceIn(0L, 10L),
                    "executiveSummary" to report.executiveSummary.trim().take(3000),
                    "coverageNotes" to report.coverageNotes.trim().take(600),
                    "deptStatusTable" to report.deptStatusTable.trim().take(8000),
                    "quorumParticipationSummary" to report.quorumParticipationSummary.trim().take(2500),
                    "memberQuestionsTable" to report.memberQuestionsTable.trim().take(8000),
                    "legalitySummary" to report.legalitySummary.trim().take(2500),
                    "financeAssetSummary" to report.financeAssetSummary.trim().take(2500),
                    "followUpPlanSummary" to report.followUpPlanSummary.trim().take(2500),
                    "agendasTable" to report.agendasTable.trim().take(12000),
                    "rootCauseSummary" to report.rootCauseSummary.trim().take(2500),
                    "highRiskCount" to report.highRiskCount.coerceIn(0L, 10L),
                    "mediumRiskCount" to report.mediumRiskCount.coerceIn(0L, 10L),
                    "lowRiskCount" to report.lowRiskCount.coerceIn(0L, 10L),
                    "overallCenterRating" to safeRating,
                    "correctiveActionsTable" to report.correctiveActionsTable.trim().take(10000),
                    "leadAuditorName" to report.leadAuditorName.trim().take(120),
                    "leadAuditorTitle" to report.leadAuditorTitle.trim().take(120),
                    "leadAuditorDate" to report.leadAuditorDate.trim().take(40),
                    "auditHeadName" to report.auditHeadName.trim().take(120),
                    "auditHeadTitle" to report.auditHeadTitle.trim().take(120),
                    "auditHeadDate" to report.auditHeadDate.trim().take(40),
                    "centerDirectorName" to report.centerDirectorName.trim().take(120),
                    "centerDirectorTitle" to report.centerDirectorTitle.trim().take(120),
                    "centerDirectorDate" to report.centerDirectorDate.trim().take(40),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የወርሃዊ ኦዲት ማጠቃለያ ሪፖርት"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMonthlyAuditSummary(reportId: String, report: MonthlyAuditSummaryReport): Result<Unit> {
        val path = "monthly_audit_summaries/$reportId"
        return try {
            requireUid()
            val safeRating = if (report.overallCenterRating in listOf("satisfactory", "needs_improvement", "unsatisfactory")) {
                report.overallCenterRating
            } else "satisfactory"
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "monthly_audit_summaries",
                documentId = reportId,
                updates = mapOf(
                    "documentRefNo" to report.documentRefNo.trim().ifBlank { "EOTC/INT-AUDIT/SUM-MONTHLY/2019" }.take(120),
                    "auditMonth" to report.auditMonth.trim().ifBlank { "መስከረም" }.take(40),
                    "fiscalYear" to report.fiscalYear.trim().ifBlank { "2019 ዓ.ም" }.take(40),
                    "completionDate" to report.completionDate.trim().take(40),
                    "auditedDepartmentsCount" to report.auditedDepartmentsCount.coerceIn(0L, 10L),
                    "executiveSummary" to report.executiveSummary.trim().take(3000),
                    "coverageNotes" to report.coverageNotes.trim().take(600),
                    "deptStatusTable" to report.deptStatusTable.trim().take(8000),
                    "quorumParticipationSummary" to report.quorumParticipationSummary.trim().take(2500),
                    "memberQuestionsTable" to report.memberQuestionsTable.trim().take(8000),
                    "legalitySummary" to report.legalitySummary.trim().take(2500),
                    "financeAssetSummary" to report.financeAssetSummary.trim().take(2500),
                    "followUpPlanSummary" to report.followUpPlanSummary.trim().take(2500),
                    "agendasTable" to report.agendasTable.trim().take(12000),
                    "rootCauseSummary" to report.rootCauseSummary.trim().take(2500),
                    "highRiskCount" to report.highRiskCount.coerceIn(0L, 10L),
                    "mediumRiskCount" to report.mediumRiskCount.coerceIn(0L, 10L),
                    "lowRiskCount" to report.lowRiskCount.coerceIn(0L, 10L),
                    "overallCenterRating" to safeRating,
                    "correctiveActionsTable" to report.correctiveActionsTable.trim().take(10000),
                    "leadAuditorName" to report.leadAuditorName.trim().take(120),
                    "leadAuditorTitle" to report.leadAuditorTitle.trim().take(120),
                    "leadAuditorDate" to report.leadAuditorDate.trim().take(40),
                    "auditHeadName" to report.auditHeadName.trim().take(120),
                    "auditHeadTitle" to report.auditHeadTitle.trim().take(120),
                    "auditHeadDate" to report.auditHeadDate.trim().take(40),
                    "centerDirectorName" to report.centerDirectorName.trim().take(120),
                    "centerDirectorTitle" to report.centerDirectorTitle.trim().take(120),
                    "centerDirectorDate" to report.centerDirectorDate.trim().take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የወርሃዊ ኦዲት ማጠቃለያ ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMonthlyAuditSummary(reportId: String): Result<Unit> {
        val path = "monthly_audit_summaries/$reportId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "monthly_audit_summaries",
                documentId = reportId,
                labelAmharic = "የወርሃዊ ማጠቃለያ ሪፖርት መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- COURSE PROGRAM INSPECTION REPORTS (የኮርስ መርሃግብር ኢንስፔክሽን ሪፖርት) ---

    fun observeCourseInspectionReports(): Flow<List<CourseInspectionReport>> =
        observeWorkspaceCollection("course_inspection_reports", CourseInspectionReport::class.java)
            .map { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }

    suspend fun createCourseInspectionReport(report: CourseInspectionReport): Result<Unit> {
        var path = "course_inspection_reports"
        return try {
            val uid = requireUid()
            val docRef = db.collection("course_inspection_reports").document()
            path = docRef.path
            val safeRisk = if (report.riskRating in listOf("low", "medium", "high")) report.riskRating else "low"
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "course_inspection_reports",
                documentId = docRef.id,
                payload = mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "documentRefNo" to report.documentRefNo.trim().ifBlank { "DEPT/AUDIT/COURSE/0001/2019" }.take(120),
                    "reportDate" to report.reportDate.trim().ifBlank { "—" }.take(40),
                    "sessionTimeRange" to report.sessionTimeRange.trim().take(80),
                    "maleStudentCount" to report.maleStudentCount.coerceIn(0L, 10000L),
                    "femaleStudentCount" to report.femaleStudentCount.coerceIn(0L, 10000L),
                    "courseTitle" to report.courseTitle.trim().ifBlank { "የኮርስ መርሃግብር" }.take(200),
                    "teacherName" to report.teacherName.trim().take(120),
                    "batchName" to report.batchName.trim().take(80),
                    "auditObjective" to report.auditObjective.trim().take(1200),
                    "auditScope" to report.auditScope.trim().take(1200),
                    "findingScheduleCompliance" to report.findingScheduleCompliance.trim().take(2000),
                    "findingDogmaAlignment" to report.findingDogmaAlignment.trim().take(2000),
                    "findingTeacherPreparedness" to report.findingTeacherPreparedness.trim().take(2000),
                    "findingMaterialsQuality" to report.findingMaterialsQuality.trim().take(2000),
                    "findingBylawCompliance" to report.findingBylawCompliance.trim().take(2000),
                    "rootCauseOne" to report.rootCauseOne.trim().take(1500),
                    "rootCauseTwo" to report.rootCauseTwo.trim().take(1500),
                    "riskRating" to safeRisk,
                    "feedbackStrengths" to report.feedbackStrengths.trim().take(2000),
                    "feedbackGaps" to report.feedbackGaps.trim().take(2000),
                    "feedbackRecommendations" to report.feedbackRecommendations.trim().take(2000),
                    "auditorName" to report.auditorName.trim().take(120),
                    "auditorDate" to report.auditorDate.trim().take(40),
                    "approverName" to report.approverName.trim().take(120),
                    "approverDate" to report.approverDate.trim().take(40),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የኮርስ ኢንስፔክሽን ቅጽ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCourseInspectionReport(reportId: String, report: CourseInspectionReport): Result<Unit> {
        val path = "course_inspection_reports/$reportId"
        return try {
            requireUid()
            val safeRisk = if (report.riskRating in listOf("low", "medium", "high")) report.riskRating else "low"
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "course_inspection_reports",
                documentId = reportId,
                updates = mapOf(
                    "documentRefNo" to report.documentRefNo.trim().ifBlank { "DEPT/AUDIT/COURSE/0001/2019" }.take(120),
                    "reportDate" to report.reportDate.trim().ifBlank { "—" }.take(40),
                    "sessionTimeRange" to report.sessionTimeRange.trim().take(80),
                    "maleStudentCount" to report.maleStudentCount.coerceIn(0L, 10000L),
                    "femaleStudentCount" to report.femaleStudentCount.coerceIn(0L, 10000L),
                    "courseTitle" to report.courseTitle.trim().ifBlank { "የኮርስ መርሃግብር" }.take(200),
                    "teacherName" to report.teacherName.trim().take(120),
                    "batchName" to report.batchName.trim().take(80),
                    "auditObjective" to report.auditObjective.trim().take(1200),
                    "auditScope" to report.auditScope.trim().take(1200),
                    "findingScheduleCompliance" to report.findingScheduleCompliance.trim().take(2000),
                    "findingDogmaAlignment" to report.findingDogmaAlignment.trim().take(2000),
                    "findingTeacherPreparedness" to report.findingTeacherPreparedness.trim().take(2000),
                    "findingMaterialsQuality" to report.findingMaterialsQuality.trim().take(2000),
                    "findingBylawCompliance" to report.findingBylawCompliance.trim().take(2000),
                    "rootCauseOne" to report.rootCauseOne.trim().take(1500),
                    "rootCauseTwo" to report.rootCauseTwo.trim().take(1500),
                    "riskRating" to safeRisk,
                    "feedbackStrengths" to report.feedbackStrengths.trim().take(2000),
                    "feedbackGaps" to report.feedbackGaps.trim().take(2000),
                    "feedbackRecommendations" to report.feedbackRecommendations.trim().take(2000),
                    "auditorName" to report.auditorName.trim().take(120),
                    "auditorDate" to report.auditorDate.trim().take(40),
                    "approverName" to report.approverName.trim().take(120),
                    "approverDate" to report.approverDate.trim().take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የኮርስ ኢንስፔክሽን ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCourseInspectionReport(reportId: String): Result<Unit> {
        val path = "course_inspection_reports/$reportId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "course_inspection_reports",
                documentId = reportId,
                labelAmharic = "የኮርስ ኢንስፔክሽን መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- TRAINING REPORTS INSIDE OPERATIONS AUDIT (የስልጠና ሪፖርት) ---

    fun observeTrainingReports(): Flow<List<TrainingReport>> =
        observeWorkspaceCollection("training_reports", TrainingReport::class.java)
            .map { list -> list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L } }

    suspend fun createTrainingReport(report: TrainingReport): Result<Unit> {
        var path = "training_reports"
        return try {
            val uid = requireUid()
            val docRef = db.collection("training_reports").document()
            path = docRef.path
            val safeRating = if (report.overallRating in listOf("excellent", "good", "needs_improvement")) {
                report.overallRating
            } else "good"
            OfflineFormSyncManager.setDocument(
                db = db,
                collection = "training_reports",
                documentId = docRef.id,
                payload = mapOf(
                    "workspaceId" to WORKSPACE_ID,
                    "documentRefNo" to report.documentRefNo.trim().ifBlank { "DEPT/AUDIT/TRAIN/0001/2019" }.take(120),
                    "trainingTitle" to report.trainingTitle.trim().ifBlank { "የስልጠና ሪፖርት" }.take(240),
                    "trainingDate" to report.trainingDate.trim().ifBlank { "—" }.take(40),
                    "trainingDuration" to report.trainingDuration.trim().take(80),
                    "venue" to report.venue.trim().take(160),
                    "organizerDepartment" to report.organizerDepartment.trim().take(160),
                    "trainerName" to report.trainerName.trim().take(120),
                    "targetAudience" to report.targetAudience.trim().take(160),
                    "maleParticipants" to report.maleParticipants.coerceIn(0L, 50000L),
                    "femaleParticipants" to report.femaleParticipants.coerceIn(0L, 50000L),
                    "trainingObjectives" to report.trainingObjectives.trim().take(2000),
                    "topicsCovered" to report.topicsCovered.trim().take(3000),
                    "auditEvaluation" to report.auditEvaluation.trim().take(2500),
                    "strengths" to report.strengths.trim().take(2000),
                    "gapsAndChallenges" to report.gapsAndChallenges.trim().take(2000),
                    "recommendations" to report.recommendations.trim().take(2000),
                    "overallRating" to safeRating,
                    "attachmentBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                        report.attachmentBase64,
                        590_000
                    ),
                    "auditorName" to report.auditorName.trim().take(120),
                    "approverName" to report.approverName.trim().take(120),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የስልጠና ሪፖርት"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTrainingReport(reportId: String, report: TrainingReport): Result<Unit> {
        val path = "training_reports/$reportId"
        return try {
            requireUid()
            val safeRating = if (report.overallRating in listOf("excellent", "good", "needs_improvement")) {
                report.overallRating
            } else "good"
            OfflineFormSyncManager.updateDocument(
                db = db,
                collection = "training_reports",
                documentId = reportId,
                updates = mapOf(
                    "documentRefNo" to report.documentRefNo.trim().ifBlank { "DEPT/AUDIT/TRAIN/0001/2019" }.take(120),
                    "trainingTitle" to report.trainingTitle.trim().ifBlank { "የስልጠና ሪፖርት" }.take(240),
                    "trainingDate" to report.trainingDate.trim().ifBlank { "—" }.take(40),
                    "trainingDuration" to report.trainingDuration.trim().take(80),
                    "venue" to report.venue.trim().take(160),
                    "organizerDepartment" to report.organizerDepartment.trim().take(160),
                    "trainerName" to report.trainerName.trim().take(120),
                    "targetAudience" to report.targetAudience.trim().take(160),
                    "maleParticipants" to report.maleParticipants.coerceIn(0L, 50000L),
                    "femaleParticipants" to report.femaleParticipants.coerceIn(0L, 50000L),
                    "trainingObjectives" to report.trainingObjectives.trim().take(2000),
                    "topicsCovered" to report.topicsCovered.trim().take(3000),
                    "auditEvaluation" to report.auditEvaluation.trim().take(2500),
                    "strengths" to report.strengths.trim().take(2000),
                    "gapsAndChallenges" to report.gapsAndChallenges.trim().take(2000),
                    "recommendations" to report.recommendations.trim().take(2000),
                    "overallRating" to safeRating,
                    "attachmentBase64" to com.example.utils.MediaAndExportUtils.capJoinedBase64Images(
                        report.attachmentBase64,
                        590_000
                    ),
                    "auditorName" to report.auditorName.trim().take(120),
                    "approverName" to report.approverName.trim().take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                labelAmharic = "የስልጠና ሪፖርት ማስተካከያ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrainingReport(reportId: String): Result<Unit> {
        val path = "training_reports/$reportId"
        return try {
            requireUid()
            OfflineFormSyncManager.deleteDocument(
                db = db,
                collection = "training_reports",
                documentId = reportId,
                labelAmharic = "የስልጠና ሪፖርት መሰረዝ"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- OWNER-ONLY ORGANIZED ARCHIVES & NON-DESTRUCTIVE FRESH START ---

    fun observeFiscalYearArchives(): Flow<List<FiscalYearArchive>> =
        observeWorkspaceCollection("fiscal_year_archives", FiscalYearArchive::class.java)
            .map { list -> list.sortedByDescending { it.createdAt?.seconds ?: 0L } }

    suspend fun saveFiscalYearArchive(archive: FiscalYearArchive): Result<String> {
        var path = "fiscal_year_archives"
        return try {
            val uid = requireUid()
            val docRef = db.collection("fiscal_year_archives").document()
            path = docRef.path
            val payload = mapOf(
                "workspaceId" to WORKSPACE_ID,
                "archiveTitle" to archive.archiveTitle.trim().take(200).ifBlank { "${archive.fiscalYear} መዝገብ ማኅደር" },
                "fiscalYear" to archive.fiscalYear.trim().take(40).ifBlank { "2019 ዓ.ም" },
                "nextFiscalYear" to archive.nextFiscalYear.trim().take(40).ifBlank { "2020 ዓ.ም" },
                "archivedDateLabel" to archive.archivedDateLabel.trim().take(80).ifBlank { "—" },
                "archivedByName" to archive.archivedByName.trim().take(120).ifBlank { "Owner" },
                "notes" to archive.notes.trim().take(1500),
                "totalRecordsCount" to archive.totalRecordsCount.coerceIn(0L, 1_000_000L),
                "totalIncomeBirr" to archive.totalIncomeBirr.coerceAtLeast(0.0),
                "totalExpenseBirr" to archive.totalExpenseBirr.coerceAtLeast(0.0),
                "gaApprovedBudgetBirr" to archive.gaApprovedBudgetBirr.coerceAtLeast(0.0),
                "breadRevenueBirr" to archive.breadRevenueBirr.coerceAtLeast(0.0),
                "categoryCountsJson" to archive.categoryCountsJson.ifBlank { "{}" }.take(8000),
                "organizedDataJson" to archive.organizedDataJson.ifBlank { "{}" }.take(800000),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Always persist directly to Firestore server so archive durability is confirmed
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteWorkspaceCollectionDocs(collectionName: String) {
        val snap = db.collection(collectionName)
            .whereEqualTo("workspaceId", WORKSPACE_ID)
            .get()
            .await()
        if (snap.isEmpty) return
        val docs = snap.documents
        var idx = 0
        while (idx < docs.size) {
            val end = (idx + 380).coerceAtMost(docs.size)
            val batch = db.batch()
            for (i in idx until end) {
                batch.delete(docs[i].reference)
            }
            batch.commit().await()
            idx = end
        }
    }

    /**
     * Owner-only Non-Destructive Fresh Start:
     * 1. First saves a complete, immutable organized archive snapshot into `fiscal_year_archives`.
     *    If archiving fails (e.g. offline), aborts immediately so zero data is ever lost.
     * 2. Resets active operational cycle collections back to clean defaults (10 departments + ጽሕፈት ቤት
     *    at 0 budget/execution, fresh 31 official strategic tasks, clean active forms) while keeping
     *    all users, roles, bylaws, owner governance, custom logo, and every saved archive 100% intact.
     */
    suspend fun performNonDestructiveFreshStart(
        options: FreshStartResetOptions,
        archive: FiscalYearArchive,
        currentSettings: SystemSettings
    ): Result<String> {
        return try {
            val uid = requireUid()
            if (!OfflineFormSyncManager.isCurrentlyOnline()) {
                return Result.failure(
                    IllegalStateException("ከመነሻው አዲስ ጅማሬ ከመጀመርዎ በፊት መረጃውን ወደ ዳታቤዝ ማኅደር ለማስቀመጥ የኢንተርኔት ግንኙነት ያስፈልጋል።")
                )
            }

            // STEP 1: Persist complete organized archive FIRST — abort on any failure
            val archiveId = saveFiscalYearArchive(archive).getOrElse { err ->
                return Result.failure(err)
            }

            // STEP 2: Clear operational cycle collections (already safely archived above)
            val operationalCollections = mutableListOf(
                "strategic_plan_tasks",
                "monthly_action_plans",
                "department_annual_documents",
                "budget_requests",
                "inspection_reports",
                "monthly_audit_summaries",
                "course_inspection_reports",
                "training_reports",
                "finance_ledger",
                "bread_daily_reports",
                "bread_merchant_logs",
                "bread_merchant_sheets"
            )
            if (options.resetAssets) {
                operationalCollections.add("fixed_assets")
                operationalCollections.add("development_assets")
            }
            if (options.resetTeamRoster) {
                operationalCollections.add("team_rosters")
            }
            if (options.resetBroadcastsAndTeachings) {
                operationalCollections.add("broadcasts")
                operationalCollections.add("spiritual_teachings")
            }
            if (options.resetCustomForms) {
                operationalCollections.add("dynamic_form_submissions")
                operationalCollections.add("dynamic_forms")
            }

            operationalCollections.forEach { col ->
                deleteWorkspaceCollectionDocs(col)
            }

            // STEP 3: Reset 10 Official Departments + Secretariat (ጽሕፈት ቤት) back to clean defaults
            val deptSnap = db.collection("gibi_gubae_departments")
                .whereEqualTo("workspaceId", WORKSPACE_ID)
                .get()
                .await()
            val existingDeptIds = deptSnap.documents.map { it.id }.toSet()
            val deptBatch = db.batch()
            deptSnap.documents.forEach { doc ->
                deptBatch.update(
                    doc.reference,
                    mapOf(
                        "allocatedBudget" to 0.0,
                        "spentBudget" to 0.0,
                        "executionPercent" to 0.0,
                        "budgetFileName" to "",
                        "budgetIntendedAim" to "",
                        "budgetFileSummary" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val defaultUnits = listOf(SeedData.officialSecretariatOffice()) + SeedData.officialDepartments()
            defaultUnits.forEach { unit ->
                if (unit.id !in existingDeptIds) {
                    deptBatch.set(
                        db.collection("gibi_gubae_departments").document(unit.id),
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "code" to unit.code,
                            "amharicName" to unit.amharicName,
                            "englishName" to unit.englishName,
                            "subDivisions" to unit.subDivisions,
                            "sectors" to unit.sectors,
                            "leaderNamePlaceholder" to unit.leaderNamePlaceholder,
                            "secretaryNamePlaceholder" to unit.secretaryNamePlaceholder,
                            "bylawMandates" to unit.bylawMandates,
                            "allocatedBudget" to 0.0,
                            "spentBudget" to 0.0,
                            "executionPercent" to 0.0,
                            "budgetFileName" to "",
                            "budgetIntendedAim" to "",
                            "budgetFileSummary" to "",
                            "sortOrder" to unit.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            deptBatch.commit().await()

            // STEP 4: Re-seed fresh default 31 Official Strategic Plan Tasks (0% progress)
            val tasksBatch = db.batch()
            SeedData.strategicPlanTasks(uid).forEach { t ->
                tasksBatch.set(
                    db.collection("strategic_plan_tasks").document(t.id),
                    mapOf(
                        "workspaceId" to WORKSPACE_ID,
                        "divisionCode" to t.divisionCode,
                        "taskCode" to t.taskCode,
                        "departmentId" to t.departmentId,
                        "titleAmharic" to t.titleAmharic,
                        "kpiMetric" to t.kpiMetric,
                        "weightPoints" to t.weightPoints,
                        "targetCount" to t.targetCount,
                        "q1Done" to 0.0,
                        "q2Done" to 0.0,
                        "q3Done" to 0.0,
                        "q4Done" to 0.0,
                        "status" to "not_started",
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (options.resetTeamRoster) {
                SeedData.initialTeamRosterSlots(uid).forEach { member ->
                    tasksBatch.set(
                        db.collection("team_rosters").document(member.id),
                        mapOf(
                            "workspaceId" to WORKSPACE_ID,
                            "section" to member.section,
                            "roleTitle" to member.roleTitle,
                            "memberNamePlaceholder" to member.memberNamePlaceholder,
                            "phone" to member.phone,
                            "batchDepartment" to member.batchDepartment,
                            "assignedDuties" to member.assignedDuties,
                            "shiftDay" to member.shiftDay,
                            "sortOrder" to member.sortOrder,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            tasksBatch.commit().await()

            // STEP 5: Update System Settings for the fresh new fiscal year (preserving logo, owner, mission/vision)
            val newFiscalYear = options.nextFiscalYear.trim().take(40).ifBlank { "2020 ዓ.ም" }
            val updatedSettings = currentSettings.copy(
                fiscalYear = newFiscalYear,
                gaApprovedBudget = 0.0,
                gaMinutesRef = ""
            )
            saveSystemSettings(updatedSettings).getOrThrow()

            Result.success(archiveId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "fiscal_year_archives")
            Result.failure(e)
        }
    }
}

