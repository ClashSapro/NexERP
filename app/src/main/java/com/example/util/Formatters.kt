package com.example.util

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val indianLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()

fun formatCurrency(amount: Double, symbol: String = "₹"): String {
    val formatter = NumberFormat.getNumberInstance(indianLocale).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val absFormatted = formatter.format(kotlin.math.abs(amount))
    return if (amount < 0) "-$symbol$absFormatted" else "$symbol$absFormatted"
}

fun formatCompactCurrency(amount: Double, symbol: String = "₹"): String {
    val abs = kotlin.math.abs(amount)
    val sign = if (amount < 0) "-" else ""
    return when {
        abs >= 1_00_00_000.0 -> "$sign$symbol${String.format(Locale.US, "%.2f", abs / 1_00_00_000.0)}Cr"
        abs >= 1_00_000.0 -> "$sign$symbol${String.format(Locale.US, "%.2f", abs / 1_00_000.0)}L"
        abs >= 1_000.0 -> "$sign$symbol${String.format(Locale.US, "%.1f", abs / 1_000.0)}K"
        else -> formatCurrency(amount, symbol)
    }
}

fun formatDate(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Pending sync"
    return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(date)
}

fun formatDateTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Pending sync"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
}

fun formatDateFromMillis(millis: Long): String {
    return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
}

fun csvEscape(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    val escaped = value.replace("\"", "\"\"")
    return if (needsQuotes) "\"$escaped\"" else escaped
}
