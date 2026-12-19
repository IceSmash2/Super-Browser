package com.icesmash2.superbrowser

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** App settings: currently the home-screen icon. */
class SettingsActivity : Activity() {

    private val iconChoices = mutableMapOf<AppIcon, LinearLayout>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D47A1"))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(12), dp(6))
        }
        topBar.addView(TextView(this).apply {
            text = "\u2190"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
            contentDescription = "Back"
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener { finish() }
        })
        topBar.addView(TextView(this).apply {
            text = "Settings"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(typeface, Typeface.BOLD)
        })
        root.addView(topBar)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
        }
        col.addView(TextView(this).apply {
            text = "App icon"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#263238"))
        })
        col.addView(TextView(this).apply {
            text = "Choose the icon Super! Browser shows on your home screen and in your app list."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(Color.parseColor("#546E7A"))
            setPadding(0, dp(4), 0, dp(12))
        })
        col.addView(buildIconPicker())
        col.addView(TextView(this).apply {
            text = "Your phone can take a few seconds to show a new icon. If the icon was on your " +
                "home screen, you may need to add it again from your app list."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#607D8B"))
            setPadding(0, dp(14), 0, 0)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#ECEFF1"))
            addView(col)
        }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val width = r - l
            val maxForm = dp(560)
            val side = if (width > maxForm + dp(40)) (width - maxForm) / 2 else dp(20)
            if (col.paddingLeft != side) col.post { col.setPadding(side, dp(20), side, dp(24)) }
        }
        setContentView(root)
    }

    private fun buildIconPicker(): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        AppIcon.entries.forEachIndexed { i, icon ->
            val choice = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(6), dp(10), dp(6), dp(10))
                isClickable = true
                contentDescription = icon.label
                setOnClickListener { askIconChange(icon) }
            }
            choice.addView(ImageView(this).apply {
                setImageResource(icon.previewRes)
                clipToOutline = true
                background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(Color.BLACK) }
            }, LinearLayout.LayoutParams(dp(64), dp(64)))
            choice.addView(TextView(this).apply {
                text = icon.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.parseColor("#263238"))
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, 0)
            })
            iconChoices[icon] = choice
            row.addView(choice, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i > 0) marginStart = dp(8)
            })
        }
        markIconChoice(AppIcon.current(this))
        return row
    }

    private fun markIconChoice(selected: AppIcon) {
        iconChoices.forEach { (icon, view) ->
            view.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                if (icon == selected) {
                    setColor(Color.parseColor("#E3F2FD"))
                    setStroke(dp(2), Color.parseColor("#1565C0"))
                } else {
                    setColor(Color.WHITE)
                    setStroke(dp(1), Color.parseColor("#CFD8DC"))
                }
            }
        }
    }

    private fun askIconChange(icon: AppIcon) {
        if (icon == AppIcon.current(this)) return
        val message = if (SessionHolder.isOpen) {
            "You have tiles open. On some phones, changing the icon closes the app, and the tiles " +
                "would lose their places in line. It's safest to change the icon when no tiles are open."
        } else {
            "Your phone can take a few seconds to show the new icon."
        }
        AlertDialog.Builder(this)
            .setTitle("Use the ${icon.label} icon?")
            .setMessage(message)
            .setPositiveButton("Change icon") { _, _ ->
                AppIcon.select(this, icon)
                markIconChoice(icon)
                Toast.makeText(this, "App icon changed to ${icon.label}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
