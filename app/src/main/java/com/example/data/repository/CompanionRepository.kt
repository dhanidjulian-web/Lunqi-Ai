package com.example.data.repository

import com.example.data.local.CorePersonaCatalogRepository
import com.example.data.local.GUEST_USER_ID
import com.example.data.local.LocalMessageEntity
import com.example.data.local.LocalPersonaEntity
import com.example.data.local.LunaRoomDatabase
import com.example.data.local.observeMessagesFlow
import com.example.data.local.observePersonasFlow
import com.example.data.model.ChatMessage
import com.example.data.model.Persona
import com.example.data.model.StarterPersonas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

sealed interface AppSession {
    data object Guest : AppSession
    data class Authenticated(
        val uid: String,
        val displayName: String? = null,
        val email: String? = null,
        val photoUrl: String? = null,
        val authProviders: List<String> = emptyList(),
        val emailVerified: Boolean = false
    ) : AppSession

    val isGuest: Boolean
        get() = this is Guest

    val effectiveUserId: String
        get() = when (this) {
            is Guest -> GUEST_USER_ID
            is Authenticated -> uid
        }
}

class CompanionRepository(
    private val localDb: LunaRoomDatabase,
    private val firestoreRepository: FirestoreRepository,
    private val session: AppSession,
    private val coreCatalog: CorePersonaCatalogRepository? = null
) {

    fun observePersonas(): Flow<List<Persona>> = when (session) {
        is AppSession.Guest -> localDb.personaDao().observePersonasFlow()
        is AppSession.Authenticated -> firestoreRepository.observePersonas(session.uid)
    }

    fun observeCustomPersonaCount(): Flow<Int> = when (session) {
        is AppSession.Guest -> localDb.personaDao().observeCustomPersonaCount()
        is AppSession.Authenticated -> firestoreRepository.observePersonas(session.uid)
            .map { list -> list.count { it.presetKey.isNullOrBlank() } }
    }

    suspend fun countCustomPersonas(): Int = when (session) {
        is AppSession.Guest -> localDb.personaDao().countCustomPersonas()
        is AppSession.Authenticated -> observeCustomPersonaCount().first()
    }

    suspend fun seedStarterPersonasIfEmpty(): Result<Unit> = when (session) {
        is AppSession.Guest -> try {
            val dao = localDb.personaDao()
            if (dao.countAll() == 0) {
                val now = System.currentTimeMillis()
                val entities = StarterPersonas.presetsFor(GUEST_USER_ID).mapIndexed { index, persona ->
                    val id = persona.presetKey ?: "starter_$index"
                    LocalPersonaEntity.fromPersona(
                        persona = persona.copy(id = id, userId = GUEST_USER_ID),
                        id = id,
                        nowMs = now - (index * 1000L)
                    )
                }
                dao.upsertAll(entities)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        is AppSession.Authenticated -> firestoreRepository.seedStarterPersonasIfEmpty(session.uid)
    }

    suspend fun getPersona(personaId: String): Result<Persona?> {
        val dbResult = when (session) {
            is AppSession.Guest -> try {
                Result.success(localDb.personaDao().getById(personaId)?.toPersona())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            is AppSession.Authenticated -> firestoreRepository.getPersona(session.uid, personaId)
        }
        val existing = dbResult.getOrNull()
        if (existing != null) return Result.success(existing)

        if (personaId.startsWith("core_") && coreCatalog != null) {
            val catalogMatch = coreCatalog.findById(personaId)?.persona
            if (catalogMatch != null) {
                return Result.success(catalogMatch.copy(userId = session.effectiveUserId))
            }
        }
        return dbResult
    }

    suspend fun savePersona(persona: Persona): Result<String> = when (session) {
        is AppSession.Guest -> try {
            val cleanName = persona.name.trim()
            require(cleanName.isNotEmpty()) { "Nama karakter wajib diisi." }
            require(persona.systemPrompt.trim().isNotEmpty()) { "System prompt wajib diisi." }
            require(persona.greetingMessage.trim().isNotEmpty()) { "Pesan pembuka wajib diisi." }

            val targetId = persona.id.takeIf { it.isNotBlank() }
                ?: "local_${UUID.randomUUID().toString().take(8)}"
            val existing = localDb.personaDao().getById(targetId)
            val now = System.currentTimeMillis()
            val entity = LocalPersonaEntity.fromPersona(
                persona = persona.copy(
                    id = targetId,
                    userId = GUEST_USER_ID,
                    presetKey = existing?.presetKey ?: persona.presetKey
                ),
                id = targetId,
                nowMs = now
            ).copy(createdAtMs = existing?.createdAtMs ?: now)

            localDb.personaDao().upsert(entity)
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        is AppSession.Authenticated -> firestoreRepository.savePersona(session.uid, persona)
    }

    suspend fun deletePersona(personaId: String): Result<Unit> = when (session) {
        is AppSession.Guest -> try {
            localDb.messageDao().deleteByPersona(personaId)
            localDb.personaDao().deleteById(personaId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        is AppSession.Authenticated -> firestoreRepository.deletePersona(session.uid, personaId)
    }

    fun observeMessages(personaId: String): Flow<List<ChatMessage>> = when (session) {
        is AppSession.Guest -> localDb.messageDao().observeMessagesFlow(personaId)
        is AppSession.Authenticated -> firestoreRepository.observeMessages(session.uid, personaId)
    }

    suspend fun addMessage(
        personaId: String,
        role: String,
        text: String,
        hasAttachment: Boolean = false,
        attachmentSummary: String? = null,
        providerLabel: String = "Gemini 2.5 Flash"
    ): Result<Unit> = when (session) {
        is AppSession.Guest -> try {
            val cleanText = text.trim().take(16000)
            require(cleanText.isNotEmpty()) { "Pesan tidak boleh kosong." }
            require(role == "user" || role == "model") { "Invalid role: $role" }
            val msgEntity = LocalMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(12)}",
                userId = GUEST_USER_ID,
                personaId = personaId,
                role = role,
                text = cleanText,
                hasAttachment = hasAttachment,
                attachmentSummary = attachmentSummary?.trim()?.take(500)?.ifBlank { null },
                providerLabel = providerLabel.ifBlank { "Gemini 2.5 Flash" }.take(100),
                createdAtMs = System.currentTimeMillis()
            )
            localDb.messageDao().insert(msgEntity)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        is AppSession.Authenticated -> firestoreRepository.addMessage(
            userId = session.uid,
            personaId = personaId,
            role = role,
            text = text,
            hasAttachment = hasAttachment,
            attachmentSummary = attachmentSummary,
            providerLabel = providerLabel
        )
    }

    suspend fun clearMessages(personaId: String): Result<Unit> = when (session) {
        is AppSession.Guest -> try {
            localDb.messageDao().deleteByPersona(personaId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

        is AppSession.Authenticated -> firestoreRepository.clearMessages(session.uid, personaId)
    }

    suspend fun countLocalCustomPersonas(): Int = localDb.personaDao().countCustomPersonas()

    suspend fun countLocalMessages(): Int = localDb.messageDao().countAll()

    suspend fun getAllMessagesOnce(personaIds: List<String> = emptyList()): List<ChatMessage> = when (session) {
        is AppSession.Guest -> try {
            localDb.messageDao().getAllOnce().map { it.toChatMessage() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }

        is AppSession.Authenticated -> try {
            val authUid = session.uid
            val targetIds = if (personaIds.isNotEmpty()) {
                personaIds
            } else {
                firestoreRepository.observePersonas(authUid).first().map { it.id }
            }
            targetIds.flatMap { pid ->
                runCatching {
                    firestoreRepository.observeMessages(authUid, pid).first()
                }.getOrDefault(emptyList())
            }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveAuthenticatedAccountProfile(markSynced: Boolean = false): Result<Unit> {
        val authSession = session as? AppSession.Authenticated
            ?: return Result.failure(IllegalStateException("Masuk dengan akun terlebih dahulu."))
        return firestoreRepository.saveOrUpdateUserProfile(
            userId = authSession.uid,
            displayName = authSession.displayName,
            email = authSession.email,
            photoUrl = authSession.photoUrl,
            authProviders = authSession.authProviders,
            emailVerified = authSession.emailVerified,
            markSynced = markSynced
        )
    }

    suspend fun syncLocalDataToCloud(): Result<CloudSyncSummary> {
        val authSession = session as? AppSession.Authenticated
            ?: return Result.failure(IllegalStateException("Masuk dengan Google/GitHub terlebih dahulu untuk sinkronisasi ke Cloud."))

        return try {
            // 1. Save/refresh account profile on the server
            firestoreRepository.saveOrUpdateUserProfile(
                userId = authSession.uid,
                displayName = authSession.displayName,
                email = authSession.email,
                photoUrl = authSession.photoUrl,
                authProviders = authSession.authProviders,
                emailVerified = authSession.emailVerified,
                markSynced = false
            ).getOrThrow()

            // 2. Ensure starter personas exist in cloud
            firestoreRepository.seedStarterPersonasIfEmpty(authSession.uid)

            val localPersonas = localDb.personaDao().getAllOnce()
            val existingCloud = firestoreRepository.observePersonas(authSession.uid).first()
            val existingByKey = existingCloud.associateBy {
                "${it.name.trim().lowercase()}|${it.systemPrompt.trim().take(120)}"
            }.toMutableMap()
            val existingByPreset = existingCloud.mapNotNull { p ->
                p.presetKey?.takeIf { it.isNotBlank() }?.let { it to p }
            }.toMap()

            val localToCloudPersonaId = mutableMapOf<String, String>()
            var personasSynced = 0

            for (localEntity in localPersonas) {
                val p = localEntity.toPersona()
                val presetKey = localEntity.presetKey?.takeIf { it.isNotBlank() }
                if (presetKey != null) {
                    existingByPreset[presetKey]?.let { cloudMatch ->
                        localToCloudPersonaId[localEntity.id] = cloudMatch.id
                    }
                    continue
                }

                val dedupKey = "${p.name.trim().lowercase()}|${p.systemPrompt.trim().take(120)}"
                val existingMatch = existingByKey[dedupKey]
                if (existingMatch != null) {
                    localToCloudPersonaId[localEntity.id] = existingMatch.id
                } else {
                    val saveRes = firestoreRepository.savePersona(
                        userId = authSession.uid,
                        persona = p.copy(id = "", userId = authSession.uid, presetKey = null)
                    )
                    val newCloudId = saveRes.getOrNull()
                    if (newCloudId != null) {
                        localToCloudPersonaId[localEntity.id] = newCloudId
                        existingByKey[dedupKey] = p.copy(id = newCloudId, userId = authSession.uid)
                        personasSynced++
                    }
                }
            }

            // 3. Sync local chat messages belonging to mapped cloud personas (deduplicated by doc ID)
            val localMessages = localDb.messageDao().getAllOnce()
            val existingMsgIdsByPersona = mutableMapOf<String, Set<String>>()
            var messagesSynced = 0

            for (msg in localMessages) {
                val cloudPersonaId = localToCloudPersonaId[msg.personaId] ?: continue
                val existingIds = existingMsgIdsByPersona.getOrPut(cloudPersonaId) {
                    firestoreRepository.listMessageIds(authSession.uid, cloudPersonaId)
                        .getOrDefault(emptySet())
                }
                val syncDocId = "sync_${msg.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}".take(120)
                if (syncDocId !in existingIds) {
                    val res = firestoreRepository.addMessageWithId(
                        userId = authSession.uid,
                        personaId = cloudPersonaId,
                        messageId = syncDocId,
                        role = msg.role,
                        text = msg.text,
                        hasAttachment = msg.hasAttachment,
                        attachmentSummary = msg.attachmentSummary,
                        providerLabel = msg.providerLabel
                    )
                    if (res.isSuccess) {
                        messagesSynced++
                    }
                }
            }

            // 4. Record lastSyncedAt on the server profile document
            firestoreRepository.saveOrUpdateUserProfile(
                userId = authSession.uid,
                displayName = authSession.displayName,
                email = authSession.email,
                photoUrl = authSession.photoUrl,
                authProviders = authSession.authProviders,
                emailVerified = authSession.emailVerified,
                markSynced = true
            )

            Result.success(CloudSyncSummary(personasSynced = personasSynced, messagesSynced = messagesSynced))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncGuestCustomPersonasToCloud(): Result<Int> =
        syncLocalDataToCloud().map { it.personasSynced }
}

data class CloudSyncSummary(
    val personasSynced: Int,
    val messagesSynced: Int
)
