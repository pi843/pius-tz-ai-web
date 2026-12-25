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
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "saved_slips")
data class SavedSlipEntity(
    @PrimaryKey val id: String,
    val horizonId: String,
    val targetOdds: String,
    val estimatedTotalOdds: String,
    val oddsStatusTag: String,
    val apiNotes: String,
    val legsJson: String,
    val createdAtMillis: Long
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val role: String,
    val text: String,
    val timestampMillis: Long,
    val hasUnverifiedAiTag: Boolean
)

@Dao
interface PiusDao {
    @Query("SELECT * FROM saved_slips ORDER BY createdAtMillis DESC")
    fun observeSavedSlips(): Flow<List<SavedSlipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSlip(entity: SavedSlipEntity)

    @Query("DELETE FROM saved_slips WHERE id = :slipId")
    suspend fun deleteSlip(slipId: String)

    @Query("SELECT * FROM chat_messages ORDER BY timestampMillis ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()
}

@Database(
    entities = [SavedSlipEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PiusDatabase : RoomDatabase() {
    abstract fun dao(): PiusDao

    companion object {
        @Volatile
        private var INSTANCE: PiusDatabase? = null

        fun getInstance(context: Context): PiusDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PiusDatabase::class.java,
                    "pius_tz_ai.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class LocalArchiveRepository(private val dao: PiusDao) {

    fun observeSavedSlips(): Flow<List<PredictionSlip>> =
        dao.observeSavedSlips().map { rows -> rows.mapNotNull { it.toDomain() } }

    suspend fun saveSlip(slip: PredictionSlip) {
        dao.upsertSlip(slip.toEntity())
    }

    suspend fun deleteSlip(slipId: String) {
        dao.deleteSlip(slipId)
    }

    fun observeChatMessages(): Flow<List<ChatMessage>> =
        dao.observeChatMessages().map { rows ->
            rows.map {
                ChatMessage(
                    id = it.id,
                    role = it.role,
                    text = it.text,
                    timestampMillis = it.timestampMillis,
                    hasUnverifiedAiTag = it.hasUnverifiedAiTag
                )
            }
        }

    suspend fun addMessage(message: ChatMessage) {
        dao.insertMessage(
            ChatMessageEntity(
                id = message.id,
                role = message.role,
                text = message.text,
                timestampMillis = message.timestampMillis,
                hasUnverifiedAiTag = message.hasUnverifiedAiTag
            )
        )
    }

    suspend fun clearChat() {
        dao.clearChatMessages()
    }

    private fun PredictionSlip.toEntity(): SavedSlipEntity {
        val arr = JSONArray()
        legs.forEach { leg ->
            arr.put(
                JSONObject().apply {
                    put("match", leg.match)
                    put("league", leg.league)
                    put("market", leg.market)
                    put("estOdds", leg.estOdds)
                    put("estProbability", leg.estProbability)
                    put("apiSource", leg.apiSource)
                    put("rationale", leg.rationale)
                    put("status", leg.status)
                    put("inConfidenceBand", leg.inConfidenceBand)
                    put("kickoffWindow", leg.kickoffWindow)
                }
            )
        }
        return SavedSlipEntity(
            id = id,
            horizonId = horizon.id,
            targetOdds = targetOdds,
            estimatedTotalOdds = estimatedTotalOdds,
            oddsStatusTag = oddsStatusTag,
            apiNotes = apiNotes,
            legsJson = arr.toString(),
            createdAtMillis = createdAtMillis
        )
    }

    private fun SavedSlipEntity.toDomain(): PredictionSlip? = try {
        val arr = JSONArray(legsJson)
        val parsedLegs = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    PredictionLeg(
                        match = obj.optString("match"),
                        league = obj.optString("league"),
                        market = obj.optString("market"),
                        estOdds = obj.optString("estOdds"),
                        estProbability = obj.optString("estProbability"),
                        apiSource = obj.optString("apiSource"),
                        rationale = obj.optString("rationale"),
                        status = obj.optString("status", "VERIFIED"),
                        inConfidenceBand = obj.optBoolean("inConfidenceBand", false),
                        kickoffWindow = obj.optString("kickoffWindow", "")
                    )
                )
            }
        }
        PredictionSlip(
            id = id,
            horizon = SlipHorizon.fromId(horizonId),
            targetOdds = targetOdds,
            estimatedTotalOdds = estimatedTotalOdds,
            oddsStatusTag = oddsStatusTag,
            apiNotes = apiNotes,
            legs = parsedLegs,
            createdAtMillis = createdAtMillis,
            isSaved = true
        )
    } catch (_: Exception) {
        null
    }
}
