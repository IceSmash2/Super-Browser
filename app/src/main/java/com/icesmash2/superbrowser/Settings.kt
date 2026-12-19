package com.icesmash2.superbrowser

import android.content.Context

/** App settings stored on the phone. */
object Settings {
    private const val FILE = "settings"
    private const val READ_QUEUE_UPDATES = "experimental_read_queue_updates"

    /**
     * Experimental, off by default: watches the queue's own status updates for
     * a place-in-line number through this app's DevTools inspector. Turning it
     * on or off takes effect right away on open tiles, without reloading them.
     */
    fun readQueueUpdates(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(READ_QUEUE_UPDATES, false)

    fun setReadQueueUpdates(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(READ_QUEUE_UPDATES, on).apply()
        if (on) DevToolsReader.start() else DevToolsReader.stop()
    }

    private const val INSPECTOR_ACCEPTED = "experimental_inspector_accepted"

    /** Whether the person has already accepted the warning for the inspector reader. */
    fun inspectorAccepted(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(INSPECTOR_ACCEPTED, false)

    fun setInspectorAccepted(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(INSPECTOR_ACCEPTED, true).apply()
    }
}
