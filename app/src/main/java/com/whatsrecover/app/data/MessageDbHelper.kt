package com.whatsrecover.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.concurrent.CopyOnWriteArraySet

class MessageDbHelper private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    fun interface OnDataChangedListener {
        fun onDataChanged()
    }

    private val listeners = CopyOnWriteArraySet<OnDataChangedListener>()

    fun addListener(listener: OnDataChangedListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: OnDataChangedListener) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        for (listener in listeners) {
            listener.onDataChanged()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGES (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PACKAGE TEXT NOT NULL,
                $COL_CHAT_TITLE TEXT NOT NULL,
                $COL_SENDER_NAME TEXT NOT NULL,
                $COL_MESSAGE_TEXT TEXT NOT NULL,
                $COL_IS_GROUP INTEGER NOT NULL DEFAULT 0,
                $COL_IS_DELETED INTEGER NOT NULL DEFAULT 0,
                $COL_MSG_TIMESTAMP INTEGER NOT NULL,
                $COL_CAPTURED_AT INTEGER NOT NULL,
                $COL_DELETED_AT INTEGER,
                $COL_DEDUP_KEY TEXT NOT NULL UNIQUE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_chat ON $TABLE_MESSAGES($COL_PACKAGE, $COL_CHAT_TITLE)")
        db.execSQL("CREATE INDEX idx_deleted ON $TABLE_MESSAGES($COL_IS_DELETED, $COL_MSG_TIMESTAMP DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial version 1
    }

    /**
     * Inserts a message if its dedupKey does not already exist.
     * Returns true if a new row was inserted.
     */
    fun insertMessage(message: RecoveredMessage): Boolean {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_PACKAGE, message.packageName)
            put(COL_CHAT_TITLE, message.chatTitle)
            put(COL_SENDER_NAME, message.senderName)
            put(COL_MESSAGE_TEXT, message.messageText)
            put(COL_IS_GROUP, if (message.isGroup) 1 else 0)
            put(COL_IS_DELETED, if (message.isDeleted) 1 else 0)
            put(COL_MSG_TIMESTAMP, message.msgTimestamp)
            put(COL_CAPTURED_AT, message.capturedAt)
            if (message.deletedAt != null) {
                put(COL_DELETED_AT, message.deletedAt)
            } else {
                putNull(COL_DELETED_AT)
            }
            put(COL_DEDUP_KEY, message.dedupKey)
        }
        val rowId = db.insertWithOnConflict(TABLE_MESSAGES, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        val inserted = rowId != -1L
        if (inserted) {
            notifyListeners()
        }
        return inserted
    }

    /**
     * Marks the most recent non-deleted message in the specified chat as deleted.
     * Optionally narrows by senderName when available (useful in group chats).
     * Returns the updated RecoveredMessage, or null if no prior captured message existed.
     */
    fun markLatestAsDeleted(
        packageName: String,
        chatTitle: String,
        senderHint: String?,
        deletedAt: Long
    ): RecoveredMessage? {
        val db = writableDatabase
        var candidate: RecoveredMessage? = null

        val queryBySender = !senderHint.isNullOrBlank() && senderHint != chatTitle
        if (queryBySender) {
            candidate = findLatestNonDeleted(db, packageName, chatTitle, senderHint)
        }
        if (candidate == null) {
            candidate = findLatestNonDeleted(db, packageName, chatTitle, null)
        }

        if (candidate != null) {
            val values = ContentValues().apply {
                put(COL_IS_DELETED, 1)
                put(COL_DELETED_AT, deletedAt)
            }
            db.update(
                TABLE_MESSAGES,
                values,
                "$COL_ID = ?",
                arrayOf(candidate.id.toString())
            )
            notifyListeners()
            return candidate.copy(isDeleted = true, deletedAt = deletedAt)
        }
        return null
    }

    private fun findLatestNonDeleted(
        db: SQLiteDatabase,
        packageName: String,
        chatTitle: String,
        senderName: String?
    ): RecoveredMessage? {
        val selection = buildString {
            append("$COL_PACKAGE = ? AND $COL_CHAT_TITLE = ? AND $COL_IS_DELETED = 0")
            if (!senderName.isNullOrBlank()) {
                append(" AND $COL_SENDER_NAME = ?")
            }
        }
        val args = if (!senderName.isNullOrBlank()) {
            arrayOf(packageName, chatTitle, senderName)
        } else {
            arrayOf(packageName, chatTitle)
        }
        db.query(
            TABLE_MESSAGES,
            null,
            selection,
            args,
            null,
            null,
            "$COL_MSG_TIMESTAMP DESC, $COL_ID DESC",
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursorToMessage(cursor)
            }
        }
        return null
    }

    fun getChatSummaries(
        packageFilter: String? = null,
        searchQuery: String? = null
    ): List<ChatSummary> {
        val db = readableDatabase
        val result = mutableListOf<ChatSummary>()

        val whereClauses = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (!packageFilter.isNullOrBlank()) {
            whereClauses.add("$COL_PACKAGE = ?")
            args.add(packageFilter)
        }
        if (!searchQuery.isNullOrBlank()) {
            whereClauses.add("($COL_CHAT_TITLE LIKE ? OR $COL_MESSAGE_TEXT LIKE ? OR $COL_SENDER_NAME LIKE ?)")
            val like = "%${searchQuery.trim()}%"
            args.add(like)
            args.add(like)
            args.add(like)
        }

        val whereSql = if (whereClauses.isNotEmpty()) {
            "WHERE " + whereClauses.joinToString(" AND ")
        } else {
            ""
        }

        val sql = """
            SELECT
                m.$COL_PACKAGE,
                m.$COL_CHAT_TITLE,
                COUNT(*) AS total_count,
                SUM(CASE WHEN m.$COL_IS_DELETED = 1 THEN 1 ELSE 0 END) AS deleted_count,
                MAX(m.$COL_IS_GROUP) AS is_group,
                MAX(m.$COL_MSG_TIMESTAMP) AS max_ts
            FROM $TABLE_MESSAGES m
            $whereSql
            GROUP BY m.$COL_PACKAGE, m.$COL_CHAT_TITLE
            ORDER BY max_ts DESC
        """.trimIndent()

        db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val pkg = cursor.getString(0)
                val chat = cursor.getString(1)
                val total = cursor.getInt(2)
                val deletedCount = cursor.getInt(3)
                val isGroup = cursor.getInt(4) == 1

                val latestMsg = getLatestMessageForChat(db, pkg, chat)
                if (latestMsg != null) {
                    result.add(
                        ChatSummary(
                            packageName = pkg,
                            chatTitle = chat,
                            lastSenderName = latestMsg.senderName,
                            lastMessageText = latestMsg.messageText,
                            lastTimestamp = latestMsg.msgTimestamp,
                            totalCount = total,
                            deletedCount = deletedCount,
                            isGroup = isGroup,
                            lastMessageDeleted = latestMsg.isDeleted
                        )
                    )
                }
            }
        }
        return result
    }

    private fun getLatestMessageForChat(
        db: SQLiteDatabase,
        packageName: String,
        chatTitle: String
    ): RecoveredMessage? {
        db.query(
            TABLE_MESSAGES,
            null,
            "$COL_PACKAGE = ? AND $COL_CHAT_TITLE = ?",
            arrayOf(packageName, chatTitle),
            null,
            null,
            "$COL_MSG_TIMESTAMP DESC, $COL_ID DESC",
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return cursorToMessage(cursor)
            }
        }
        return null
    }

    fun getMessagesForChat(packageName: String, chatTitle: String): List<RecoveredMessage> {
        val db = readableDatabase
        val list = mutableListOf<RecoveredMessage>()
        db.query(
            TABLE_MESSAGES,
            null,
            "$COL_PACKAGE = ? AND $COL_CHAT_TITLE = ?",
            arrayOf(packageName, chatTitle),
            null,
            null,
            "$COL_MSG_TIMESTAMP ASC, $COL_ID ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToMessage(cursor))
            }
        }
        return list
    }

    fun getDeletedMessages(
        packageFilter: String? = null,
        searchQuery: String? = null
    ): List<RecoveredMessage> {
        val db = readableDatabase
        val list = mutableListOf<RecoveredMessage>()
        val whereClauses = mutableListOf("$COL_IS_DELETED = 1")
        val args = mutableListOf<String>()

        if (!packageFilter.isNullOrBlank()) {
            whereClauses.add("$COL_PACKAGE = ?")
            args.add(packageFilter)
        }
        if (!searchQuery.isNullOrBlank()) {
            whereClauses.add("($COL_CHAT_TITLE LIKE ? OR $COL_MESSAGE_TEXT LIKE ? OR $COL_SENDER_NAME LIKE ?)")
            val like = "%${searchQuery.trim()}%"
            args.add(like)
            args.add(like)
            args.add(like)
        }

        db.query(
            TABLE_MESSAGES,
            null,
            whereClauses.joinToString(" AND "),
            args.toTypedArray(),
            null,
            null,
            "COALESCE($COL_DELETED_AT, $COL_MSG_TIMESTAMP) DESC, $COL_ID DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToMessage(cursor))
            }
        }
        return list
    }

    fun getCounts(): Pair<Int, Int> {
        val db = readableDatabase
        db.rawQuery(
            "SELECT COUNT(*), COALESCE(SUM(CASE WHEN $COL_IS_DELETED = 1 THEN 1 ELSE 0 END), 0) FROM $TABLE_MESSAGES",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return Pair(cursor.getInt(0), cursor.getInt(1))
            }
        }
        return Pair(0, 0)
    }

    fun deleteChat(packageName: String, chatTitle: String) {
        writableDatabase.delete(
            TABLE_MESSAGES,
            "$COL_PACKAGE = ? AND $COL_CHAT_TITLE = ?",
            arrayOf(packageName, chatTitle)
        )
        notifyListeners()
    }

    fun deleteMessageById(id: Long) {
        writableDatabase.delete(
            TABLE_MESSAGES,
            "$COL_ID = ?",
            arrayOf(id.toString())
        )
        notifyListeners()
    }

    fun clearAll() {
        writableDatabase.delete(TABLE_MESSAGES, null, null)
        notifyListeners()
    }

    private fun cursorToMessage(cursor: Cursor): RecoveredMessage {
        val deletedAtIdx = cursor.getColumnIndexOrThrow(COL_DELETED_AT)
        return RecoveredMessage(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)),
            packageName = cursor.getString(cursor.getColumnIndexOrThrow(COL_PACKAGE)),
            chatTitle = cursor.getString(cursor.getColumnIndexOrThrow(COL_CHAT_TITLE)),
            senderName = cursor.getString(cursor.getColumnIndexOrThrow(COL_SENDER_NAME)),
            messageText = cursor.getString(cursor.getColumnIndexOrThrow(COL_MESSAGE_TEXT)),
            isGroup = cursor.getInt(cursor.getColumnIndexOrThrow(COL_IS_GROUP)) == 1,
            isDeleted = cursor.getInt(cursor.getColumnIndexOrThrow(COL_IS_DELETED)) == 1,
            msgTimestamp = cursor.getLong(cursor.getColumnIndexOrThrow(COL_MSG_TIMESTAMP)),
            capturedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CAPTURED_AT)),
            deletedAt = if (cursor.isNull(deletedAtIdx)) null else cursor.getLong(deletedAtIdx),
            dedupKey = cursor.getString(cursor.getColumnIndexOrThrow(COL_DEDUP_KEY))
        )
    }

    companion object {
        private const val DB_NAME = "whatsrecover.db"
        private const val DB_VERSION = 1

        private const val TABLE_MESSAGES = "messages"
        private const val COL_ID = "id"
        private const val COL_PACKAGE = "package_name"
        private const val COL_CHAT_TITLE = "chat_title"
        private const val COL_SENDER_NAME = "sender_name"
        private const val COL_MESSAGE_TEXT = "message_text"
        private const val COL_IS_GROUP = "is_group"
        private const val COL_IS_DELETED = "is_deleted"
        private const val COL_MSG_TIMESTAMP = "msg_timestamp"
        private const val COL_CAPTURED_AT = "captured_at"
        private const val COL_DELETED_AT = "deleted_at"
        private const val COL_DEDUP_KEY = "dedup_key"

        @Volatile
        private var instance: MessageDbHelper? = null

        fun getInstance(context: Context): MessageDbHelper {
            return instance ?: synchronized(this) {
                instance ?: MessageDbHelper(context).also { instance = it }
            }
        }
    }
}
