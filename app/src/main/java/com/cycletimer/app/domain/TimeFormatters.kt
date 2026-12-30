package com.cycletimer.app.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatters {
    private fun timeFmt() = SimpleDateFormat("HH:mm", Locale.getDefault())
    private fun dateTimeFmt() = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    fun formatDuration(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val minutes = safe % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatCountdown(millis: Long): String {
        val safeSec = (millis.coerceAtLeast(0L)) / 1000L
        val h = safeSec / 3600L
        val m = (safeSec % 3600L) / 60L
        val s = safeSec % 60L
        return if (h > 0) {
            String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", m, s)
        }
    }

    fun formatClock(millis: Long): String {
        return timeFmt().format(Date(millis))
    }

    fun formatRelativeClock(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val targetCal = Calendar.getInstance().apply { timeInMillis = targetMillis }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val sameDay = targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return timeFmt().format(Date(targetMillis))

        val tomorrowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val isTomorrow = targetCal.get(Calendar.YEAR) == tomorrowCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == tomorrowCal.get(Calendar.DAY_OF_YEAR)
        if (isTomorrow) return "明天 ${timeFmt().format(Date(targetMillis))}"

        return dateTimeFmt().format(Date(targetMillis))
    }

    fun parseHoursInputToMinutes(input: String): Int? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val value = trimmed.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        val minutes = kotlin.math.round(value * 60.0).toInt()
        return if (minutes > 0) minutes else null
    }

    fun formatMinutesAsDecimalHours(minutes: Int): String {
        return if (minutes % 60 == 0) {
            (minutes / 60).toString()
        } else {
            val raw = String.format(Locale.US, "%.2f", minutes / 60.0)
            raw.trimEnd('0').trimEnd('.')
        }
    }
}
