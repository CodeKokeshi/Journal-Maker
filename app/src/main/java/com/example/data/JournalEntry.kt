package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Entity(tableName = "journal_entries")
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val category: String = "General"
) {
    // Returns month-year format, e.g., "July 2026"
    fun getFormattedMonthYear(): String {
        val sdf = SimpleDateFormat("MMMM yyyy", Locale.US)
        return sdf.format(Date(timestamp))
    }

    // Returns date format, e.g., "07/04/2026"
    fun getFormattedDate(): String {
        val sdf = SimpleDateFormat("MM/dd/yyyy", Locale.US)
        return sdf.format(Date(timestamp))
    }

    // Returns time format, e.g., "7AM" or "7:15AM"
    fun getFormattedTime(): String {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        val minutes = calendar.get(Calendar.MINUTE)
        val pattern = if (minutes == 0) "ha" else "h:mma"
        val sdf = SimpleDateFormat(pattern, Locale.US)
        return sdf.format(Date(timestamp)).uppercase(Locale.US)
    }

    // Returns the header string as requested, with a placeholder for the Day sequence index
    fun getFormattedHeader(dayIndex: Int): String {
        return "Day ${String.format(Locale.US, "%02d", dayIndex)} (${getFormattedDate()} - ${getFormattedTime()})"
    }
}
