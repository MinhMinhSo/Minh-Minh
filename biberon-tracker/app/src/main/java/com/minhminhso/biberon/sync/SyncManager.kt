package com.minhminhso.biberon.sync

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.minhminhso.biberon.BuildConfig
import com.minhminhso.biberon.data.Feed
import com.minhminhso.biberon.data.FeedDao
import com.minhminhso.biberon.data.FeedType
import java.security.SecureRandom
import kotlinx.coroutines.tasks.await

class SyncManager(
    private val dao: FeedDao,
    context: Context
) {

    private val prefs = context.getSharedPreferences("sync_prefs", Context.MODE_PRIVATE)

    fun cachedFamily(): String? = prefs.getString(KEY_FAMILY, null)

    fun clearCache() {
        prefs.edit().remove(KEY_FAMILY).apply()
    }

    suspend fun ensureFamily(): String? {
        cachedFamily()?.let { return it }
        val uid = currentUser()?.uid ?: return null
        val doc = FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .get()
            .await()
        val family = doc.getString("family") ?: return null
        prefs.edit().putString(KEY_FAMILY, family).apply()
        return family
    }

    suspend fun createFamily(): String {
        val uid = currentUser()?.uid ?: error("not_logged_in")
        val code = generateCode()
        FirebaseFirestore.getInstance()
            .collection("families")
            .document(code)
            .set(
                mapOf(
                    "owner" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .set(mapOf("family" to code))
            .await()
        prefs.edit().putString(KEY_FAMILY, code).apply()
        return code
    }

    suspend fun joinFamily(rawCode: String) {
        val uid = currentUser()?.uid ?: error("not_logged_in")
        val code = rawCode.trim().uppercase()
        val snapshot = FirebaseFirestore.getInstance()
            .collection("families")
            .document(code)
            .get()
            .await()
        if (!snapshot.exists()) error("family_not_found")
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .set(mapOf("family" to code))
            .await()
        prefs.edit().putString(KEY_FAMILY, code).apply()
    }

    suspend fun leaveFamily() {
        val uid = currentUser()?.uid
        if (uid != null) {
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .update("family", FieldValue.delete())
                .await()
        }
        clearCache()
    }

    suspend fun syncNow(): Int {
        val family = ensureFamily() ?: return 0
        val firestore = FirebaseFirestore.getInstance()
        val feedsCollection = firestore.collection("families").document(family).collection("feeds")

        var pulled = 0
        val remote = feedsCollection.get().await()
        for (doc in remote.documents) {
            val uuid = doc.id
            val feed = docToFeed(doc, uuid) ?: continue
            val existing = dao.findByUuid(uuid)
            if (existing == null) {
                dao.insert(feed)
                pulled++
            } else if (existing.timestamp != feed.timestamp ||
                existing.amountMl != feed.amountMl ||
                existing.note != feed.note ||
                existing.type != feed.type
            ) {
                dao.updateByUuid(uuid, feed.timestamp, feed.amountMl, feed.note, feed.type)
            }
        }

        val local = dao.all()
        local.chunked(MAX_BATCH).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { feed ->
                batch.set(
                    feedsCollection.document(feed.uuid),
                    mapOf(
                        "timestamp" to feed.timestamp,
                        "amountMl" to feed.amountMl,
                        "note" to feed.note,
                        "type" to feed.type.name,
                        "author" to feed.author
                    )
                )
            }
            batch.commit().await()
        }
        return pulled
    }

    private fun docToFeed(doc: com.google.firebase.firestore.QueryDocumentSnapshot, uuid: String): Feed? {
        val timestamp = (doc.getLong("timestamp") ?: return null)
        val amount = (doc.getLong("amountMl") ?: 0L).toInt()
        val note = doc.getString("note") ?: ""
        val type = FeedType.values().firstOrNull { it.name == doc.getString("type") } ?: FeedType.FORMULA
        val author = doc.getString("author") ?: ""
        return Feed(timestamp = timestamp, amountMl = amount, note = note, type = type, uuid = uuid, author = author)
    }

    companion object {
        private const val KEY_FAMILY = "family_code"
        private const val MAX_BATCH = 400
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val CODE_LENGTH = 6

        fun isConfigured(): Boolean =
            BuildConfig.FIREBASE_API_KEY.isNotBlank() &&
                BuildConfig.FIREBASE_PROJECT_ID.isNotBlank() &&
                BuildConfig.FIREBASE_APP_ID.isNotBlank()

        fun currentUser() =
            if (isConfigured()) FirebaseAuth.getInstance().currentUser else null

        fun isLoggedIn(): Boolean = currentUser() != null

        fun userEmail(): String? = currentUser()?.email

        private fun generateCode(): String {
            val random = SecureRandom()
            val sb = StringBuilder(CODE_LENGTH)
            repeat(CODE_LENGTH) { sb.append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]) }
            return sb.toString()
        }
    }
}
