package com.samyukt.replyghost.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private class GhostDbHelper(context: Context) :
    SQLiteOpenHelper(context, "replyghost.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                conversation_key TEXT NOT NULL,
                sender TEXT NOT NULL,
                text TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                is_seen INTEGER NOT NULL DEFAULT 0,
                has_direct_reply INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_conv_ts ON messages(conversation_key, timestamp DESC)")
        db.execSQL("CREATE INDEX idx_pkg_seen ON messages(package_name, is_seen)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS messages")
        onCreate(db)
    }
}

class GhostRepository private constructor(context: Context) {
    private val dbHelper = GhostDbHelper(context.applicationContext)

    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    private val _conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())
    val conversations: StateFlow<List<ConversationSummary>> = _conversations.asStateFlow()

    private val _unseenCountByPackage = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unseenCountByPackage: StateFlow<Map<String, Int>> = _unseenCountByPackage.asStateFlow()

    init {
        refresh()
    }

    @Synchronized
    fun insertMessage(entity: MessageEntity): Long {
        // Deduplicate exact repeat notification posted within 4 seconds
        val recent = _messages.value.firstOrNull {
            it.conversationKey == entity.conversationKey &&
                it.text == entity.text &&
                kotlin.math.abs(it.timestamp - entity.timestamp) < 4_000L
        }
        if (recent != null) return recent.id

        val values = ContentValues().apply {
            put("package_name", entity.packageName)
            put("conversation_key", entity.conversationKey)
            put("sender", entity.sender)
            put("text", entity.text)
            put("timestamp", entity.timestamp)
            put("is_seen", if (entity.isSeen) 1 else 0)
            put("has_direct_reply", if (entity.hasDirectReply) 1 else 0)
        }
        val rowId = dbHelper.writableDatabase.insert("messages", null, values)
        refresh()
        return rowId
    }

    @Synchronized
    fun markConversationSeen(conversationKey: String) {
        val values = ContentValues().apply { put("is_seen", 1) }
        dbHelper.writableDatabase.update(
            "messages",
            values,
            "conversation_key = ? AND is_seen = 0",
            arrayOf(conversationKey)
        )
        refresh()
    }

    @Synchronized
    fun markPackageSeen(packageName: String) {
        val values = ContentValues().apply { put("is_seen", 1) }
        dbHelper.writableDatabase.update(
            "messages",
            values,
            "package_name = ? AND is_seen = 0",
            arrayOf(packageName)
        )
        refresh()
    }

    @Synchronized
    fun clearAll() {
        dbHelper.writableDatabase.delete("messages", null, null)
        refresh()
    }

    fun getRecentMessagesForConversation(conversationKey: String, limit: Int = 5): List<MessageEntity> =
        _messages.value
            .filter { it.conversationKey == conversationKey }
            .sortedBy { it.timestamp }
            .takeLast(limit)

    fun getLatestConversationForPackage(packageName: String): ConversationSummary? =
        _conversations.value.firstOrNull { it.packageName == packageName }

    fun getConversationsForPackage(packageName: String): List<ConversationSummary> =
        _conversations.value.filter { it.packageName == packageName }

    @Synchronized
    fun refresh() {
        val list = mutableListOf<MessageEntity>()
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT id, package_name, conversation_key, sender, text, timestamp, is_seen, has_direct_reply FROM messages ORDER BY timestamp DESC LIMIT 400",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    MessageEntity(
                        id = cursor.getLong(0),
                        packageName = cursor.getString(1),
                        conversationKey = cursor.getString(2),
                        sender = cursor.getString(3),
                        text = cursor.getString(4),
                        timestamp = cursor.getLong(5),
                        isSeen = cursor.getInt(6) == 1,
                        hasDirectReply = cursor.getInt(7) == 1
                    )
                )
            }
        }
        _messages.value = list

        val grouped = list.groupBy { it.conversationKey }
        val summaries = grouped.map { (key, msgs) ->
            val latest = msgs.maxByOrNull { it.timestamp } ?: msgs.first()
            ConversationSummary(
                conversationKey = key,
                packageName = latest.packageName,
                sender = latest.sender,
                lastMessage = latest.text,
                lastTimestamp = latest.timestamp,
                unseenCount = msgs.count { !it.isSeen },
                hasDirectReply = latest.hasDirectReply || ReplyStore.hasReply(key)
            )
        }.sortedByDescending { it.lastTimestamp }
        _conversations.value = summaries

        val counts = mutableMapOf<String, Int>()
        for (summary in summaries) {
            if (summary.unseenCount > 0) {
                counts[summary.packageName] = (counts[summary.packageName] ?: 0) + summary.unseenCount
            }
        }
        _unseenCountByPackage.value = counts
    }

    companion object {
        @Volatile
        private var instance: GhostRepository? = null

        fun get(context: Context): GhostRepository =
            instance ?: synchronized(this) {
                instance ?: GhostRepository(context).also { instance = it }
            }
    }
}
