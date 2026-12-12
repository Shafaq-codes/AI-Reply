package com.aireply.keyboard.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.concurrent.TimeUnit

data class ChatPair(
    val contactAlias: String,
    val incoming: String,
    val reply: String,
    val timestamp: Long
)

class LocalChatStore(context: Context) :
    SQLiteOpenHelper(context, "ai_reply_local.db", null, 1) {

    private val prefs = PrefsManager(context)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE chat_pairs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                contact_alias TEXT NOT NULL,
                incoming_text TEXT NOT NULL,
                user_reply TEXT NOT NULL,
                app_package TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS chat_pairs")
        onCreate(db)
    }

    fun savePair(
        rawSender: String,
        incomingText: String,
        userReply: String,
        appPackage: String
    ) {
        val cleanIncoming = scrubPii(incomingText, rawSender)
        val cleanReply = scrubPii(userReply, rawSender)
        if (cleanIncoming.isBlank() || cleanReply.isBlank()) return

        val now = System.currentTimeMillis()
        if (prefs.firstLearnedAt == 0L) {
            prefs.firstLearnedAt = now
        }

        val values = ContentValues().apply {
            put("contact_alias", "Friend")
            put("incoming_text", cleanIncoming)
            put("user_reply", cleanReply)
            put("app_package", appPackage)
            put("created_at", now)
        }
        writableDatabase.insert("chat_pairs", null, values)
    }

    fun getPairCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM chat_pairs", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun getLearningDay(): Int {
        val first = prefs.firstLearnedAt
        if (first == 0L) return 1
        val days = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - first).toInt() + 1
        return days.coerceIn(1, 3)
    }

    fun isTrainingReady(): Boolean {
        val count = getPairCount()
        val first = prefs.firstLearnedAt
        val elapsedDays = if (first == 0L) 0 else TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - first)
        return count >= 50 || elapsedDays >= 3
    }

    fun getRecentPairs(limit: Int = 6): List<ChatPair> {
        val list = mutableListOf<ChatPair>()
        readableDatabase.rawQuery(
            "SELECT contact_alias, incoming_text, user_reply, created_at FROM chat_pairs ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    ChatPair(
                        contactAlias = cursor.getString(0),
                        incoming = cursor.getString(1),
                        reply = cursor.getString(2),
                        timestamp = cursor.getLong(3)
                    )
                )
            }
        }
        return list
    }

    fun wipeAll() {
        writableDatabase.delete("chat_pairs", null, null)
        prefs.firstLearnedAt = 0L
        prefs.styleProfile = ""
        prefs.lastIncomingMessage = ""
    }

    companion object {
        private val EMAIL_REGEX = Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}")
        private val PHONE_REGEX = Regex("\\+?\\d[\\d\\s-]{7,15}\\d")
        private val OTP_REGEX = Regex("\\b\\d{4,8}\\b")
        private val URL_REGEX = Regex("https?://\\S+")

        fun scrubPii(text: String, senderName: String): String {
            var scrubbed = text.trim()
            if (senderName.isNotBlank() && senderName.length > 2) {
                scrubbed = scrubbed.replace(senderName, "[Friend]", ignoreCase = true)
            }
            scrubbed = EMAIL_REGEX.replace(scrubbed, "[email]")
            scrubbed = PHONE_REGEX.replace(scrubbed, "[phone]")
            scrubbed = URL_REGEX.replace(scrubbed, "[link]")
            scrubbed = OTP_REGEX.replace(scrubbed, "[code]")
            return scrubbed
        }
    }
}
