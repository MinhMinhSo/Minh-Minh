package com.minhminhso.biberon.data

import java.util.UUID
import kotlinx.coroutines.flow.Flow

class FeedRepository(private val dao: FeedDao) {

    fun observeAll(): Flow<List<Feed>> = dao.observeAll()

    suspend fun latest(): Feed? = dao.latest()

    suspend fun latestMilk(): Feed? = dao.latestMilk()

    suspend fun latestOfType(type: FeedType): Feed? = dao.latestOfType(type)

    suspend fun allOfType(type: FeedType): List<Feed> = dao.allOfType(type)

    suspend fun add(feed: Feed, author: String = "") {
        dao.insert(
            feed.copy(
                uuid = feed.uuid.ifBlank { UUID.randomUUID().toString() },
                author = feed.author.ifBlank { author }
            )
        )
    }

    suspend fun delete(feed: Feed) {
        dao.delete(feed)
    }

    suspend fun importAll(parsed: List<CsvHelper.ParsedFeed>, type: FeedType, author: String = ""): Int {
        var added = 0
        for (item in parsed) {
            if (dao.findByTimestamp(item.timestamp) == null) {
                dao.insert(
                    Feed(
                        timestamp = item.timestamp,
                        amountMl = item.amountMl,
                        note = item.note,
                        type = item.type ?: type,
                        uuid = UUID.randomUUID().toString(),
                        author = author
                    )
                )
                added++
            }
        }
        return added
    }

    suspend fun withEmptyUuid(): List<Feed> = dao.withEmptyUuid()

    suspend fun setUuid(id: Long, uuid: String) {
        dao.setUuid(id, uuid)
    }

    suspend fun all(): List<Feed> = dao.all()

    suspend fun findByUuid(uuid: String): Feed? = dao.findByUuid(uuid)

    suspend fun updateByUuid(uuid: String, timestamp: Long, amountMl: Int, note: String, type: FeedType) {
        dao.updateByUuid(uuid, timestamp, amountMl, note, type)
    }

    suspend fun insert(feed: Feed) {
        dao.insert(feed)
    }

    suspend fun deleteByUuid(uuid: String) {
        dao.deleteByUuid(uuid)
    }
}
