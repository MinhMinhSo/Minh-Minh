package com.minhminhso.biberon.data

import android.content.Context
import com.minhminhso.biberon.R

enum class FeedType {
    FORMULA,
    BREAST_MILK,
    PUMPED,
    DIAPER,
    SLEEP;

    fun labelRes(): Int = when (this) {
        FORMULA -> R.string.type_formula
        BREAST_MILK -> R.string.type_breast
        PUMPED -> R.string.type_pumped
        DIAPER -> R.string.type_diaper
        SLEEP -> R.string.type_sleep
    }
}
