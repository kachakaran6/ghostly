package com.samyukt.replyghost.data

data class MessageEntity(
    val id: Long = 0,
    val packageName: String,
    val conversationKey: String,
    val sender: String,
    val text: String,
    val timestamp: Long,
    val isSeen: Boolean = false,
    val hasDirectReply: Boolean = false
)

data class ConversationSummary(
    val conversationKey: String,
    val packageName: String,
    val sender: String,
    val lastMessage: String,
    val lastTimestamp: Long,
    val unseenCount: Int,
    val hasDirectReply: Boolean
)
