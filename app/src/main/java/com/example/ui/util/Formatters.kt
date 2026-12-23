package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    fun formatPower(watts: Float): String {
        val absW = abs(watts)
        return if (absW >= 1000f) {
            "${"%.2f".format(Locale.US, absW / 1000f)} kW"
        } else {
            "${absW.toInt()} W"
        }
    }

    fun formatSignedPower(watts: Float): String {
        val sign = when {
            watts > 5f -> "+"
            watts < -5f -> "−"
            else -> ""
        }
        return "$sign${formatPower(watts)}"
    }

    fun formatTemp(celsius: Float, useFahrenheit: Boolean): String {
        return if (useFahrenheit) {
            val f = celsius * 9f / 5f + 32f
            "${"%.1f".format(Locale.US, f)}°F"
        } else {
            "${"%.1f".format(Locale.US, celsius)}°C"
        }
    }

    fun formatDuration(minutes: Int?): String {
        if (minutes == null) return "—"
        if (minutes <= 0) return "< 1 min"
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}h ${m.toString().padStart(2, '0')}m" else "${m} min"
    }

    fun formatTime(timestampMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }

    fun formatShortTime(timestampMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date(timestampMs))
    }
}
