package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.SubscriptionFeed
import com.example.domain.model.TorrentResource
import com.example.domain.parser.MagnetUriParser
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

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "必須先登入 Google 帳號才能存取雲端同步" }
        return uid
    }

    fun observeBookmarks(userId: String): Flow<List<TorrentResource>> = flow {
        require(userId.isNotBlank()) { "userId 不可為空" }
        val uid = requireUserId()
        check(uid == userId) { "使用者帳號已變更" }
        val path = "users/$userId/bookmarks"
        emitAll(
            db.collection("users").document(userId).collection("bookmarks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudBookmark::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFeeds(userId: String): Flow<List<SubscriptionFeed>> = flow {
        require(userId.isNotBlank()) { "userId 不可為空" }
        val uid = requireUserId()
        check(uid == userId) { "使用者帳號已變更" }
        val path = "users/$userId/feeds"
        emitAll(
            db.collection("users").document(userId).collection("feeds")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudFeed::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertBookmark(resource: TorrentResource): Result<Unit> {
        val docId = MagnetUriParser.sanitizeFirestoreId(resource.infoHash)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bookmarks/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(CloudBookmark.toUpdateMap(resource)).await()
            } else {
                docRef.set(CloudBookmark.toCreateMap(uid, resource)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBookmarkTagAndNotes(
        infoHash: String,
        tag: String,
        notes: String?
    ): Result<Unit> {
        val docId = MagnetUriParser.sanitizeFirestoreId(infoHash)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bookmarks/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "tag" to tag.take(50).ifBlank { "待下載" },
                "notes" to notes?.take(1000)?.takeIf { it.isNotBlank() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val cleanPayload = payload.filterValues { it != null } as Map<String, Any>
            docRef.update(cleanPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBookmark(infoHash: String): Result<Unit> {
        val docId = MagnetUriParser.sanitizeFirestoreId(infoHash)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/bookmarks/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("bookmarks").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertFeed(feed: SubscriptionFeed): Result<Unit> {
        val docId = MagnetUriParser.sanitizeFirestoreId(feed.id)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/feeds/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("feeds").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to feed.name.take(120).ifBlank { "Custom Feed" },
                        "url" to feed.url.take(1000),
                        "feedType" to feed.feedType.name,
                        "enabled" to feed.enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(CloudFeed.toCreateMap(uid, feed)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFeed(feedId: String): Result<Unit> {
        val docId = MagnetUriParser.sanitizeFirestoreId(feedId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/feeds/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("feeds").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
