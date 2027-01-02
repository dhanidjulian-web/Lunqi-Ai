package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.Persona
import com.example.data.model.StarterPersonas
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    suspend fun getUserProfile(userId: String): Result<UserProfile?> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val snap = db.collection("users").document(uid).get().await()
            Result.success(
                snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveOrUpdateUserProfile(
        userId: String,
        displayName: String?,
        email: String?,
        photoUrl: String?,
        authProviders: List<String>,
        emailVerified: Boolean,
        markSynced: Boolean = false
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val cleanProviders = authProviders
                .map { it.trim().take(64) }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(10)
            val cleanName = displayName?.trim()?.take(120)?.ifBlank { null }
            val cleanEmail = email?.trim()?.take(160)?.ifBlank { null }
            val cleanPhoto = photoUrl?.trim()?.take(500)?.ifBlank { null }

            if (!existing.exists()) {
                val createPayload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "photoUrl" to cleanPhoto,
                    "authProviders" to cleanProviders,
                    "emailVerified" to emailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (markSynced) {
                    createPayload["lastSyncedAt"] = FieldValue.serverTimestamp()
                }
                docRef.set(createPayload.filterValues { it != null } as Map<String, Any>).await()
            } else {
                val updatePayload = mutableMapOf<String, Any?>(
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "photoUrl" to cleanPhoto,
                    "authProviders" to cleanProviders,
                    "emailVerified" to emailVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (markSynced) {
                    updatePayload["lastSyncedAt"] = FieldValue.serverTimestamp()
                }
                docRef.update(updatePayload.filterValues { it != null } as Map<String, Any>).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observePersonas(userId: String): Flow<List<Persona>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/personas"
        emitAll(
            db.collection("users").document(uid).collection("personas")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Persona::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun seedStarterPersonasIfEmpty(userId: String): Result<Unit> {
        val path = "users/$userId/personas"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val existing = db.collection("users").document(uid)
                .collection("personas")
                .limit(1)
                .get()
                .await()

            if (existing.isEmpty) {
                val batch = db.batch()
                val col = db.collection("users").document(uid).collection("personas")
                StarterPersonas.presetsFor(uid).forEach { persona ->
                    val docRef = col.document(persona.presetKey ?: col.document().id)
                    batch.set(docRef, personaToCreateMap(uid, persona))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePersona(userId: String, persona: Persona): Result<String> {
        val col = db.collection("users").document(userId).collection("personas")
        var docPath = "users/$userId/personas"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }

            val cleanName = persona.name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Character name cannot be empty." }
            val cleanPrompt = persona.systemPrompt.trim().take(4000)
            require(cleanPrompt.isNotEmpty()) { "System prompt cannot be empty." }
            val cleanGreeting = persona.greetingMessage.trim().take(1000)
            require(cleanGreeting.isNotEmpty()) { "Greeting message cannot be empty." }

            if (persona.id.isBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                docRef.set(personaToCreateMap(uid, persona)).await()
                Result.success(docRef.id)
            } else {
                val docRef = col.document(persona.id)
                docPath = docRef.path
                val updateMap = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "tagline" to persona.tagline.trim().take(120),
                    "category" to persona.categoryEnum().name,
                    "avatarKey" to persona.avatarKey.ifBlank { "luna" }.take(200),
                    "personality" to persona.personality.trim().take(1000),
                    "background" to persona.background.trim().take(2000),
                    "roleplayScenario" to persona.roleplayScenario.trim().take(1500),
                    "systemPrompt" to cleanPrompt,
                    "greetingMessage" to cleanGreeting,
                    "voiceName" to persona.voiceName.ifBlank { "Aoede" }.take(60),
                    "voiceStyle" to persona.voiceStyle.trim().take(200),
                    "preferredProviderId" to persona.preferredProviderId.ifBlank { "gemini_default" }.take(100),
                    "appearanceSpec" to persona.appearanceSpec.trim().take(1000),
                    "speechQuirks" to persona.speechQuirks.trim().take(800),
                    "interestsAndHobbies" to persona.interestsAndHobbies.trim().take(800),
                    "boundariesAndRules" to persona.boundariesAndRules.trim().take(1000),
                    "sampleDialogues" to persona.sampleDialogues.trim().take(1500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                persona.localAvatarPath?.takeIf { it.isNotBlank() }?.let {
                    updateMap["localAvatarPath"] = it.take(500)
                }
                docRef.update(updateMap).await()
                Result.success(persona.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (persona.id.isBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePersona(userId: String, personaId: String): Result<Unit> {
        val docPath = "users/$userId/personas/$personaId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(personaId.isNotBlank()) { "Persona ID must not be blank." }
            val personaRef = db.collection("users").document(uid)
                .collection("personas").document(personaId)

            // Clean up messages subcollection first in chunks
            val messages = personaRef.collection("messages").get().await()
            if (!messages.isEmpty) {
                val batch = db.batch()
                messages.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            personaRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getPersona(userId: String, personaId: String): Result<Persona?> {
        val docPath = "users/$userId/personas/$personaId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val snapshot = db.collection("users").document(uid)
                .collection("personas").document(personaId)
                .get()
                .await()
            Result.success(
                snapshot.toObject(
                    Persona::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    fun observeMessages(userId: String, personaId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/personas/$personaId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("personas").document(personaId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMessage(
        userId: String,
        personaId: String,
        role: String,
        text: String,
        hasAttachment: Boolean = false,
        attachmentSummary: String? = null,
        providerLabel: String = "Gemini 2.5 Flash"
    ): Result<Unit> {
        var docPath = "users/$userId/personas/$personaId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanText = text.trim().take(16000)
            require(cleanText.isNotEmpty()) { "Message text cannot be empty." }
            require(role == "user" || role == "model") { "Invalid message role: $role" }

            val docRef = db.collection("users").document(uid)
                .collection("personas").document(personaId)
                .collection("messages").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "personaId" to personaId,
                "role" to role,
                "text" to cleanText,
                "hasAttachment" to hasAttachment,
                "attachmentSummary" to attachmentSummary?.trim()?.take(500)?.ifBlank { null },
                "providerLabel" to providerLabel.ifBlank { "Gemini 2.5 Flash" }.take(100),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun listMessageIds(userId: String, personaId: String): Result<Set<String>> {
        val path = "users/$userId/personas/$personaId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val snap = db.collection("users").document(uid)
                .collection("personas").document(personaId)
                .collection("messages")
                .get()
                .await()
            Result.success(snap.documents.map { it.id }.toSet())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun addMessageWithId(
        userId: String,
        personaId: String,
        messageId: String,
        role: String,
        text: String,
        hasAttachment: Boolean = false,
        attachmentSummary: String? = null,
        providerLabel: String = "Gemini 2.5 Flash"
    ): Result<Unit> {
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            .ifBlank { "msg_${System.currentTimeMillis()}" }
        val docPath = "users/$userId/personas/$personaId/messages/$safeId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val cleanText = text.trim().take(16000)
            require(cleanText.isNotEmpty()) { "Message text cannot be empty." }
            require(role == "user" || role == "model") { "Invalid message role: $role" }

            val docRef = db.collection("users").document(uid)
                .collection("personas").document(personaId)
                .collection("messages").document(safeId)

            val payload = mapOf(
                "userId" to uid,
                "personaId" to personaId,
                "role" to role,
                "text" to cleanText,
                "hasAttachment" to hasAttachment,
                "attachmentSummary" to attachmentSummary?.trim()?.take(500)?.ifBlank { null },
                "providerLabel" to providerLabel.ifBlank { "Gemini 2.5 Flash" }.take(100),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(userId: String, personaId: String): Result<Unit> {
        val path = "users/$userId/personas/$personaId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val col = db.collection("users").document(uid)
                .collection("personas").document(personaId)
                .collection("messages")
            val docs = col.get().await()
            if (!docs.isEmpty) {
                val batch = db.batch()
                docs.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun personaToCreateMap(uid: String, persona: Persona): Map<String, Any> {
        return mapOf(
            "userId" to uid,
            "name" to persona.name.trim().take(60),
            "tagline" to persona.tagline.trim().take(120),
            "category" to persona.categoryEnum().name,
            "avatarKey" to persona.avatarKey.ifBlank { "luna" }.take(200),
            "localAvatarPath" to persona.localAvatarPath?.takeIf { it.isNotBlank() }?.take(500),
            "personality" to persona.personality.trim().take(1000),
            "background" to persona.background.trim().take(2000),
            "roleplayScenario" to persona.roleplayScenario.trim().take(1500),
            "systemPrompt" to persona.systemPrompt.trim().take(4000),
            "greetingMessage" to persona.greetingMessage.trim().take(1000),
            "voiceName" to persona.voiceName.ifBlank { "Aoede" }.take(60),
            "voiceStyle" to persona.voiceStyle.trim().take(200),
            "preferredProviderId" to persona.preferredProviderId.ifBlank { "gemini_default" }.take(100),
            "presetKey" to persona.presetKey?.takeIf { it.isNotBlank() }?.take(60),
            "appearanceSpec" to persona.appearanceSpec.trim().take(1000),
            "speechQuirks" to persona.speechQuirks.trim().take(800),
            "interestsAndHobbies" to persona.interestsAndHobbies.trim().take(800),
            "boundariesAndRules" to persona.boundariesAndRules.trim().take(1000),
            "sampleDialogues" to persona.sampleDialogues.trim().take(1500),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }
}
