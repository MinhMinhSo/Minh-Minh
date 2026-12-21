package com.minhminhso.biberon.data

import android.content.Context
import com.minhminhso.biberon.R

enum class FeedType {
    FORMULA,
    BREAST_MILK,
    PUMPED,
    DIAPER,
    SLEEP,
    NURSING,
    MEDICATION,
    TEMPERATURE,
    WEIGHT,
    HEIGHT;

    fun labelRes(): Int = when (this) {
        FORMULA -> R.string.type_formula
        BREAST_MILK -> R.string.type_breast
        PUMPED -> R.string.type_pumped
        DIAPER -> R.string.type_diaper
        SLEEP -> R.string.type_sleep
        NURSING -> R.string.type_nursing
        MEDICATION -> R.string.type_medication
        TEMPERATURE -> R.string.type_temperature
        WEIGHT -> R.string.type_weight
        HEIGHT -> R.string.type_height
    }

    val isMilk: Boolean
        get() = this == FORMULA || this == BREAST_MILK || this == PUMPED

    val isFeed: Boolean
        get() = isMilk || this == NURSING
}
