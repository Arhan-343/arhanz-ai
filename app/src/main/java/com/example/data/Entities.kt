package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val role: String, // "user" or "assistant"
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    val category: String = "General" // General, Math, Science, Coding, Economics
)

@Entity(tableName = "user_memories")
data class UserMemory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val key: String, // name, goal, preference, etc.
    val value: String,
    val timestamp: Long = System.currentTimeMillis()
)
