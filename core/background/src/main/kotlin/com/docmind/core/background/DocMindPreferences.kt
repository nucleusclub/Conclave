package com.docmind.core.background

import android.content.Context
import android.content.SharedPreferences

class DocMindPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var ocrEnabled: Boolean
        get() = prefs.getBoolean(KEY_OCR_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_OCR_ENABLED, value).apply()

    var batteryAwareProcessing: Boolean
        get() = prefs.getBoolean(KEY_BATTERY_AWARE, true)
        set(value) = prefs.edit().putBoolean(KEY_BATTERY_AWARE, value).apply()

    var semanticSearchEnabled: Boolean
        get() = prefs.getBoolean(KEY_SEMANTIC_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SEMANTIC_ENABLED, value).apply()

    var watchedFolderUri: String?
        get() = prefs.getString(KEY_WATCHED_FOLDER_URI, null)
        set(value) = prefs.edit().putString(KEY_WATCHED_FOLDER_URI, value).apply()

    companion object {
        private const val PREFS_NAME = "docmind_prefs"
        private const val KEY_OCR_ENABLED = "ocr_enabled"
        private const val KEY_BATTERY_AWARE = "battery_aware"
        private const val KEY_SEMANTIC_ENABLED = "semantic_enabled"
        private const val KEY_WATCHED_FOLDER_URI = "watched_folder_uri"
    }
}
