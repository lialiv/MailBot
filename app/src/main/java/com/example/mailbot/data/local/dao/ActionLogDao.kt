package com.example.mailbot.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.mailbot.data.local.entity.ActionLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionLogDao {

    @Insert
    suspend fun insert(log: ActionLogEntity): Long

    @Query(
        """
        SELECT * FROM action_log
        WHERE accountId = :accountId
        ORDER BY performedAt DESC
        LIMIT :limit
        """
    )
    fun getRecentActions(accountId: String, limit: Int = 50): Flow<List<ActionLogEntity>>

    @Query(
        """
        UPDATE action_log
        SET isReverted = 1, revertedAt = :revertedAt
        WHERE id = :actionId
        """
    )
    suspend fun markReverted(actionId: Long, revertedAt: Long)

    @Query("SELECT * FROM action_log WHERE id = :id")
    suspend fun getById(id: Long): ActionLogEntity?

    @Query("DELETE FROM action_log WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)
}
