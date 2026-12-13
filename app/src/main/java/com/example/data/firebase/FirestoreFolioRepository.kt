package com.example.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.FolioAssets
import com.example.data.model.FolioSettings
import com.example.data.model.NoteEntity
import com.example.data.model.SortOrder
import com.example.platform.firebase.OperationType
import com.example.platform.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "raw_dev",
    val avatar: String = "🦊",
    val themeName: String = "Warm Cream",
    val themeAccentHex: String = "#EDE8D0",
    val themeBgHex: String = "#000000",
    val fontKey: String = "sans",
    val fontLabel: String = "Inter Sans",
    val sortOrder: String = "newest",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreNoteDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "UNTITLED NOTE",
    val dateLabel: String = "",
    val fullDate: String = "",
    val category: String = "Design",
    val pinned: Boolean = false,
    val coverId: String = "concrete",
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toNoteEntity(customCoverPath: String? = null): NoteEntity {
        val createdMs = createdAt?.toDate()?.time ?: 0L
        val updatedMs = updatedAt?.toDate()?.time ?: createdMs
        return NoteEntity(
            id = id,
            title = title.ifBlank { "UNTITLED NOTE" },
            dateLabel = dateLabel.ifBlank { FolioAssets.currentDateLabels().first },
            fullDate = fullDate.ifBlank { FolioAssets.currentDateLabels().second },
            category = category.ifBlank { "Design" },
            pinned = pinned,
            coverId = coverId.ifBlank { "concrete" },
            customCoverPath = customCoverPath,
            createdAt = createdMs,
            updatedAt = updatedMs,
            body = body
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreFocusSessionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val goalActivity: String = "Sketch",
    val durationMinutes: Long = 15L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

class FirestoreFolioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    // Convenience constructor resolving the provisioned named database ID (NEVER "(default)")
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing Firestore."
        }
        return uid
    }

    private fun isValidDocId(id: String): Boolean =
        id.isNotBlank() && id.length <= 128 && DOC_ID_REGEX.matches(id)

    private fun sanitizeHex(hex: String, fallback: String): String {
        val trimmed = hex.trim().uppercase()
        return if (HEX_REGEX.matches(trimmed)) trimmed else fallback
    }

    // --- REALTIME OBSERVATION STREAMS ---

    fun observeNotes(userId: String): Flow<List<FirestoreNoteDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/notes"
        emitAll(
            db.collection("users").document(userId).collection("notes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreNoteDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeFocusSessions(userId: String): Flow<List<FirestoreFocusSessionDoc>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/focus_sessions"
        emitAll(
            db.collection("users").document(userId).collection("focus_sessions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreFocusSessionDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    fun observeUserProfile(userId: String): Flow<FirestoreUserProfileDoc?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            FirestoreUserProfileDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    // --- USER PROFILE & INITIAL SEEDING ---

    suspend fun ensureProfileAndSeedNotes(
        defaultUsername: String,
        currentSettings: FolioSettings
    ): Result<Unit> {
        var currentPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val userDocRef = db.collection("users").document(uid)
            currentPath = userDocRef.path

            val profileSnap = userDocRef.get().await()
            if (!profileSnap.exists()) {
                val cleanName = defaultUsername.trim().take(40).ifBlank { "raw_dev" }
                val profilePayload = mapOf(
                    "userId" to uid,
                    "username" to cleanName,
                    "avatar" to currentSettings.avatar.trim().take(60).ifBlank { "🦊" },
                    "themeName" to currentSettings.themeName.trim().take(40).ifBlank { "Warm Cream" },
                    "themeAccentHex" to sanitizeHex(currentSettings.themeAccentHex, "#EDE8D0"),
                    "themeBgHex" to sanitizeHex(currentSettings.themeBgHex, "#000000"),
                    "fontKey" to currentSettings.fontKey.trim().take(30).ifBlank { "sans" },
                    "fontLabel" to currentSettings.fontLabel.trim().take(40).ifBlank { "Inter Sans" },
                    "sortOrder" to currentSettings.sortOrder.key,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDocRef.set(profilePayload).await()

                // Seed starter editorial demo notes only on first sign-in if cloud notes are empty
                val notesCol = userDocRef.collection("notes")
                currentPath = notesCol.path
                val existingNotes = notesCol.limit(1).get().await()
                if (existingNotes.isEmpty) {
                    val batch = db.batch()
                    FolioAssets.defaultDemoNotes().forEach { demo ->
                        val noteRef = notesCol.document(demo.id)
                        batch.set(noteRef, buildCreateNotePayload(uid, demo))
                    }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun syncProfileFields(username: String, avatar: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val cleanUser = username.trim().take(40).ifBlank { "raw_dev" }
            val cleanAvatar = avatar.trim().take(60).ifBlank { "🦊" }
            docRef.update(
                mapOf(
                    "username" to cleanUser,
                    "avatar" to cleanAvatar,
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

    suspend fun syncTheme(name: String, accentHex: String, bgHex: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "themeName" to name.trim().take(40).ifBlank { "Warm Cream" },
                    "themeAccentHex" to sanitizeHex(accentHex, "#EDE8D0"),
                    "themeBgHex" to sanitizeHex(bgHex, "#000000"),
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

    suspend fun syncFont(fontKey: String, fontLabel: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "fontKey" to fontKey.trim().take(30).ifBlank { "sans" },
                    "fontLabel" to fontLabel.trim().take(40).ifBlank { "Inter Sans" },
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

    suspend fun syncSortOrder(order: SortOrder): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "sortOrder" to order.key,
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

    // --- NOTES CRUD (RULE-ALIGNED PARTIAL UPDATES) ---

    suspend fun createNote(
        title: String,
        category: String,
        coverId: String,
        body: String
    ): Result<NoteEntity> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes"
        return try {
            val uid = requireUserId()
            val noteId = "note-${UUID.randomUUID().toString().take(8)}"
            val (shortDate, fullDate) = FolioAssets.currentDateLabels()
            val nowMs = System.currentTimeMillis()
            val entity = NoteEntity(
                id = noteId,
                title = title.trim().ifBlank { "UNTITLED NOTE" }.uppercase().take(160),
                dateLabel = shortDate.take(32),
                fullDate = fullDate.take(48),
                category = category.trim().ifBlank { "Design" }.take(40),
                pinned = false,
                coverId = coverId.trim().ifBlank { "concrete" }.take(40),
                customCoverPath = null,
                createdAt = nowMs,
                updatedAt = nowMs,
                body = body.trim().take(20000)
            )
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.set(buildCreateNotePayload(uid, entity)).await()
            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateNoteContent(noteId: String, title: String, body: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(isValidDocId(noteId)) { "Invalid note ID" }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "title" to title.trim().ifBlank { "UNTITLED NOTE" }.take(160),
                    "body" to body.take(20000),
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

    suspend fun updateNotePinned(noteId: String, pinned: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(isValidDocId(noteId)) { "Invalid note ID" }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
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

    suspend fun updateNoteCategory(noteId: String, category: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(isValidDocId(noteId)) { "Invalid note ID" }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "category" to category.trim().ifBlank { "Design" }.take(40),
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

    suspend fun updateNoteCoverId(noteId: String, coverId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(isValidDocId(noteId)) { "Invalid note ID" }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "coverId" to coverId.trim().ifBlank { "concrete" }.take(40),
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

    suspend fun deleteNote(noteId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(isValidDocId(noteId)) { "Invalid note ID" }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun resetDemoNotes(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes"
        return try {
            val uid = requireUserId()
            val notesCol = db.collection("users").document(uid).collection("notes")
            path = notesCol.path
            val existing = notesCol.get().await()
            val batch = db.batch()
            existing.documents.forEach { doc -> batch.delete(doc.reference) }
            FolioAssets.defaultDemoNotes().forEach { demo ->
                val noteRef = notesCol.document(demo.id)
                batch.set(noteRef, buildCreateNotePayload(uid, demo))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- FOCUS SESSIONS (IMMUTABLE LOG) ---

    suspend fun recordFocusSession(goalActivity: String, durationMinutes: Int): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/focus_sessions"
        return try {
            val uid = requireUserId()
            val sessionId = "sess-${UUID.randomUUID().toString().take(8)}"
            val docRef = db.collection("users").document(uid)
                .collection("focus_sessions").document(sessionId)
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "goalActivity" to goalActivity.trim().ifBlank { "Sketch" }.take(40),
                "durationMinutes" to durationMinutes.coerceIn(1, 180),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun buildCreateNotePayload(uid: String, note: NoteEntity): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to note.title.trim().ifBlank { "UNTITLED NOTE" }.take(160),
        "dateLabel" to note.dateLabel.trim().ifBlank { FolioAssets.currentDateLabels().first }.take(32),
        "fullDate" to note.fullDate.trim().ifBlank { FolioAssets.currentDateLabels().second }.take(48),
        "category" to note.category.trim().ifBlank { "Design" }.take(40),
        "pinned" to note.pinned,
        "coverId" to note.coverId.trim().ifBlank { "concrete" }.take(40),
        "body" to note.body.take(20000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private companion object {
        val DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
        val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")
    }
}
