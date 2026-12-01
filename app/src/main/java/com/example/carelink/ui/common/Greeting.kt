package com.example.carelink.ui.common

import java.util.Calendar

/** "Good morning, Margaret" from the full name; just the greeting when there's no name. */
fun greeting(fullName: String, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
    val part = when (hourOfDay) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val first = fullName.trim().substringBefore(' ')
    return if (first.isBlank()) part else "$part, $first"
}
