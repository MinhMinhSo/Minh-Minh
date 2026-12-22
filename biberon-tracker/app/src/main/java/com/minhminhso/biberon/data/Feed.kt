package com.minhminhso.biberon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "feeds")
data class Feed(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val amountMl: Int,
    val note: String = "",
    val type: FeedType = FeedType.FORMULA,
    val uuid: String = "",
    val author: String = ""
)
