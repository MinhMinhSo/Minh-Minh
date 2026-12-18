package com.minhminhso.biberon.ui

import com.minhminhso.biberon.data.Feed

sealed class HistoryRow {
    data class Header(val dayStart: Long, val summary: String) : HistoryRow()
    data class Entry(val feed: Feed) : HistoryRow()
}
