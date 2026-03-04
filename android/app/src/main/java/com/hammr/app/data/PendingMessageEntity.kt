package com.hammr.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_messages")
data class PendingMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val text: String,
    val model: String?,
    val attachmentsJson: String?,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "pending"
)
