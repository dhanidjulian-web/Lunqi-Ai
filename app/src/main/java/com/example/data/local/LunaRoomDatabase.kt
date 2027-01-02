package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.GEMINI_PROVIDER_ID
import com.example.data.model.Persona
import com.example.data.model.PersonaCategory
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date

@Entity(tableName = "local_personas")
data class LocalPersonaEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val tagline: String,
    val category: String,
    val avatarKey: String,
    val localAvatarPath: String?,
    val personality: String,
    val background: String,
    val roleplayScenario: String,
    val systemPrompt: String,
    val greetingMessage: String,
    val voiceName: String,
    val voiceStyle: String,
    val preferredProviderId: String,
    val presetKey: String?,
    val appearanceSpec: String,
    val speechQuirks: String,
    val interestsAndHobbies: String,
    val boundariesAndRules: String,
    val sampleDialogues: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    fun toPersona(): Persona = Persona(
        id = id,
        userId = userId,
        name = name,
        tagline = tagline,
        category = category,
        avatarKey = avatarKey,
        localAvatarPath = localAvatarPath,
        personality = personality,
        background = background,
        roleplayScenario = roleplayScenario,
        systemPrompt = systemPrompt,
        greetingMessage = greetingMessage,
        voiceName = voiceName,
        voiceStyle = voiceStyle,
        preferredProviderId = preferredProviderId,
        presetKey = presetKey,
        appearanceSpec = appearanceSpec,
        speechQuirks = speechQuirks,
        interestsAndHobbies = interestsAndHobbies,
        boundariesAndRules = boundariesAndRules,
        sampleDialogues = sampleDialogues,
        createdAt = Timestamp(Date(createdAtMs)),
        updatedAt = Timestamp(Date(updatedAtMs))
    )

    companion object {
        fun fromPersona(persona: Persona, id: String, nowMs: Long): LocalPersonaEntity =
            LocalPersonaEntity(
                id = id,
                userId = persona.userId.ifBlank { GUEST_USER_ID },
                name = persona.name.trim().take(60),
                tagline = persona.tagline.trim().take(120),
                category = PersonaCategory.fromRaw(persona.category).name,
                avatarKey = persona.avatarKey.ifBlank { "luna" }.take(200),
                localAvatarPath = persona.localAvatarPath?.takeIf { it.isNotBlank() }?.take(500),
                personality = persona.personality.trim().take(1000),
                background = persona.background.trim().take(2000),
                roleplayScenario = persona.roleplayScenario.trim().take(1500),
                systemPrompt = persona.systemPrompt.trim().take(4000),
                greetingMessage = persona.greetingMessage.trim().take(1000),
                voiceName = persona.voiceName.ifBlank { "Aoede" }.take(60),
                voiceStyle = persona.voiceStyle.trim().take(200),
                preferredProviderId = persona.preferredProviderId.ifBlank { GEMINI_PROVIDER_ID }.take(100),
                presetKey = persona.presetKey?.takeIf { it.isNotBlank() }?.take(60),
                appearanceSpec = persona.appearanceSpec.trim().take(1000),
                speechQuirks = persona.speechQuirks.trim().take(800),
                interestsAndHobbies = persona.interestsAndHobbies.trim().take(800),
                boundariesAndRules = persona.boundariesAndRules.trim().take(1000),
                sampleDialogues = persona.sampleDialogues.trim().take(1500),
                createdAtMs = persona.createdAt?.toDate()?.time ?: nowMs,
                updatedAtMs = nowMs
            )
    }
}

@Entity(tableName = "local_messages")
data class LocalMessageEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val personaId: String,
    val role: String,
    val text: String,
    val hasAttachment: Boolean,
    val attachmentSummary: String?,
    val providerLabel: String,
    val createdAtMs: Long
) {
    fun toChatMessage(): ChatMessage = ChatMessage(
        id = id,
        userId = userId,
        personaId = personaId,
        role = role,
        text = text,
        hasAttachment = hasAttachment,
        attachmentSummary = attachmentSummary,
        providerLabel = providerLabel,
        createdAt = Timestamp(Date(createdAtMs))
    )
}

@Dao
interface LocalPersonaDao {
    @Query("SELECT * FROM local_personas ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<LocalPersonaEntity>>

    @Query("SELECT * FROM local_personas")
    suspend fun getAllOnce(): List<LocalPersonaEntity>

    @Query("SELECT * FROM local_personas WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LocalPersonaEntity?

    @Query("SELECT COUNT(*) FROM local_personas")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM local_personas WHERE presetKey IS NULL OR presetKey = ''")
    suspend fun countCustomPersonas(): Int

    @Query("SELECT COUNT(*) FROM local_personas WHERE presetKey IS NULL OR presetKey = ''")
    fun observeCustomPersonaCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalPersonaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalPersonaEntity>)

    @Query("DELETE FROM local_personas WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface LocalMessageDao {
    @Query("SELECT * FROM local_messages WHERE personaId = :personaId ORDER BY createdAtMs ASC")
    fun observeByPersona(personaId: String): Flow<List<LocalMessageEntity>>

    @Query("SELECT * FROM local_messages ORDER BY createdAtMs ASC")
    suspend fun getAllOnce(): List<LocalMessageEntity>

    @Query("SELECT COUNT(*) FROM local_messages")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LocalMessageEntity)

    @Query("DELETE FROM local_messages WHERE personaId = :personaId")
    suspend fun deleteByPersona(personaId: String)
}

@Database(
    entities = [LocalPersonaEntity::class, LocalMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LunaRoomDatabase : RoomDatabase() {
    abstract fun personaDao(): LocalPersonaDao
    abstract fun messageDao(): LocalMessageDao

    companion object {
        @Volatile
        private var INSTANCE: LunaRoomDatabase? = null

        fun getInstance(context: Context): LunaRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LunaRoomDatabase::class.java,
                    "luna_guest_companion.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

const val GUEST_USER_ID = "guest_local"

fun LocalPersonaDao.observePersonasFlow(): Flow<List<Persona>> =
    observeAll().map { list -> list.map { it.toPersona() } }

fun LocalMessageDao.observeMessagesFlow(personaId: String): Flow<List<ChatMessage>> =
    observeByPersona(personaId).map { list -> list.map { it.toChatMessage() } }
