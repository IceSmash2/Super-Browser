package com.icesmash2.superbrowser

import android.content.Context
import android.view.ViewGroup
import kotlin.math.ceil
import kotlin.math.sqrt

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

    fun isFullView(): Boolean = mode == Mode.TABS || selected >= 0

    private fun columnsFor(n: Int, w: Int, h: Int): Int {
        if (n <= 1) return 1
        val landscape = w > h
        val base = ceil(sqrt(n.toDouble())).toInt()
        return if (landscape) base.coerceAtLeast(2) else when {
            n <= 2 -> 1
            n <= 4 -> 2
            n <= 9 -> 3
            n <= 16 -> 4
            else -> 5
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
        val n = tiles.size
        if (n == 0) return
        val cols = columnsFor(n, w, h)
        val rows = ceil(n / cols.toDouble()).toInt()
        val cellW = ((w - gap * (cols + 1)) / cols).coerceAtLeast(1)
        val cellH = ((h - gap * (rows + 1)) / rows).coerceAtLeast(1)
        val top = topIndex()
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
                    MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY)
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
        val h = b - t
        val n = tiles.size
        if (n == 0) return
        val cols = columnsFor(n, w, h)
        val top = topIndex()
        for ((i, tile) in tiles.withIndex()) {
            val full = mode == Mode.TABS || i == top
            if (full) {
                tile.layout(0, 0, w, h)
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
}
