package com.icesmash2.superbrowser

import android.content.MutableContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View

/**
 * Keeps the open tiles alive for as long as the app process lives, even if
 * Android rebuilds the screen. Tiles are created on a MutableContextWrapper
 * that is pointed at whichever screen is showing them, and report events
 * through [relay] to whichever screen is current.
 */
object SessionHolder {
    val tiles = mutableListOf<Tile>()
    var wrapper: MutableContextWrapper? = null
    var mode: TileContainer.Mode = TileContainer.Mode.GRID
    var selected: Int = -1
    var screen: Tile.Listener? = null

    val isOpen: Boolean get() = tiles.isNotEmpty()

    /** How often each page's text is read for the queue ID and wait time. */
    private const val READ_INTERVAL_MS = 15_000L

    private val handler = Handler(Looper.getMainLooper())
    private val readLoop = object : Runnable {
        override fun run() {
            tiles.forEach { it.readPage() }
            if (tiles.isNotEmpty()) handler.postDelayed(this, READ_INTERVAL_MS)
        }
    }

    fun startReading() {
        handler.removeCallbacks(readLoop)
        handler.postDelayed(readLoop, 3000)
    }

    fun stopReading() {
        handler.removeCallbacks(readLoop)
    }

    fun clear() {
        stopReading()
        tiles.clear()
        wrapper = null
        selected = -1
    }

    val relay = object : Tile.Listener {
        override fun onTileFullScreen(tile: Tile) { screen?.onTileFullScreen(tile) }
        override fun onTileMenu(tile: Tile, anchor: View) { screen?.onTileMenu(tile, anchor) }
        override fun onTileCopyQid(tile: Tile) { screen?.onTileCopyQid(tile) }
        override fun onTileCopyLink(tile: Tile) { screen?.onTileCopyLink(tile) }
        override fun onTileChanged(tile: Tile) { screen?.onTileChanged(tile) }
        override fun onTileAddressAction(tile: Tile, action: Tile.AddressAction) {
            screen?.onTileAddressAction(tile, action)
        }

        override fun onTileThrough(tile: Tile) {
            val s = screen
            if (s != null) {
                s.onTileThrough(tile)
            } else {
                val ctx = tile.context.applicationContext
                Alerts.notifyTile(ctx, Alerts.CHANNEL_THROUGH, tile.index,
                    "Tile ${tile.index + 1} is through the line!", "Open Super! Browser now.")
                Alerts.vibrate(ctx, strong = true)
            }
        }

        override fun onTileEtaAlert(tile: Tile, underMinutes: Int) {
            val s = screen
            if (s != null) {
                s.onTileEtaAlert(tile, underMinutes)
            } else {
                val ctx = tile.context.applicationContext
                val channel = when {
                    underMinutes <= 10 -> Alerts.CHANNEL_TEN
                    underMinutes <= 30 -> Alerts.CHANNEL_CLOSE
                    else -> Alerts.CHANNEL_PROGRESS
                }
                val title = when {
                    underMinutes <= 10 -> "10 minutes or less"
                    underMinutes <= 30 -> "under 30 minutes"
                    else -> "under an hour"
                }
                Alerts.notifyTile(ctx, channel, tile.index,
                    "Tile ${tile.index + 1}: $title", "Open Super! Browser.")
            }
        }
    }
}
