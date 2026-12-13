package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.catalog.VerifiedClinicalCatalog
import com.example.data.catalog.VerifiedExternalAnatomyCatalog
import com.example.data.model.AnatomySourcePolicyRecord
import com.example.data.model.CaseAttemptRecord
import com.example.data.model.CustomResourceRecord
import com.example.data.model.DataSourceRegistryEntry
import com.example.data.model.ErrorReportRecord
import com.example.data.model.FlashcardProgressRecord
import com.example.data.model.OwnerIntegrationCredentialRecord
import com.example.data.model.SubscriptionRecord
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AppRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val BOOTSTRAPPED_OWNER_EMAIL = "mostafa2006m10@gmail.com"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun isVerifiedOwnerSession(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(BOOTSTRAPPED_OWNER_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    suspend fun getCurrentUserIdToken(): String? {
        return try {
            auth.currentUser?.getIdToken(false)?.await()?.token
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkOwnerAdminAccess(uid: String): Boolean {
        if (isVerifiedOwnerSession()) return true
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureUserProfile(
        uid: String,
        displayName: String,
        email: String,
        defaultLanguage: String = "ar"
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Refusing cross-user profile creation" }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Radiology Student" }.take(120)
                val safeEmail = email.trim().ifBlank { "student@rtmustafaa.app" }.take(200)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "role" to "student",
                    "preferredLanguage" to if (defaultLanguage == "en") "en" else "ar",
                    "completedLessonsCount" to 0L,
                    "casesSolvedCount" to 0L,
                    "casesCorrectCount" to 0L,
                    "flashcardsReviewedCount" to 0L,
                    "streakDays" to 1L,
                    "achievements" to emptyList<String>(),
                    "recentLessons" to emptyList<String>(),
                    "recentCases" to emptyList<String>(),
                    "bookmarkedIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun seedInitialDataSourcesIfOwner(): Result<Unit> {
        if (!isVerifiedOwnerSession()) return Result.success(Unit)
        val path = "data_sources"
        return try {
            val existing = db.collection(path).limit(1).get().await()
            if (existing.isEmpty) {
                VerifiedClinicalCatalog.defaultDataSources.forEach { src ->
                    val payload = mapOf(
                        "sourceTitle" to src.sourceTitle,
                        "provider" to src.provider,
                        "originalUrl" to src.originalUrl,
                        "datasetIdentifier" to src.datasetIdentifier,
                        "license" to src.license,
                        "attributionText" to src.attributionText,
                        "commercialUseAllowed" to src.commercialUseAllowed,
                        "accessMethod" to src.accessMethod,
                        "lastVerifiedDate" to src.lastVerifiedDate,
                        "published" to src.published,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection(path).document(src.id).set(payload).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeCaseAttempts(userId: String): Flow<List<CaseAttemptRecord>> = flow {
        val path = "users/$userId/case_attempts"
        emitAll(
            db.collection("users").document(userId).collection("case_attempts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CaseAttemptRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeFlashcardProgress(userId: String): Flow<List<FlashcardProgressRecord>> = flow {
        val path = "users/$userId/flashcard_progress"
        emitAll(
            db.collection("users").document(userId).collection("flashcard_progress")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FlashcardProgressRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePublishedDataSources(): Flow<List<DataSourceRegistryEntry>> = flow {
        val uid = requireUserId()
        val path = "data_sources"
        emitAll(
            db.collection(path)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DataSourceRegistryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllDataSourcesForOwner(): Flow<List<DataSourceRegistryEntry>> = flow {
        val uid = requireUserId()
        val path = "data_sources"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DataSourceRegistryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observePublishedCustomResources(): Flow<List<CustomResourceRecord>> = flow {
        val uid = requireUserId()
        val path = "custom_resources"
        emitAll(
            db.collection(path)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomResourceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllCustomResourcesForOwner(): Flow<List<CustomResourceRecord>> = flow {
        val uid = requireUserId()
        val path = "custom_resources"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomResourceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeErrorReports(userId: String, asOwner: Boolean): Flow<List<ErrorReportRecord>> = flow {
        val path = "error_reports"
        val query = if (asOwner) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ErrorReportRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeUserSubscription(userId: String): Flow<SubscriptionRecord?> = flow {
        val path = "subscriptions/$userId"
        emitAll(
            db.collection("subscriptions").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(SubscriptionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeAllStudentsForOwner(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllSubscriptionsForOwner(): Flow<List<SubscriptionRecord>> = flow {
        val uid = requireUserId()
        val path = "subscriptions"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubscriptionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun updatePreferredLanguage(userId: String, langCode: String): Result<Unit> =
        safeUpdateUser(userId, mapOf("preferredLanguage" to if (langCode == "en") "en" else "ar"))

    suspend fun recordLessonActivity(userId: String, lessonTitle: String, currentRecent: List<String>, incrementCount: Boolean): Result<Unit> {
        val updated = (listOf(lessonTitle) + currentRecent.filterNot { it == lessonTitle }).take(10)
        val fields = mutableMapOf<String, Any>(
            "recentLessons" to updated,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (incrementCount) {
            fields["completedLessonsCount"] = FieldValue.increment(1L)
        }
        return safeUpdateUser(userId, fields)
    }

    suspend fun toggleBookmark(userId: String, itemId: String, currentBookmarks: List<String>): Result<Unit> {
        val updated = if (itemId in currentBookmarks) {
            currentBookmarks.filterNot { it == itemId }
        } else {
            (listOf(itemId) + currentBookmarks).take(100)
        }
        return safeUpdateUser(
            userId,
            mapOf("bookmarkedIds" to updated, "updatedAt" to FieldValue.serverTimestamp())
        )
    }

    suspend fun recordCaseAttempt(
        userId: String,
        caseId: String,
        caseTitle: String,
        selectedIndex: Int,
        correct: Boolean,
        hintsUsed: Int,
        responseTimeSec: Int,
        currentRecentCases: List<String>,
        currentAchievements: List<String>,
        currentSolvedCount: Long
    ): Result<Unit> {
        val attemptPath = "users/$userId/case_attempts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user attempt write" }
            val docRef = db.collection("users").document(uid).collection("case_attempts").document()
            val payload = mapOf(
                "userId" to uid,
                "caseId" to caseId.take(128),
                "selectedIndex" to selectedIndex.coerceIn(0, 10).toLong(),
                "correct" to correct,
                "hintsUsed" to hintsUsed.coerceIn(0, 10).toLong(),
                "responseTimeSec" to responseTimeSec.coerceIn(0, 86400).toLong(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            val updatedRecent = (listOf(caseTitle) + currentRecentCases.filterNot { it == caseTitle }).take(10)
            val newAchievements = currentAchievements.toMutableList()
            if (currentSolvedCount + 1L >= 1L && "First Case Solved" !in newAchievements) {
                newAchievements.add("First Case Solved")
            }
            if (correct && hintsUsed == 0 && "Sharp Radiologist" !in newAchievements) {
                newAchievements.add("Sharp Radiologist")
            }

            val userUpdates = mutableMapOf<String, Any>(
                "casesSolvedCount" to FieldValue.increment(1L),
                "recentCases" to updatedRecent,
                "achievements" to newAchievements.take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (correct) {
                userUpdates["casesCorrectCount"] = FieldValue.increment(1L)
            }
            db.collection("users").document(uid).update(userUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, attemptPath)
            Result.failure(e)
        }
    }

    suspend fun saveFlashcardProgress(
        userId: String,
        cardId: String,
        confidence: String,
        saved: Boolean,
        nextIntervalDays: Int
    ): Result<Unit> {
        val path = "users/$userId/flashcard_progress/$cardId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid)
                .collection("flashcard_progress").document(cardId)
            val existing = docRef.get().await()
            val nextMs = System.currentTimeMillis() + nextIntervalDays * 86_400_000L
            val safeConfidence = if (confidence == "know") "know" else "review"

            if (!existing.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "cardId" to cardId,
                        "confidence" to safeConfidence,
                        "saved" to saved,
                        "reviewCount" to 1L,
                        "nextReviewEpochMs" to nextMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "confidence" to safeConfidence,
                        "saved" to saved,
                        "reviewCount" to FieldValue.increment(1L),
                        "nextReviewEpochMs" to nextMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "flashcardsReviewedCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun submitErrorReport(
        userId: String,
        targetId: String,
        targetType: String,
        description: String
    ): Result<Unit> {
        val path = "error_reports"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanDesc = description.trim()
            require(cleanDesc.length >= 5) { "Report description must be at least 5 characters." }
            val docRef = db.collection(path).document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "targetId" to targetId.take(128),
                    "targetType" to targetType.take(60),
                    "description" to cleanDesc.take(1000),
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- OWNER ADMIN MUTATIONS (enforced server-side by firestore.rules isOwnerAdmin()) ---

    suspend fun upsertDataSource(entry: DataSourceRegistryEntry): Result<Unit> {
        val id = entry.id.ifBlank { "src_${System.currentTimeMillis()}" }
        val path = "data_sources/$id"
        return try {
            requireUserId()
            val docRef = db.collection("data_sources").document(id)
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "sourceTitle" to entry.sourceTitle.take(160),
                        "provider" to entry.provider.take(120),
                        "originalUrl" to entry.originalUrl.take(500),
                        "datasetIdentifier" to entry.datasetIdentifier.take(160),
                        "license" to entry.license.take(160),
                        "attributionText" to entry.attributionText.take(500),
                        "commercialUseAllowed" to entry.commercialUseAllowed,
                        "accessMethod" to entry.accessMethod.take(120),
                        "lastVerifiedDate" to entry.lastVerifiedDate.take(40),
                        "published" to entry.published,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "sourceTitle" to entry.sourceTitle.take(160),
                        "provider" to entry.provider.take(120),
                        "originalUrl" to entry.originalUrl.take(500),
                        "datasetIdentifier" to entry.datasetIdentifier.take(160),
                        "license" to entry.license.take(160),
                        "attributionText" to entry.attributionText.take(500),
                        "commercialUseAllowed" to entry.commercialUseAllowed,
                        "accessMethod" to entry.accessMethod.take(120),
                        "lastVerifiedDate" to entry.lastVerifiedDate.take(40),
                        "published" to entry.published,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDataSource(sourceId: String): Result<Unit> {
        val path = "data_sources/$sourceId"
        return try {
            requireUserId()
            db.collection("data_sources").document(sourceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCustomResource(resource: CustomResourceRecord): Result<Unit> {
        val id = resource.id.ifBlank { "res_${System.currentTimeMillis()}" }
        val path = "custom_resources/$id"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("custom_resources").document(id)
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "resourceType" to resource.resourceType,
                        "titleEn" to resource.titleEn.take(200),
                        "titleAr" to resource.titleAr.take(200),
                        "bodyEn" to resource.bodyEn.take(2000),
                        "bodyAr" to resource.bodyAr.take(2000),
                        "modality" to resource.modality.take(40),
                        "bodyRegion" to resource.bodyRegion.take(80),
                        "sourceUrl" to resource.sourceUrl.take(500),
                        "license" to resource.license.take(160),
                        "attribution" to resource.attribution.take(400),
                        "accessTier" to resource.accessTier,
                        "published" to resource.published,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "resourceType" to resource.resourceType,
                        "titleEn" to resource.titleEn.take(200),
                        "titleAr" to resource.titleAr.take(200),
                        "bodyEn" to resource.bodyEn.take(2000),
                        "bodyAr" to resource.bodyAr.take(2000),
                        "modality" to resource.modality.take(40),
                        "bodyRegion" to resource.bodyRegion.take(80),
                        "sourceUrl" to resource.sourceUrl.take(500),
                        "license" to resource.license.take(160),
                        "attribution" to resource.attribution.take(400),
                        "accessTier" to resource.accessTier,
                        "published" to resource.published,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCustomResourcePublish(resourceId: String, published: Boolean): Result<Unit> {
        val path = "custom_resources/$resourceId"
        return try {
            requireUserId()
            db.collection("custom_resources").document(resourceId).update(
                mapOf("published" to published, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setStudentSubscription(targetUserId: String, tier: String, status: String): Result<Unit> {
        val path = "subscriptions/$targetUserId"
        return try {
            val adminUid = requireUserId()
            val docRef = db.collection("subscriptions").document(targetUserId)
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "userId" to targetUserId,
                        "tier" to tier,
                        "status" to status,
                        "updatedBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "tier" to tier,
                        "status" to status,
                        "updatedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveErrorReport(reportId: String): Result<Unit> {
        val path = "error_reports/$reportId"
        return try {
            requireUserId()
            db.collection("error_reports").document(reportId).update(
                mapOf("status" to "resolved", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun seedInitialExternalAnatomyPoliciesIfOwner(): Result<Unit> {
        if (!isVerifiedOwnerSession()) return Result.success(Unit)
        val policyCol = "anatomy_source_policies"
        val credCol = "owner_integrations"
        return try {
            val existingPolicies = db.collection(policyCol).limit(1).get().await()
            if (existingPolicies.isEmpty) {
                VerifiedExternalAnatomyCatalog.defaultSourcePolicies.forEach { p ->
                    db.collection(policyCol).document(p.id).set(
                        mapOf(
                            "sourceKey" to p.sourceKey,
                            "sourceName" to p.sourceName,
                            "provider" to p.provider,
                            "originalUrl" to p.originalUrl,
                            "resourceCategory" to p.resourceCategory,
                            "licenseStatus" to p.licenseStatus,
                            "embeddingPermitted" to p.embeddingPermitted,
                            "commercialUsePermitted" to p.commercialUsePermitted,
                            "embedUrl" to p.embedUrl,
                            "accessTier" to p.accessTier,
                            "connectionStatus" to p.connectionStatus,
                            "connectionDetail" to p.connectionDetail,
                            "lastVerifiedAt" to p.lastVerifiedAt,
                            "published" to p.published,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            val existingCreds = db.collection(credCol).limit(1).get().await()
            if (existingCreds.isEmpty) {
                VerifiedExternalAnatomyCatalog.defaultOwnerIntegrations.forEach { c ->
                    db.collection(credCol).document(c.id).set(
                        mapOf(
                            "sourceKey" to c.sourceKey,
                            "developerKey" to c.developerKey,
                            "backendProxyUrl" to c.backendProxyUrl,
                            "biodigitalModelId" to c.biodigitalModelId,
                            "apiAuthVerified" to c.apiAuthVerified,
                            "viewerLoadVerified" to c.viewerLoadVerified,
                            "lastTestStatus" to c.lastTestStatus,
                            "lastTestHttpCode" to c.lastTestHttpCode,
                            "lastTestDetail" to c.lastTestDetail,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, policyCol)
            Result.failure(e)
        }
    }

    fun observePublishedAnatomyPolicies(): Flow<List<AnatomySourcePolicyRecord>> = flow {
        val uid = requireUserId()
        val path = "anatomy_source_policies"
        emitAll(
            db.collection(path)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AnatomySourcePolicyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllAnatomyPoliciesForOwner(): Flow<List<AnatomySourcePolicyRecord>> = flow {
        val uid = requireUserId()
        val path = "anatomy_source_policies"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AnatomySourcePolicyRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeOwnerIntegrations(): Flow<List<OwnerIntegrationCredentialRecord>> = flow {
        val uid = requireUserId()
        val path = "owner_integrations"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OwnerIntegrationCredentialRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun upsertAnatomySourcePolicy(policy: AnatomySourcePolicyRecord): Result<Unit> {
        val id = policy.id.ifBlank { policy.sourceKey }.take(128)
        val path = "anatomy_source_policies/$id"
        return try {
            requireUserId()
            val docRef = db.collection("anatomy_source_policies").document(id)
            val exists = docRef.get().await().exists()
            val baseMap = mutableMapOf<String, Any>(
                "sourceKey" to policy.sourceKey.take(64),
                "sourceName" to policy.sourceName.take(160),
                "provider" to policy.provider.take(160),
                "originalUrl" to policy.originalUrl.take(500),
                "resourceCategory" to policy.resourceCategory.take(120),
                "licenseStatus" to policy.licenseStatus.take(300),
                "embeddingPermitted" to policy.embeddingPermitted,
                "commercialUsePermitted" to policy.commercialUsePermitted,
                "embedUrl" to policy.embedUrl.take(500),
                "accessTier" to if (policy.accessTier == "pro") "pro" else "free",
                "connectionStatus" to policy.connectionStatus.take(60),
                "connectionDetail" to policy.connectionDetail.take(600),
                "lastVerifiedAt" to policy.lastVerifiedAt.take(60),
                "published" to policy.published,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!exists) {
                baseMap["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseMap).await()
            } else {
                docRef.update(baseMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertOwnerIntegration(record: OwnerIntegrationCredentialRecord): Result<Unit> {
        val id = record.id.ifBlank { record.sourceKey }.take(128)
        val path = "owner_integrations/$id"
        return try {
            requireUserId()
            val docRef = db.collection("owner_integrations").document(id)
            val exists = docRef.get().await().exists()
            val baseMap = mutableMapOf<String, Any>(
                "sourceKey" to record.sourceKey.take(64),
                "developerKey" to record.developerKey.take(256),
                "backendProxyUrl" to record.backendProxyUrl.take(500),
                "biodigitalModelId" to record.biodigitalModelId.take(256),
                "apiAuthVerified" to record.apiAuthVerified,
                "viewerLoadVerified" to record.viewerLoadVerified,
                "lastTestStatus" to record.lastTestStatus.take(80),
                "lastTestHttpCode" to record.lastTestHttpCode.coerceIn(0L, 999L),
                "lastTestDetail" to record.lastTestDetail.take(800),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!exists) {
                baseMap["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseMap).await()
            } else {
                docRef.update(baseMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun safeUpdateUser(userId: String, fields: Map<String, Any>): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile update" }
            val payload = fields.toMutableMap()
            if ("updatedAt" !in payload) payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
