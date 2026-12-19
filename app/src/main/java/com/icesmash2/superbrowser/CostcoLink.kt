package com.icesmash2.superbrowser

import android.net.Uri

/**
 * Builds a Costco waiting-room resume link from the tile's own waiting-room
 * address and its queue ID: keeps c, e and t, then adds cid and q.
 */
object CostcoLink {

    private const val HOST = "wr.costco.com"

    fun isCostcoQueueAddress(url: String?): Boolean {
        if (url.isNullOrEmpty()) return false
        val uri = Uri.parse(url)
        if (!uri.host.equals(HOST, ignoreCase = true)) return false
        return !uri.getQueryParameter("e").isNullOrEmpty() && !uri.getQueryParameter("t").isNullOrEmpty()
    }

    fun build(queueAddress: String?, queueId: String?): String? {
        if (queueAddress.isNullOrEmpty() || queueId.isNullOrEmpty()) return null
        if (!isCostcoQueueAddress(queueAddress)) return null
        val uri = Uri.parse(queueAddress)
        val c = uri.getQueryParameter("c").takeUnless { it.isNullOrEmpty() } ?: "costco"
        val e = uri.getQueryParameter("e") ?: return null
        val t = uri.getQueryParameter("t") ?: return null
        return Uri.Builder()
            .scheme("https")
            .authority(HOST)
            .path("/")
            .appendQueryParameter("c", c)
            .appendQueryParameter("e", e)
            .appendQueryParameter("t", t)
            .appendQueryParameter("cid", "en-US")
            .appendQueryParameter("q", queueId)
            .build()
            .toString()
    }
}
