package com.icesmash2.superbrowser

import android.content.Context
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.ln

/**
 * Lays tiles out as a grid, or stacks them so one fills the space (tabs view
 * or a tile opened full screen). Tiles are never removed or recreated when the
 * view changes; covered tiles stay attached and keep running underneath.
 */
class TileContainer(context: Context) : ViewGroup(context) {

    enum class Mode { GRID, TABS }

    var mode: Mode = Mode.GRID
        set(value) {
            field = value
            requestLayout()
        }

    /** Tile shown on top in tabs view, or full screen in grid view; -1 for none. */
    var selected: Int = -1
        set(value) {
            field = value
            requestLayout()
        }

    private val tiles = mutableListOf<Tile>()
    private val gap = (3 * resources.displayMetrics.density).toInt()

    init {
        clipChildren = true
    }

    fun setTiles(list: List<Tile>) {
        for (t in tiles) {
            if (t.parent === this) removeView(t)
        }
        tiles.clear()
        tiles.addAll(list)
        for (t in list) {
            (t.parent as? ViewGroup)?.removeView(t)
            addView(t)
        }
        requestLayout()
    }

    fun addTile(tile: Tile) {
        (tile.parent as? ViewGroup)?.removeView(tile)
        tiles.add(tile)
        addView(tile)
        requestLayout()
    }

    /** Removes one tile; the others stay attached and keep running. */
    fun removeTile(tile: Tile) {
        tiles.remove(tile)
        if (tile.parent === this) removeView(tile)
        requestLayout()
    }

    fun isFullView(): Boolean = mode == Mode.TABS || selected >= 0

    private val density = resources.displayMetrics.density
    private val minCellWidth = 110 * density
    private val minCellHeight = 130 * density

    /**
     * Picks the column count from the space actually available, so the grid
     * suits small phones, big phones, tablets, foldables and split screen.
     * Cells aim for a phone-like shape and are never narrower than [minCellWidth].
     */
    private fun columnsFor(n: Int, w: Int, h: Int): Int {
        if (n <= 1 || w <= 0 || h <= 0) return 1
        var best = 1
        var bestScore = Double.MAX_VALUE
        for (cols in 1..n) {
            val rows = ceil(n / cols.toDouble()).toInt()
            val cellW = (w - gap * (cols + 1)).toDouble() / cols
            if (cols > 1 && cellW < minCellWidth) break
            val cellH = ((h - gap * (rows + 1)).toDouble() / rows).coerceAtLeast(minCellHeight.toDouble())
            val aspect = cellW / cellH
            val empty = rows * cols - n
            val score = abs(ln(aspect / TARGET_ASPECT)) + 0.05 * empty
            if (score < bestScore) {
                bestScore = score
                best = cols
            }
        }
        return best
    }

    private var lastCols = 1

    private data class Grid(val cols: Int, val rows: Int, val cellW: Int, val cellH: Int)

    private fun gridFor(n: Int, w: Int, h: Int): Grid {
        val cols = columnsFor(n, w, h)
        val rows = ceil(n / cols.toDouble()).toInt()
        val cellW = ((w - gap * (cols + 1)) / cols).coerceAtLeast(1)
        val fitH = (h - gap * (rows + 1)) / rows
        val cellH = fitH.coerceAtLeast(minCellHeight.toInt())
        return Grid(cols, rows, cellW, cellH)
    }

    /** Visible height of the area that holds the tiles (the scroll view's height). */
    private fun viewportHeight(spec: Int): Int {
        val fromParent = (parent as? android.view.View)?.height ?: 0
        val fromSpec = MeasureSpec.getSize(spec)
        return when {
            fromSpec > 0 -> fromSpec
            fromParent > 0 -> fromParent
            else -> resources.displayMetrics.heightPixels
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = viewportHeight(heightMeasureSpec)
        val n = tiles.size
        if (n == 0) {
            setMeasuredDimension(w, h)
            return
        }
        val g = gridFor(n, w, h)
        lastCols = g.cols
        val top = topIndex()
        val gridHeight = gap + g.rows * (g.cellH + gap)
        // Full view (tabs or one tile full screen) always fits the visible area.
        val height = if (mode == Mode.TABS || top >= 0) h else gridHeight.coerceAtLeast(h)
        setMeasuredDimension(w, height)
        for ((i, t) in tiles.withIndex()) {
            val full = mode == Mode.TABS || i == top
            t.referenceWidth = w
            if (full) {
                t.measure(
                    MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
                )
            } else {
                t.measure(
                    MeasureSpec.makeMeasureSpec(g.cellW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(g.cellH, MeasureSpec.EXACTLY)
                )
            }
        }
    }

    private fun topIndex(): Int = when {
        mode == Mode.TABS -> selected.coerceIn(0, (tiles.size - 1).coerceAtLeast(0))
        else -> selected
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        if (tiles.isEmpty()) return
        val cols = lastCols.coerceAtLeast(1)
        val top = topIndex()
        for ((i, tile) in tiles.withIndex()) {
            val full = mode == Mode.TABS || i == top
            if (full) {
                tile.layout(0, 0, w, tile.measuredHeight)
            } else {
                val col = i % cols
                val row = i / cols
                val x = gap + col * (tile.measuredWidth + gap)
                val y = gap + row * (tile.measuredHeight + gap)
                tile.layout(x, y, x + tile.measuredWidth, y + tile.measuredHeight)
            }
            val onTop = i == top
            tile.translationZ = if (onTop) 10f else 0f
            // Covered tiles keep running; they are only hidden from drawing.
            tile.alpha = if (top >= 0 && !onTop) 0f else 1f
        }
    }

    companion object {
        /** Width-to-height shape the grid cells aim for. */
        private const val TARGET_ASPECT = 0.75
    }
}
