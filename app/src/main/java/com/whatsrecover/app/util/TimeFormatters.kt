package com.whatsrecover.app.util

import android.text.format.DateUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatters {
    private val timeOnlyFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    fun formatShort(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return if (DateUtils.isToday(epochMs)) {
            timeOnlyFormat.format(Date(epochMs))
        } else {
            dateTimeFormat.format(Date(epochMs))
        }
    }

    fun formatDetailed(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return dateTimeFormat.format(Date(epochMs))
    }
}
