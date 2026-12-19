package com.icesmash2.superbrowser

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Base64
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Experimental place-in-line reader, used only when the person turns it on.
 *
 * It connects to this app's own WebView DevTools, the same inspector Chrome's
 * remote debugging uses, and watches the Network responses the pages already
 * receive. Nothing is added to the pages and no request is sent, changed or
 * delayed. Only the Network domain is used; no script runs in any page.
 *
 * Each response is matched to the tile whose queue ID appears inside it.
 */
object DevToolsReader {

    enum class Status { OFF, CONNECTING, WORKING, NOT_AVAILABLE }

    @Volatile
    var status: Status = Status.OFF
        private set

    private val main = Handler(Looper.getMainLooper())
    private val pool = Executors.newCachedThreadPool()
    private val attached = ConcurrentHashMap<String, LocalSocket>()

    /** Which page belongs to which tile number, learned from matching queue IDs. */
    private val pageTile = ConcurrentHashMap<String, Int>()

    /** Tile numbers the person switched the inspector off for. */
    private val excludedTiles = ConcurrentHashMap.newKeySet<Int>()

    fun isOnForTile(tileNumber: Int): Boolean = tileNumber !in excludedTiles

    /** Turns the inspector off or on for one tile without touching its page. */
    fun setTileEnabled(tileNumber: Int, on: Boolean) {
        if (on) {
            excludedTiles.remove(tileNumber)
        } else {
            excludedTiles.add(tileNumber)
            pageTile.filterValues { it == tileNumber }.keys.forEach { id ->
                attached.remove(id)?.let { closeQuietly(it) }
            }
        }
    }
    private val random = SecureRandom()

    @Volatile
    private var running = false

    private val refresh = object : Runnable {
        override fun run() {
            if (!running) return
            pool.execute { attachNewPages() }
            main.postDelayed(this, REFRESH_MS)
        }
    }

    fun start() {
        if (running) return
        running = true
        status = Status.CONNECTING
        WebView.setWebContentsDebuggingEnabled(true)
        main.post(refresh)
    }

    fun stop() {
        running = false
        pageTile.clear()
        main.removeCallbacks(refresh)
        attached.values.forEach { closeQuietly(it) }
        attached.clear()
        WebView.setWebContentsDebuggingEnabled(false)
        status = Status.OFF
    }

    private val socketName: String get() = "webview_devtools_remote_${Process.myPid()}"

    private fun connect(): LocalSocket {
        val s = LocalSocket()
        s.connect(LocalSocketAddress(socketName, LocalSocketAddress.Namespace.ABSTRACT))
        s.soTimeout = 15_000
        return s
    }

    /** Lists the open pages and starts watching any that aren't watched yet. */
    private fun attachNewPages() {
        val targets = try {
            listTargets()
        } catch (e: Exception) {
            if (status != Status.WORKING) status = Status.NOT_AVAILABLE
            return
        }
        status = Status.WORKING
        val live = mutableSetOf<String>()
        for (i in 0 until targets.length()) {
            val t = targets.optJSONObject(i) ?: continue
            if (t.optString("type") != "page") continue
            val id = t.optString("id")
            if (id.isEmpty()) continue
            live.add(id)
            val tile = pageTile[id]
            if (tile != null && tile in excludedTiles) continue
            if (!attached.containsKey(id)) pool.execute { watchPage(id) }
        }
        attached.keys.filter { it !in live }.forEach { id -> attached.remove(id)?.let { closeQuietly(it) } }
    }

    private fun listTargets(): JSONArray {
        val s = connect()
        try {
            val out = s.outputStream
            out.write("GET /json/list HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush()
            val input = s.inputStream
            val header = StringBuilder()
            while (!header.endsWith("\r\n\r\n")) {
                val b = input.read()
                if (b < 0 || header.length > 8192) break
                header.append(b.toChar())
            }
            val length = Regex("content-length:\\s*(\\d+)", RegexOption.IGNORE_CASE)
                .find(header)?.groupValues?.get(1)?.toIntOrNull()
            val body = if (length != null && length in 0..MAX_MESSAGE) {
                val buf = ByteArray(length)
                readFully(input, buf)
                String(buf, Charsets.UTF_8)
            } else {
                input.readBytes().toString(Charsets.UTF_8)
            }
            val start = body.indexOf('[')
            val end = body.lastIndexOf(']')
            if (start < 0 || end < start) return JSONArray()
            return JSONArray(body.substring(start, end + 1))
        } finally {
            closeQuietly(s)
        }
    }

    private fun watchPage(targetId: String) {
        val s = try {
            connect()
        } catch (e: Exception) {
            return
        }
        if (attached.putIfAbsent(targetId, s) != null) {
            closeQuietly(s)
            return
        }
        try {
            s.soTimeout = 0
            val input = s.inputStream
            val out = s.outputStream
            if (!handshake(input, out, "/devtools/page/$targetId")) return

            val nextId = AtomicInteger(1)
            val jsonResponses = HashSet<String>()
            val bodyRequests = HashMap<Int, String>()
            send(out, JSONObject().put("id", nextId.getAndIncrement()).put("method", "Network.enable")
                .put("params", JSONObject().put("maxResourceBufferSize", 2_000_000).put("maxTotalBufferSize", 8_000_000))
                .toString())

            while (running) {
                val text = readMessage(input, out) ?: break
                val msg = try { JSONObject(text) } catch (e: Exception) { continue }
                when (msg.optString("method")) {
                    "Network.responseReceived" -> {
                        val p = msg.optJSONObject("params") ?: continue
                        val type = p.optString("type")
                        val mime = p.optJSONObject("response")?.optString("mimeType").orEmpty()
                        if ((type == "XHR" || type == "Fetch") && mime.contains("json", ignoreCase = true)) {
                            jsonResponses.add(p.optString("requestId"))
                        }
                    }
                    "Network.loadingFinished" -> {
                        val rid = msg.optJSONObject("params")?.optString("requestId") ?: continue
                        if (jsonResponses.remove(rid)) {
                            val id = nextId.getAndIncrement()
                            bodyRequests[id] = rid
                            send(out, JSONObject().put("id", id).put("method", "Network.getResponseBody")
                                .put("params", JSONObject().put("requestId", rid)).toString())
                        }
                    }
                    "Network.loadingFailed" -> {
                        msg.optJSONObject("params")?.optString("requestId")?.let { jsonResponses.remove(it) }
                    }
                    "" -> {
                        val id = msg.optInt("id", -1)
                        if (bodyRequests.remove(id) != null) {
                            val result = msg.optJSONObject("result") ?: continue
                            var body = result.optString("body")
                            if (result.optBoolean("base64Encoded")) {
                                body = try {
                                    String(Base64.decode(body, Base64.DEFAULT), Charsets.UTF_8)
                                } catch (e: Exception) { "" }
                            }
                            if (body.isNotEmpty() && body.length < 300_000) deliver(targetId, body)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            attached.remove(targetId)
            closeQuietly(s)
        }
    }

    /** Gives a place-in-line number to the tile whose queue ID is in this response. */
    private fun deliver(targetId: String, body: String) {
        val position = QueuePage.findPositionInLog(body) ?: return
        main.post {
            if (!running) return@post
            val lower = body.lowercase()
            val tile = SessionHolder.tiles.firstOrNull { t ->
                val qid = t.queueId
                qid != null && lower.contains(qid)
            } ?: return@post
            pageTile[targetId] = tile.index
            if (tile.index in excludedTiles) {
                attached.remove(targetId)?.let { s -> pool.execute { closeQuietly(s) } }
                return@post
            }
            tile.setWatchedPosition(position)
        }
    }

    // ---- Minimal WebSocket client over the local socket ----

    private fun handshake(input: InputStream, out: OutputStream, path: String): Boolean {
        val keyBytes = ByteArray(16).also { random.nextBytes(it) }
        val key = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val request = "GET $path HTTP/1.1\r\n" +
            "Host: localhost\r\n" +
            "Upgrade: websocket\r\n" +
            "Connection: Upgrade\r\n" +
            "Sec-WebSocket-Key: $key\r\n" +
            "Sec-WebSocket-Version: 13\r\n\r\n"
        out.write(request.toByteArray())
        out.flush()
        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            val b = input.read()
            if (b < 0 || header.length > 8192) return false
            header.append(b.toChar())
        }
        return header.startsWith("HTTP/1.1 101")
    }

    @Synchronized
    private fun send(out: OutputStream, text: String) {
        writeFrame(out, 0x1, text.toByteArray(Charsets.UTF_8))
    }

    private fun writeFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        val frame = ByteArrayOutputStream()
        frame.write(0x80 or opcode)
        val len = payload.size
        when {
            len < 126 -> frame.write(0x80 or len)
            len < 65536 -> {
                frame.write(0x80 or 126)
                frame.write(len shr 8 and 0xFF)
                frame.write(len and 0xFF)
            }
            else -> {
                frame.write(0x80 or 127)
                for (i in 7 downTo 0) frame.write(((len.toLong() shr (8 * i)) and 0xFFL).toInt())
            }
        }
        val mask = ByteArray(4).also { random.nextBytes(it) }
        frame.write(mask)
        for (i in payload.indices) frame.write(payload[i].toInt() xor mask[i % 4].toInt())
        out.write(frame.toByteArray())
        out.flush()
    }

    /** Reads one complete text message, answering pings; null when the connection ends. */
    private fun readMessage(input: InputStream, out: OutputStream): String? {
        val message = ByteArrayOutputStream()
        while (true) {
            val b0 = input.read()
            if (b0 < 0) return null
            val b1 = input.read()
            if (b1 < 0) return null
            val fin = b0 and 0x80 != 0
            val opcode = b0 and 0x0F
            var len = (b1 and 0x7F).toLong()
            if (len == 126L) {
                len = ((readByte(input) shl 8) or readByte(input)).toLong()
            } else if (len == 127L) {
                len = 0
                repeat(8) { len = (len shl 8) or readByte(input).toLong() }
            }
            val masked = b1 and 0x80 != 0
            val mask = if (masked) ByteArray(4).also { readFully(input, it) } else null
            if (len > MAX_MESSAGE) return null
            val payload = ByteArray(len.toInt())
            readFully(input, payload)
            if (mask != null) for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
            when (opcode) {
                0x8 -> return null
                0x9 -> synchronized(this) { writeFrame(out, 0xA, payload) }
                0xA -> {}
                0x0, 0x1, 0x2 -> {
                    message.write(payload)
                    if (message.size() > MAX_MESSAGE) return null
                    if (fin) return message.toString("UTF-8")
                }
            }
        }
    }

    private fun readByte(input: InputStream): Int {
        val b = input.read()
        if (b < 0) throw java.io.EOFException()
        return b
    }

    private fun readFully(input: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = input.read(buf, off, buf.size - off)
            if (n < 0) throw java.io.EOFException()
            off += n
        }
    }

    private fun closeQuietly(s: LocalSocket) {
        try { s.close() } catch (_: Exception) { }
    }

    private const val REFRESH_MS = 10_000L
    private const val MAX_MESSAGE = 16L * 1024 * 1024
}
