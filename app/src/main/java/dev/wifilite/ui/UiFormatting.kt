package dev.wifilite.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatTimestamp(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
