package com.hammr.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PendingMessageDao {
    @Query("SELECT * FROM pending_messages WHERE status = 'pending' ORDER BY createdAt ASC")
    suspend fun getPendingMessages(): List<PendingMessageEntity>

    @Query("SELECT * FROM pending_messages WHERE sessionId = :sessionId AND status = 'pending' ORDER BY createdAt ASC")
    suspend fun getPendingForSession(sessionId: String): List<PendingMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: PendingMessageEntity)

    @Query("UPDATE pending_messages SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("DELETE FROM pending_messages WHERE status = 'sent'")
    suspend fun deleteSent()

    @Query("DELETE FROM pending_messages WHERE createdAt < :cutoff")
    suspend fun deleteExpired(cutoff: Long)

    @Query("SELECT COUNT(*) FROM pending_messages WHERE status = 'pending'")
    suspend fun pendingCount(): Int
}
