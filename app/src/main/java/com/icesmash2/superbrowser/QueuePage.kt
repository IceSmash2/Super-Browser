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
        val position: Int?,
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
        return Snapshot(qid, eta, looksLikeQueue, findPosition(text))
    }

    fun findQueueId(text: String): String? {
        val idx = text.lastIndexOf("Queue ID", ignoreCase = true)
        if (idx < 0) return null
        val after = text.substring(idx + "Queue ID".length).take(160).replace(whitespace, "")
        return uuidRegex.find(after)?.value?.lowercase()
    }

    private val positionPatterns = listOf(
        Regex("your number in line\\s*:?\\s*([\\d,.]+)", RegexOption.IGNORE_CASE),
        Regex("(?:number of )?(?:users|people|visitors)(?: in line)? ahead of you\\s*:?\\s*([\\d,.]+)", RegexOption.IGNORE_CASE),
        Regex("([\\d,.]+)\\s+(?:users|people|visitors) (?:are )?ahead of you", RegexOption.IGNORE_CASE),
        Regex("your place in line\\s*:?\\s*([\\d,.]+)", RegexOption.IGNORE_CASE),
    )

    /**
     * Place in line, only when the page itself already shows it as text.
     * Returns null when the page shows no such number.
     */
    fun findPosition(text: String): Int? {
        val flat = text.replace(whitespace, " ")
        for (p in positionPatterns) {
            val raw = p.find(flat)?.groupValues?.get(1) ?: continue
            val digits = raw.filter { it.isDigit() }
            digits.toIntOrNull()?.let { return it }
        }
        return null
    }

    private val logKeyRegex = Regex(
        "[\"']?(usersInLineAheadOfYou|usersAheadOfYou|usersAhead|peopleAhead|aheadOfYou|" +
            "queueNumber|numberInLine|placeInLine|queuePosition|position)[\"']?\\s*[:=]\\s*[\"']?([\\d,]+)",
        RegexOption.IGNORE_CASE
    )

    /**
     * Place in line from a message the page itself wrote to its console, such as
     * a logged status update. Prefers "ahead of you" counts over queue numbers.
     */
    fun findPositionInLog(message: String): Int? {
        findPosition(message)?.let { return it }
        var ahead: Int? = null
        var other: Int? = null
        for (m in logKeyRegex.findAll(message)) {
            val n = m.groupValues[2].filter { it.isDigit() }.toIntOrNull() ?: continue
            if (m.groupValues[1].contains("ahead", ignoreCase = true)) ahead = n else other = n
        }
        return ahead ?: other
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
