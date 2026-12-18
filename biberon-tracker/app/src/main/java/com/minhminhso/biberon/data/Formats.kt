package com.minhminhso.biberon.data

object Formats {

    fun duration(minutes: Int): String =
        if (minutes >= 60) "${minutes / 60} h ${minutes % 60} m" else "$minutes m"
}
