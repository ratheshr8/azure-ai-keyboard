package com.azureaikeyboard.data

import android.content.Context
import android.util.Log

object CrashReporter {
    private const val PREFS = "azure_ai_keyboard_crash"
    private const val KEY_LAST = "last_crash"
    private const val TAG = "AzureAiKeyboard"

    fun install(appContext: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            record(appContext, throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun record(context: Context, throwable: Throwable) {
        val message =
            "${throwable.javaClass.name}: ${throwable.message}\n" +
                throwable.stackTraceToString().take(2500)
        Log.e(TAG, message, throwable)
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST, message)
                .commit()
        }
    }

    fun consumeLast(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val value = prefs.getString(KEY_LAST, null)
        if (value != null) {
            prefs.edit().remove(KEY_LAST).commit()
        }
        return value
    }
}
