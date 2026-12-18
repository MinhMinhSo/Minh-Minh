package com.minhminhso.biberon.data

import androidx.room.TypeConverter

class Converters {

    @TypeConverter
    fun fromFeedType(type: FeedType): String = type.name

    @TypeConverter
    fun toFeedType(value: String): FeedType =
        FeedType.values().firstOrNull { it.name == value } ?: FeedType.FORMULA
}
