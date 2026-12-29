package com.whatsrecover.app.util

import android.content.Context

object AppPrefs {
    private const val PREF_NAME = "whatsrecover_prefs"
    private const val KEY_ALERT_ON_DELETE = "alert_on_delete"
    private const val KEY_CAPTURE_BUSINESS = "capture_wa_business"

    fun isAlertOnDeleteEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALERT_ON_DELETE, true)
    }

    fun setAlertOnDeleteEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALERT_ON_DELETE, enabled)
            .apply()
    }

    fun isCaptureBusinessEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CAPTURE_BUSINESS, true)
    }

    fun setCaptureBusinessEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CAPTURE_BUSINESS, enabled)
            .apply()
    }
}
