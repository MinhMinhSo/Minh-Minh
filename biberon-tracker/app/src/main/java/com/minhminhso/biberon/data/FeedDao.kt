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

    @Query("SELECT * FROM feeds WHERE timestamp = :timestamp LIMIT 1")
    suspend fun findByTimestamp(timestamp: Long): Feed?
}
