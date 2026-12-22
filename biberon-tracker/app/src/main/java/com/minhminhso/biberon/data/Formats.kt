package com.minhminhso.biberon.data

import java.util.Locale

object Formats {

    fun duration(minutes: Int): String =
        if (minutes >= 60) "${minutes / 60} h ${minutes % 60} m" else "$minutes m"

    fun temperature(tenths: Int): String =
        "${String.format(Locale.FRENCH, "%.1f", tenths / 10.0)} °C"

    fun weight(grams: Int): String {
        val kg = grams / 1000.0
        return if (grams % 1000 == 0) "${grams / 1000} kg"
        else "${String.format(Locale.FRENCH, "%.2f", kg)} kg"
    }

    fun height(millimeters: Int): String {
        val cm = millimeters / 10.0
        return if (millimeters % 10 == 0) "${millimeters / 10} cm"
        else "${String.format(Locale.FRENCH, "%.1f", cm)} cm"
    }
}
