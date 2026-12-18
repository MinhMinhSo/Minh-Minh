package com.minhminhso.biberon.data

import kotlinx.coroutines.flow.Flow

class FeedRepository(private val dao: FeedDao) {

    fun observeAll(): Flow<List<Feed>> = dao.observeAll()

    suspend fun latest(): Feed? = dao.latest()

    suspend fun add(feed: Feed) {
        dao.insert(feed)
    }

    suspend fun delete(feed: Feed) {
        dao.delete(feed)
    }

    suspend fun importAll(parsed: List<CsvHelper.ParsedFeed>, type: FeedType): Int {
        var added = 0
        for (item in parsed) {
            if (dao.findByTimestamp(item.timestamp) == null) {
                dao.insert(
                    Feed(
                        timestamp = item.timestamp,
                        amountMl = item.amountMl,
                        note = item.note,
                        type = type
                    )
                )
                added++
            }
        }
        return added
    }
}
