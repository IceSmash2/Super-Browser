package com.icesmash2.superbrowser

import org.json.JSONTokener

/**
 * Reads the visible text of a waiting-room page. The script only reads
 * text that is already on screen; it changes nothing on the page and
 * makes no network requests.
 */
object QueuePage {

    const val READ_TEXT_SCRIPT =
        "(function(){try{var b=document.body;if(!b){return '';}" +
            "var t=b.innerText||'';if(t.length>60000){t=t.slice(t.length-60000);}" +
            "return t;}catch(e){return '';}})()"

    const val ETA_OVER_AN_HOUR = 61

    private val uuidRegex =
        Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private val whitespace = Regex("\\s+")
    private val hoursRegex = Regex("(\\d+)\\s*(hour|hr)")
    private val minutesRegex = Regex("(\\d+)\\s*(minute|min)")

    data class Snapshot(
        val queueId: String?,
        val etaMinutes: Int?,
        val looksLikeQueue: Boolean,
    )

    /** evaluateJavascript hands back a JSON-encoded value; this turns it into plain text. */
    fun decodeJsResult(raw: String?): String {
        if (raw.isNullOrEmpty() || raw == "null") return ""
        return try {
            (JSONTokener(raw).nextValue() as? String).orEmpty()
        } catch (e: Exception) {
            ""
        }
    }

    fun read(text: String): Snapshot {
        val qid = findQueueId(text)
        val eta = findEtaMinutes(text)
        val looksLikeQueue = qid != null || eta != null ||
            text.contains("You are now in line", ignoreCase = true) ||
            text.contains("The event will begin", ignoreCase = true)
        return Snapshot(qid, eta, looksLikeQueue)
    }

    fun findQueueId(text: String): String? {
        val idx = text.lastIndexOf("Queue ID", ignoreCase = true)
        if (idx < 0) return null
        val after = text.substring(idx + "Queue ID".length).take(160).replace(whitespace, "")
        return uuidRegex.find(after)?.value?.lowercase()
    }

    fun findEtaMinutes(text: String): Int? {
        val label = "Estimated time to enter"
        val idx = text.indexOf(label, ignoreCase = true)
        if (idx < 0) return null
        var window = text.substring(idx + label.length).take(120)
            .replace(whitespace, " ").trim().lowercase()
        for (stop in listOf("queue last updated", "queue id", "your number in line")) {
            val s = window.indexOf(stop)
            if (s >= 0) window = window.substring(0, s)
        }
        window = window.removePrefix(":").trim()
        if (window.isEmpty()) return null
        if (window.contains("more than") && (window.contains("hour") || window.contains("hr"))) {
            return ETA_OVER_AN_HOUR
        }
        if (window.contains("less than a minute") || window.contains("less than 1 minute")) return 0
        val hours = hoursRegex.find(window)?.groupValues?.get(1)?.toIntOrNull()
        val minutes = minutesRegex.find(window)?.groupValues?.get(1)?.toIntOrNull()
        if (hours == null && minutes == null) {
            if (window.startsWith("an hour") || window.startsWith("1 hour")) return 60
            return null
        }
        return (hours ?: 0) * 60 + (minutes ?: 0)
    }
}
