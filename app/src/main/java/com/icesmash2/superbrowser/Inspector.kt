package com.icesmash2.superbrowser

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast

/** Turning the experimental inspector reader on, with the warning the person accepts once. */
object Inspector {

    fun confirmTurnOn(activity: Activity, onCancel: () -> Unit = {}, onDone: () -> Unit = {}) {
        if (Settings.inspectorAccepted(activity)) {
            turnOn(activity, onDone)
            return
        }
        AlertDialog.Builder(activity)
            .setTitle("Turn on the experimental inspector?")
            .setMessage(
                "This uses the app's built-in DevTools inspector to watch the waiting room's own " +
                    "status updates for a place-in-line number.\n\n" +
                    "Nothing is added to the page and nothing extra is sent. Even so, it's " +
                    "experimental: a waiting room might notice the inspector, which could make a " +
                    "tile look automated and get its queue ID flagged or removed.\n\n" +
                    "The updates may not include a place in line at all.\n\n" +
                    "You can turn it off at any time without reloading anything."
            )
            .setPositiveButton("I understand, turn it on") { _, _ ->
                Settings.setInspectorAccepted(activity)
                turnOn(activity, onDone)
            }
            .setNegativeButton("Cancel") { _, _ -> onCancel() }
            .setOnCancelListener { onCancel() }
            .show()
    }

    private fun turnOn(activity: Activity, onDone: () -> Unit) {
        Settings.setReadQueueUpdates(activity, true)
        onDone()
        activity.window.decorView.postDelayed({
            if (DevToolsReader.status == DevToolsReader.Status.NOT_AVAILABLE) {
                Toast.makeText(activity, "The inspector isn't available on this phone", Toast.LENGTH_LONG).show()
            }
            SessionHolder.tiles.forEach { it.refreshStatus() }
        }, 5000)
    }

    fun turnOff(activity: Activity) {
        Settings.setReadQueueUpdates(activity, false)
        SessionHolder.tiles.forEach { it.refreshStatus() }
        Toast.makeText(activity, "Inspector off", Toast.LENGTH_SHORT).show()
    }
}
