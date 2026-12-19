package com.icesmash2.superbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Chrome-style tab overview: a card for every tab with a picture of its page,
 * its queue colour, and a close button, plus New tab. Opening and closing the
 * overview never touches the pages themselves.
 */
@SuppressLint("ViewConstructor")
class TabSwitcher(
    context: Context,
    private val listener: Listener,
) : FrameLayout(context) {

    interface Listener {
        fun onSwitcherSelect(tile: Tile)
        fun onSwitcherClose(tile: Tile)
        fun onSwitcherNewTab()
        fun onSwitcherDismiss()
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private val titleText = TextView(context).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
    }

    private val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(16))
    }

    private val scroll = ScrollView(context).apply {
        isFillViewport = true
        addView(list)
    }

    init {
        setBackgroundColor(Color.parseColor("#1C2326"))
        isClickable = true
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(8), dp(8))
        }
        top.addView(titleText, LinearLayout.LayoutParams(0, dp(40), 1f))
        top.addView(textButton("+ New tab") { listener.onSwitcherNewTab() })
        top.addView(textButton("Done") { listener.onSwitcherDismiss() })

        column.addView(top, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun textButton(text: String, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(Color.parseColor("#1976D2"))
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) }
        setOnClickListener { onClick() }
    }

    /** Rebuilds the cards from the current tabs; [selected] is the tab shown on top. */
    fun show(tiles: List<Tile>, selected: Tile?, widthPx: Int) {
        titleText.text = if (tiles.size == 1) "1 tab" else "${tiles.size} tabs"
        list.removeAllViews()
        val available = (widthPx - dp(16)).coerceAtLeast(dp(160))
        val columns = (available / dp(180)).coerceIn(2, 6)
        val cardW = available / columns - dp(8)
        val cardH = (cardW * 1.45f).toInt()

        var row: LinearLayout? = null
        tiles.forEachIndexed { i, tile ->
            if (i % columns == 0) {
                row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                list.addView(row)
            }
            row?.addView(card(tile, tile === selected, cardW, cardH), LinearLayout.LayoutParams(cardW, cardH).apply {
                setMargins(dp(4), dp(4), dp(4), dp(4))
            })
        }
        visibility = View.VISIBLE
        val selectedRow = tiles.indexOf(selected).takeIf { it >= 0 }?.div(columns) ?: 0
        scroll.post { scroll.scrollTo(0, (selectedRow * (cardH + dp(8)))) }
    }

    fun hide() {
        visibility = View.GONE
        list.removeAllViews()
    }

    private fun card(tile: Tile, selected: Boolean, cardW: Int, cardH: Int): View {
        val color = tile.statusColor()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#263238"))
                setStroke(if (selected) dp(4) else dp(3), color)
            }
            setPadding(dp(4), dp(4), dp(4), dp(4))
            clipToOutline = true
            setOnClickListener { listener.onSwitcherSelect(tile) }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
        }
        header.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply {
            marginStart = dp(6); marginEnd = dp(6)
        })
        header.addView(TextView(context).apply {
            text = tile.tabTitle()
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(ImageButton(context).apply {
            setImageResource(R.drawable.ic_close)
            contentDescription = "Close tab ${tile.index + 1}"
            background = null
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setOnClickListener { listener.onSwitcherClose(tile) }
        }, LinearLayout.LayoutParams(dp(34), dp(34)))
        card.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)))

        val picture = tile.snapshot(cardW)
        val preview = if (picture != null) {
            ImageView(context).apply {
                setImageBitmap(picture)
                scaleType = ImageView.ScaleType.MATRIX
                setBackgroundColor(Color.WHITE)
            }
        } else {
            TextView(context).apply {
                text = tile.currentUrl ?: ""
                setTextColor(Color.parseColor("#455A64"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                setBackgroundColor(Color.WHITE)
            }
        }
        preview.isClickable = false
        card.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return card
    }
}
