package com.minhminhso.biberon.ui

data class ChartSegment(val value: Int, val color: Int)

data class ChartDay(val dayStart: Long, val segments: List<ChartSegment>)
