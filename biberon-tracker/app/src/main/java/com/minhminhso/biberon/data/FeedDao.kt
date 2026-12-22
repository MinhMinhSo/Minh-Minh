package com.minhminhso.biberon.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedDao {

    @Insert
    suspend fun insert(feed: Feed): Long

    @Delete
    suspend fun delete(feed: Feed)

    @Query("SELECT * FROM feeds ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<Feed>>

    @Query("SELECT * FROM feeds ORDER BY timestamp DESC LIMIT 1")
    suspend fun latest(): Feed?

    @Query(
        "SELECT * FROM feeds WHERE type NOT IN (" +
            "'SLEEP', 'DIAPER', 'NURSING', 'MEDICATION', 'TEMPERATURE', 'WEIGHT', 'HEIGHT') " +
            "ORDER BY timestamp DESC LIMIT 1"
    )
    suspend fun latestMilk(): Feed?

    @Query("SELECT * FROM feeds WHERE type = :type ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestOfType(type: FeedType): Feed?

    @Query("SELECT * FROM feeds WHERE type = :type ORDER BY timestamp DESC")
    suspend fun allOfType(type: FeedType): List<Feed>

    @Query("SELECT * FROM feeds WHERE timestamp = :timestamp LIMIT 1")
    suspend fun findByTimestamp(timestamp: Long): Feed?

    @Query("SELECT * FROM feeds")
    suspend fun all(): List<Feed>

    @Query("SELECT * FROM feeds WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): Feed?

    @Query(
        "UPDATE feeds SET timestamp = :timestamp, amountMl = :amountMl, note = :note, type = :type " +
            "WHERE uuid = :uuid"
    )
    suspend fun updateByUuid(uuid: String, timestamp: Long, amountMl: Int, note: String, type: FeedType)

    @Query("SELECT * FROM feeds WHERE uuid = ''")
    suspend fun withEmptyUuid(): List<Feed>

    @Query("UPDATE feeds SET uuid = :uuid WHERE id = :id")
    suspend fun setUuid(id: Long, uuid: String)

    @Query("DELETE FROM feeds WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}
