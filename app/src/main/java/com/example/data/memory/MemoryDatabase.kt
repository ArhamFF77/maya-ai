package com.example.data.memory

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
import kotlinx.coroutines.flow.Flow

/**
 * Local voice-approved memory item (preferences & important facts).
 * Raw audio is never stored, and entries are never rendered as chat text in the UI.
 */
@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Lightweight local turn digest used strictly to supply conversational continuity
 * to Gemini. Never displayed as text conversation history in the UI.
 */
@Entity(tableName = "voice_turn_context")
data class VoiceTurnContextEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val language: String,
    val userEmotion: String,
    val userUtterance: String,
    val mayaReply: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_facts ORDER BY createdAt DESC LIMIT 20")
    suspend fun getRecentFacts(): List<MemoryFactEntity>

    @Query("SELECT COUNT(*) FROM memory_facts")
    fun observeFactCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFact(fact: MemoryFactEntity)

    @Query("DELETE FROM memory_facts WHERE id = (SELECT id FROM memory_facts ORDER BY createdAt DESC LIMIT 1)")
    suspend fun deleteLatestFact()

    @Query("DELETE FROM memory_facts")
    suspend fun clearAllFacts()

    @Query("SELECT * FROM voice_turn_context ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentTurns(limit: Int): List<VoiceTurnContextEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTurn(turn: VoiceTurnContextEntity)

    @Query(
        "DELETE FROM voice_turn_context WHERE id NOT IN " +
            "(SELECT id FROM voice_turn_context ORDER BY createdAt DESC LIMIT :keepCount)"
    )
    suspend fun pruneOldTurns(keepCount: Int = 12)

    @Query("DELETE FROM voice_turn_context")
    suspend fun clearAllTurns()
}

@Database(
    entities = [MemoryFactEntity::class, VoiceTurnContextEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MayaMemoryDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao

    companion object {
        @Volatile
        private var INSTANCE: MayaMemoryDatabase? = null

        fun getInstance(context: Context): MayaMemoryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MayaMemoryDatabase::class.java,
                    "maya_memory.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class MemoryRepository(private val dao: MemoryDao) {
    val factCount: Flow<Int> = dao.observeFactCount()

    suspend fun getRecentFacts(): List<MemoryFactEntity> = dao.getRecentFacts()

    suspend fun rememberFact(fact: String) {
        val cleaned = fact.trim().take(240)
        if (cleaned.isNotEmpty()) {
            dao.insertFact(MemoryFactEntity(summary = cleaned))
        }
    }

    suspend fun forgetLatestFact() {
        dao.deleteLatestFact()
    }

    suspend fun getRecentTurns(limit: Int = 6): List<VoiceTurnContextEntity> =
        dao.getRecentTurns(limit).reversed()

    suspend fun saveTurn(language: String, userEmotion: String, userUtterance: String, mayaReply: String) {
        dao.insertTurn(
            VoiceTurnContextEntity(
                language = language,
                userEmotion = userEmotion,
                userUtterance = userUtterance.take(360),
                mayaReply = mayaReply.take(480)
            )
        )
        dao.pruneOldTurns(12)
    }

    suspend fun clearAllMemory() {
        dao.clearAllFacts()
        dao.clearAllTurns()
    }
}
