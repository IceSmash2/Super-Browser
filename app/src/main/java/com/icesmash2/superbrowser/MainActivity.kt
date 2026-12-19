package com.icesmash2.superbrowser

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ImageButton
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature

class MainActivity : Activity(), Tile.Listener, TabSwitcher.Listener {

    private lateinit var store: SessionStore
    private lateinit var container: TileContainer
    private lateinit var gridScroll: ScrollView
    private lateinit var setupColumn: LinearLayout
    private lateinit var copyQidsButton: TextView
    private lateinit var copyLinksButton: TextView
    private lateinit var setupPanel: ScrollView
    private lateinit var sessionBar: LinearLayout
    private lateinit var tabStrip: HorizontalScrollView
    private lateinit var tabRow: LinearLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var tabBarTitle: TextView
    private lateinit var tabBarColor: View
    private lateinit var tabCountButton: TextView
    private lateinit var switcher: TabSwitcher
    private lateinit var bodyFrame: FrameLayout
    private lateinit var urlField: EditText
    private lateinit var countField: EditText
    private lateinit var chromeBox: CheckBox
    private lateinit var restoreButton: Button
    private lateinit var viewToggle: TextView
    private lateinit var profileWarning: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val saveLoop = Runnable { saveSession() }

    private val multiProfile: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = SessionStore(this)
        SessionHolder.screen = this
        Alerts.createChannels(this)
        if (Settings.readQueueUpdates(this)) DevToolsReader.start()
        buildUi()

        if (SessionHolder.isOpen) {
            // The screen was rebuilt while tiles were still running: reattach them as they are.
            SessionHolder.wrapper?.baseContext = this
            container.mode = SessionHolder.mode
            container.selected = SessionHolder.selected
            container.setTiles(SessionHolder.tiles)
            showSession()
        } else {
            removeOldProfiles()
            showSetup()
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            val url = shared?.let { extractUrl(it) }
            if (url != null && !SessionHolder.isOpen) urlField.setText(url)
        }
        val number = intent.getIntExtra(Alerts.EXTRA_TILE, -1)
        val position = SessionHolder.tiles.indexOfFirst { it.index == number }
        if (number >= 0 && position >= 0) {
            hideSwitcher()
            focusTile(position)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (SessionHolder.screen === this) SessionHolder.screen = null
        if (SessionHolder.isOpen) {
            // Keep tiles alive for the next screen; detach them from this one.
            SessionHolder.wrapper?.baseContext = applicationContext
            SessionHolder.tiles.forEach { (it.parent as? ViewGroup)?.removeView(it) }
        }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        container.requestLayout()
    }

    @Deprecated("Back is handled here so tiles are never closed by accident")
    override fun onBackPressed() {
        when {
            switcher.visibility == View.VISIBLE -> hideSwitcher()
            SessionHolder.isOpen && container.mode == TileContainer.Mode.GRID && container.selected >= 0 -> {
                container.selected = -1
                SessionHolder.selected = -1
                refreshTabs()
            }
            SessionHolder.isOpen && container.mode == TileContainer.Mode.TABS -> {
                setMode(TileContainer.Mode.GRID)
            }
            SessionHolder.isOpen -> {
                // Leave the app without closing the tiles.
                moveTaskToBack(true)
            }
            else -> {
                @Suppress("DEPRECATION")
                super.onBackPressed()
            }
        }
    }

    // ---------------------------------------------------------------- UI

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0D47A1"))
        }
        // Android 15 draws apps edge to edge; keep the bars and tiles clear of the
        // status bar, camera cutout, navigation bar and keyboard.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        setupPanel = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.parseColor("#ECEFF1"))
        }
        setupPanel.addView(buildSetupContent())

        sessionBar = buildSessionBar()

        tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(3), dp(4), dp(3))
        }
        tabStrip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(Color.parseColor("#263238"))
            addView(tabRow)
        }

        tabBar = buildTabBar()

        container = TileContainer(this)
        // Scrolls only when there are more tiles than fit; a full-screen tile or
        // tabs view always fits, so pages scroll normally there.
        gridScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            setBackgroundColor(Color.parseColor("#ECEFF1"))
            addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ -> fitToWidth(r - l) }

        root.addView(setupPanel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(sessionBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(tabStrip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(tabBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)))
        switcher = TabSwitcher(this, this).apply { visibility = View.GONE }
        val body = FrameLayout(this).apply {
            addView(gridScroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(switcher, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        bodyFrame = body
        root.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun buildSetupContent(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        setupColumn = col

        val titleRow = FrameLayout(this)
        titleRow.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        titleRow.addView(gearButton(onDark = false), FrameLayout.LayoutParams(dp(44), dp(40), Gravity.END or Gravity.CENTER_VERTICAL))
        col.addView(titleRow)
        col.addView(TextView(this).apply {
            text = "Each tile is its own separate browser session. Tiles never reload unless you ask."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Color.parseColor("#455A64"))
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(18))
        })

        col.addView(caption("Address"))
        val urlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        urlField = EditText(this).apply {
            hint = "https://"
            setText(store.lastUrl)
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine(true)
            background = rounded(Color.WHITE, Color.parseColor("#B0BEC5"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        urlRow.addView(urlField, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        urlRow.addView(smallButton("Paste") { pasteUrl() }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) })
        col.addView(urlRow)

        col.addView(caption("Number of tiles"))
        val countRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        countField = EditText(this).apply {
            setText(store.lastCount.toString())
            inputType = InputType.TYPE_CLASS_NUMBER
            gravity = Gravity.CENTER
            setSingleLine(true)
            background = rounded(Color.WHITE, Color.parseColor("#B0BEC5"))
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        countRow.addView(smallButton("\u2212") { stepCount(-1) })
        countRow.addView(countField, LinearLayout.LayoutParams(dp(90), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(8); marginEnd = dp(8)
        })
        countRow.addView(smallButton("+") { stepCount(1) })
        col.addView(countRow)

        chromeBox = CheckBox(this).apply {
            text = "Show sites a regular Chrome browser"
            isChecked = store.chromeIdentity
            setTextColor(Color.parseColor("#263238"))
            setPadding(dp(4), dp(14), 0, dp(4))
            setOnCheckedChangeListener { _, checked -> store.chromeIdentity = checked }
        }
        col.addView(chromeBox)


        col.addView(bigButton("Open tiles", Color.parseColor("#1565C0")) { openNewSession() }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(18) })

        restoreButton = bigButton("Reopen last tiles", Color.parseColor("#2E7D32")) { restoreSession() }
        col.addView(restoreButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(10) })

        profileWarning = TextView(this).apply {
            text = "Your Android System WebView is too old for separate sessions, so only 1 tile can open. " +
                "Update \"Android System WebView\" in the Play Store, then reopen this app."
            setTextColor(Color.parseColor("#C62828"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(16), 0, 0)
            visibility = View.GONE
        }
        col.addView(profileWarning)

        col.addView(TextView(this).apply {
            text = "Tips: tap a tile's number or \u2922 for full screen, Back to return. " +
                "QID copies the queue ID, Link copies a Costco resume link. " +
                "Reload is only in each tile's \u22EE menu."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#607D8B"))
            setPadding(0, dp(20), 0, 0)
        })
        return col
    }

    private fun buildSessionBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#0D47A1"))
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        viewToggle = barButton("Show tabs") {
            setMode(if (container.mode == TileContainer.Mode.GRID) TileContainer.Mode.TABS else TileContainer.Mode.GRID)
        }
        bar.addView(viewToggle)
        copyQidsButton = barButton("Copy QIDs") { copyAllQids() }
        copyLinksButton = barButton("Copy links") { copyAllLinks() }
        bar.addView(copyQidsButton)
        bar.addView(copyLinksButton)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(gearButton(onDark = true), LinearLayout.LayoutParams(dp(40), dp(34)).apply { marginEnd = dp(6) })
        bar.addView(barButton("\u22EE") { v -> showSessionMenu(v) })
        return bar
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun gearButton(onDark: Boolean) = ImageView(this).apply {
        setImageResource(R.drawable.ic_settings)
        if (!onDark) setColorFilter(Color.parseColor("#0D47A1"))
        contentDescription = "Settings"
        setPadding(dp(8), dp(6), dp(8), dp(6))
        if (onDark) {
            background = GradientDrawable().apply {
                cornerRadius = dp(6).toFloat()
                setColor(Color.parseColor("#1976D2"))
            }
        }
        setOnClickListener { openSettings() }
    }

    private fun caption(text: String) = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(Color.parseColor("#37474F"))
        setPadding(0, dp(12), 0, dp(6))
    }

    private fun rounded(fill: Int, stroke: Int) = GradientDrawable().apply {
        cornerRadius = dp(8).toFloat()
        setColor(fill)
        setStroke(dp(1), stroke)
    }

    private fun smallButton(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        minWidth = dp(48)
        setOnClickListener { onClick() }
    }

    private fun bigButton(text: String, color: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(color)
        }
        setOnClickListener { onClick() }
    }

    private fun barButton(text: String, onClick: (View) -> Unit) = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(Color.parseColor("#1976D2"))
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
        setOnClickListener { onClick(it) }
    }

    private fun showSetup() {
        setupPanel.visibility = View.VISIBLE
        sessionBar.visibility = View.GONE
        tabStrip.visibility = View.GONE
        tabBar.visibility = View.GONE
        bodyFrame.visibility = View.GONE
        switcher.hide()
        restoreButton.visibility = if (store.savedTiles().any { it.second.isNotEmpty() }) View.VISIBLE else View.GONE
        profileWarning.visibility = if (multiProfile) View.GONE else View.VISIBLE
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun showSession() {
        setupPanel.visibility = View.GONE
        sessionBar.visibility = View.VISIBLE
        bodyFrame.visibility = View.VISIBLE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        viewToggle.text = if (container.mode == TileContainer.Mode.GRID) "Show tabs" else "Show grid"
        refreshTabs()
        KeepAliveService.start(this, SessionHolder.tiles.size)
        SessionHolder.startReading()
    }

    private fun refreshTabs() {
        val open = SessionHolder.isOpen
        val tabsMode = open && container.mode == TileContainer.Mode.TABS
        tabBar.visibility = if (tabsMode) View.VISIBLE else View.GONE
        if (tabsMode) refreshTabBar()

        // Grid view with one tile full screen: numbered chips to jump between tiles.
        val showChips = open && !tabsMode && container.selected >= 0
        tabStrip.visibility = if (showChips) View.VISIBLE else View.GONE
        if (!showChips) return
        tabRow.removeAllViews()
        tabRow.addView(tabChip("All tiles", Color.parseColor("#546E7A"), false) {
            container.selected = -1
            SessionHolder.selected = -1
            refreshTabs()
        })
        SessionHolder.tiles.forEachIndexed { pos, tile ->
            tabRow.addView(tabChip("${tile.index + 1}", tile.statusColor(), pos == container.selected) {
                focusTile(pos)
            })
        }
    }

    private fun currentTabPosition(): Int =
        container.selected.coerceIn(0, (SessionHolder.tiles.size - 1).coerceAtLeast(0))

    private fun refreshTabBar() {
        val tiles = SessionHolder.tiles
        if (tiles.isEmpty()) return
        val tile = tiles[currentTabPosition()]
        tabBarTitle.text = tile.tabTitle()
        (tabBarColor.background as? GradientDrawable)?.setColor(tile.statusColor())
        tabCountButton.text = if (tiles.size > 99) "99+" else tiles.size.toString()
    }

    /**
     * Chrome-style tab bar: the current tab's title and queue colour, a tab
     * count button that opens the tab overview, and New tab. Swipe left or
     * right on the bar to move between tabs.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun buildTabBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#263238"))
            setPadding(dp(8), 0, dp(6), 0)
        }
        tabBarColor = View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(3).toFloat()
                setColor(Tile.COLOR_IDLE)
            }
        }
        bar.addView(tabBarColor, LinearLayout.LayoutParams(dp(6), dp(26)).apply { marginEnd = dp(8) })
        tabBarTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
        }
        bar.addView(tabBarTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        tabCountButton = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            contentDescription = "Show all tabs"
            background = GradientDrawable().apply {
                cornerRadius = dp(5).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.WHITE)
            }
            setOnClickListener { showSwitcher() }
        }
        bar.addView(tabCountButton, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
            marginStart = dp(8); marginEnd = dp(10)
        })
        bar.addView(TextView(this).apply {
            text = "+"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            gravity = Gravity.CENTER
            contentDescription = "New tab"
            setOnClickListener { askNewTab() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))

        val swipe = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val tiles = SessionHolder.tiles
                if (tiles.isNotEmpty()) tiles[currentTabPosition()].toggleAddressBar()
                return true
            }

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                val dx = e2.x - (e1?.x ?: e2.x)
                if (kotlin.math.abs(dx) < dp(40) || kotlin.math.abs(velocityX) < kotlin.math.abs(velocityY)) return false
                switchTabBy(if (dx < 0) 1 else -1)
                return true
            }
        })
        val swipeTouch = View.OnTouchListener { _, ev -> swipe.onTouchEvent(ev) }
        tabBarTitle.setOnTouchListener(swipeTouch)
        tabBarColor.setOnTouchListener(swipeTouch)
        return bar
    }

    /** Moves to the next (+1) or previous (-1) tab without reloading anything. */
    private fun switchTabBy(step: Int) {
        val n = SessionHolder.tiles.size
        if (n < 2) return
        val next = (currentTabPosition() + step + n) % n
        focusTile(next)
    }

    private fun showSwitcher() {
        if (!SessionHolder.isOpen) return
        val selected = SessionHolder.tiles.getOrNull(
            if (container.mode == TileContainer.Mode.TABS) currentTabPosition() else container.selected
        )
        switcher.show(SessionHolder.tiles, selected, bodyFrame.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
    }

    private fun hideSwitcher() {
        if (switcher.visibility == View.VISIBLE) switcher.hide()
    }

    // ---------------------------------------------------------------- TabSwitcher.Listener

    override fun onSwitcherSelect(tile: Tile) {
        hideSwitcher()
        val pos = SessionHolder.tiles.indexOf(tile)
        if (pos >= 0) focusTile(pos)
    }

    override fun onSwitcherClose(tile: Tile) {
        askCloseTile(tile) { if (SessionHolder.isOpen) showSwitcher() else hideSwitcher() }
    }

    override fun onSwitcherNewTab() {
        askNewTab()
    }

    override fun onSwitcherDismiss() {
        hideSwitcher()
    }

    /** Asks for an address, then opens it in a new tab with its own fresh session. */
    private fun askNewTab() {
        if (SessionHolder.tiles.size >= MAX_TILES) {
            toast("You already have $MAX_TILES tabs open")
            return
        }
        if (!multiProfile && SessionHolder.tiles.isNotEmpty()) {
            toast("This phone's WebView can't keep separate sessions, so only 1 tab can open")
            return
        }
        val field = EditText(this).apply {
            setText(store.lastUrl)
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setSelectAllOnFocus(true)
        }
        val frame = LinearLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this)
            .setTitle("New tab")
            .setMessage("The new tab gets its own separate session.")
            .setView(frame)
            .setPositiveButton("Open") { _, _ ->
                var url = field.text.toString().trim()
                if (url.isEmpty()) return@setPositiveButton
                if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "https://$url"
                openNewTab(url)
            }
            .setNegativeButton("Cancel", null)
            .show()
        field.requestFocus()
    }

    private fun openNewTab(url: String) {
        val wrapper = SessionHolder.wrapper ?: return
        val number = (SessionHolder.tiles.maxOfOrNull { it.index } ?: -1) + 1
        val profile = if (multiProfile) SessionStore.profileName(store.generation, number) else null
        val tile = Tile(wrapper, number, profile, store.chromeIdentity, SessionHolder.relay)
        SessionHolder.tiles.add(tile)
        container.addTile(tile)
        tile.load(url)
        hideSwitcher()
        if (container.mode == TileContainer.Mode.TABS) focusTile(SessionHolder.tiles.size - 1) else refreshTabs()
        KeepAliveService.start(this, SessionHolder.tiles.size)
        saveSession()
    }

    /** Closes one tab or tile after the person confirms; the others keep running. */
    private fun askCloseTile(tile: Tile, after: () -> Unit = {}) {
        val inLine = tile.stage == Tile.Stage.IN_LINE
        AlertDialog.Builder(this)
            .setTitle("Close tab ${tile.index + 1}?")
            .setMessage(
                if (inLine) "This tab is in line. Closing it loses its place in line and clears its session."
                else "This closes the tab and clears its session."
            )
            .setPositiveButton("Close") { _, _ ->
                closeTile(tile)
                after()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun closeTile(tile: Tile) {
        val pos = SessionHolder.tiles.indexOf(tile)
        if (pos < 0) return
        if (SessionHolder.tiles.size == 1) {
            closeAll(clearData = true)
            return
        }
        container.removeTile(tile)
        tile.clearSessionData()
        tile.destroy()
        SessionHolder.tiles.removeAt(pos)
        val sel = container.selected
        val newSel = when {
            container.mode == TileContainer.Mode.TABS ->
                (if (sel > pos) sel - 1 else sel).coerceIn(0, SessionHolder.tiles.size - 1)
            sel == pos -> -1
            sel > pos -> sel - 1
            else -> sel
        }
        container.selected = newSel
        SessionHolder.selected = newSel
        refreshTabs()
        KeepAliveService.start(this, SessionHolder.tiles.size)
        saveSession()
    }

    private fun tabChip(text: String, color: Int, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        minWidth = dp(40)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(color)
            if (selected) setStroke(dp(3), Color.WHITE)
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(6) }
        setOnClickListener { onClick() }
    }

    private fun setMode(mode: TileContainer.Mode) {
        hideSwitcher()
        container.mode = mode
        SessionHolder.mode = mode
        if (mode == TileContainer.Mode.TABS && container.selected < 0) {
            container.selected = 0
            SessionHolder.selected = 0
        } else if (mode == TileContainer.Mode.GRID) {
            // Back to the grid shows every tile, not the tab that was on top.
            container.selected = -1
            SessionHolder.selected = -1
        }
        viewToggle.text = if (mode == TileContainer.Mode.GRID) "Show tabs" else "Show grid"
        refreshTabs()
    }

    private fun focusTile(index: Int) {
        container.selected = index
        SessionHolder.selected = index
        refreshTabs()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    // ---------------------------------------------------------------- Setup actions

    private fun pasteUrl() {
        val cm = getSystemService(ClipboardManager::class.java)
        val text = cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        val url = text?.let { extractUrl(it) }
        if (url != null) urlField.setText(url) else toast("No web address on the clipboard")
    }

    private fun extractUrl(text: String): String? {
        val m = Regex("https?://\\S+").find(text) ?: return null
        return m.value.trimEnd('.', ',', ')', '"', '\'')
    }

    private fun stepCount(delta: Int) {
        val n = (countField.text.toString().toIntOrNull() ?: 1) + delta
        countField.setText(n.coerceIn(1, MAX_TILES).toString())
    }

    private fun normalizedUrl(): String? {
        var url = urlField.text.toString().trim()
        if (url.isEmpty()) return null
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "https://$url"
        return url
    }

    private fun openNewSession() {
        val url = normalizedUrl()
        if (url == null) {
            toast("Enter a web address first")
            return
        }
        var count = (countField.text.toString().toIntOrNull() ?: 1).coerceIn(1, MAX_TILES)
        if (!multiProfile && count > 1) {
            count = 1
            toast("Only 1 tile: this phone's WebView can't keep separate sessions")
        }
        store.lastUrl = url
        store.lastCount = count
        store.generation = store.generation + 1
        askNotificationPermission()
        startTiles(List(count) { url }, store.generation)
    }

    private fun restoreSession() {
        val saved = store.savedTiles()
        if (saved.none { it.second.isNotEmpty() }) {
            toast("Nothing to reopen")
            return
        }
        val fallback = normalizedUrl() ?: store.lastUrl
        askNotificationPermission()
        startTiles(saved.map { (number, url) -> number to url.ifEmpty { fallback } }, store.generation)
    }

    private fun startTiles(urls: List<String>, generation: Int) {
        startTiles(urls.mapIndexed { i, url -> i to url }, generation)
    }

    /** Opens tiles as (tile number, address) pairs; the number picks the tile's session. */
    @JvmName("startNumberedTiles")
    private fun startTiles(numbered: List<Pair<Int, String>>, generation: Int) {
        val wrapper = MutableContextWrapper(this)
        SessionHolder.wrapper = wrapper
        SessionHolder.mode = TileContainer.Mode.GRID
        SessionHolder.selected = -1
        val chrome = store.chromeIdentity
        val tiles = numbered.map { (number, _) ->
            val profile = if (multiProfile) SessionStore.profileName(generation, number) else null
            Tile(wrapper, number, profile, chrome, SessionHolder.relay)
        }
        SessionHolder.tiles.clear()
        SessionHolder.tiles.addAll(tiles)
        container.mode = TileContainer.Mode.GRID
        container.selected = -1
        container.setTiles(tiles)
        tiles.forEachIndexed { i, t -> t.load(numbered[i].second) }
        saveSession()
        showSession()
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    /** Deletes saved sessions from older tile sets so each new set starts clean. */
    private fun removeOldProfiles() {
        if (!multiProfile) return
        try {
            val keep = SessionStore.profilePrefix(store.generation)
            val ps = ProfileStore.getInstance()
            for (name in ps.allProfileNames) {
                if (name.startsWith("g") && name.contains("_t") && !name.startsWith(keep)) {
                    try {
                        ps.deleteProfile(name)
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------------- Session actions

    private fun showSessionMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.add(0, 8, 0, "Tab overview")
        menu.menu.add(
            0, 9, 0,
            if (Settings.readQueueUpdates(this)) "Inspector (experimental): turn off"
            else "Inspector (experimental): turn on\u2026"
        )
        menu.menu.add(0, 4, 0, "Copy all queue IDs")
        menu.menu.add(0, 5, 0, "Copy all Costco links")
        menu.menu.add(0, 1, 0, "New set of tiles\u2026")
        menu.menu.add(0, 2, 1, "Close all tiles and clear sessions\u2026")
        menu.menu.add(0, 3, 2, "Leave app (tiles keep running)")
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> confirm("Start a new set of tiles?", "This closes the open tiles and their places in line.") {
                    closeAll(clearData = true)
                }
                2 -> confirm("Close all tiles?", "This closes every tile and clears their sessions.") {
                    closeAll(clearData = true)
                }
                3 -> moveTaskToBack(true)
                4 -> copyAllQids()
                5 -> copyAllLinks()
                8 -> showSwitcher()
                9 -> if (Settings.readQueueUpdates(this)) Inspector.turnOff(this) else Inspector.confirmTurnOn(this)
            }
            true
        }
        menu.show()
    }

    private var lastFitWidth = -1

    /**
     * Adjusts the bars to the window width: narrow phones get the copy-all
     * actions in the menu, and wide screens (tablets, unfolded foldables) keep
     * the setup form a comfortable width in the middle.
     */
    private fun fitToWidth(widthPx: Int) {
        if (widthPx <= 0 || widthPx == lastFitWidth) return
        lastFitWidth = widthPx
        val widthDp = widthPx / resources.displayMetrics.density
        val showCopy = if (widthDp >= 400) View.VISIBLE else View.GONE
        handler.post {
            copyQidsButton.visibility = showCopy
            copyLinksButton.visibility = showCopy
            val maxForm = dp(560)
            val side = if (widthPx > maxForm + dp(40)) (widthPx - maxForm) / 2 else dp(20)
            setupColumn.setPadding(side, dp(24), side, dp(24))
        }
    }

    private fun closeAll(clearData: Boolean) {
        SessionHolder.stopReading()
        handler.removeCallbacks(saveLoop)
        val tiles = SessionHolder.tiles.toList()
        if (clearData) tiles.forEach { it.clearSessionData() }
        container.setTiles(emptyList())
        tiles.forEach { it.destroy() }
        SessionHolder.clear()
        switcher.hide()
        store.clearTiles()
        store.generation = store.generation + 1
        KeepAliveService.stop(this)
        showSetup()
    }

    private fun confirm(title: String, message: String, onYes: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Yes") { _, _ -> onYes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyAllQids() {
        val lines = SessionHolder.tiles.mapNotNull { it.queueId }
        if (lines.isEmpty()) {
            toast("No queue IDs yet")
            return
        }
        copy("Queue IDs", lines.joinToString("\n"))
        toast("Copied ${lines.size} queue ID" + if (lines.size == 1) "" else "s")
    }

    private fun copyAllLinks() {
        val lines = SessionHolder.tiles.mapNotNull { CostcoLink.build(it.costcoQueueAddress, it.queueId) }
        if (lines.isEmpty()) {
            toast("No Costco links yet")
            return
        }
        copy("Costco links", lines.joinToString("\n"))
        toast("Copied ${lines.size} link" + if (lines.size == 1) "" else "s")
    }

    private fun copy(label: String, text: String) {
        val cm = getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun saveSession() {
        if (!SessionHolder.isOpen) return
        store.saveTiles(SessionHolder.tiles.map { it.index to it.currentUrl })
    }

    // ---------------------------------------------------------------- Tile.Listener

    override fun onTileFullScreen(tile: Tile) {
        val pos = SessionHolder.tiles.indexOf(tile)
        if (pos < 0) return
        if (container.mode == TileContainer.Mode.GRID && container.selected == pos) {
            container.selected = -1
            SessionHolder.selected = -1
            refreshTabs()
        } else {
            focusTile(pos)
        }
    }

    /**
     * Each tile's menu, laid out like Chrome's: a row of Share, Copy and Edit
     * icons for the tile's address at the top, then the other actions.
     */
    override fun onTileMenu(tile: Tile, anchor: View) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#212121"))
            }
            setPadding(0, dp(4), 0, dp(6))
        }
        val popup = PopupWindow(panel, dp(250), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            elevation = dp(8).toFloat()
            isOutsideTouchable = true
        }

        val iconRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        fun icon(res: Int, label: String, action: Tile.AddressAction) {
            iconRow.addView(ImageButton(this).apply {
                setImageResource(res)
                contentDescription = label
                background = null
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener {
                    popup.dismiss()
                    onTileAddressAction(tile, action)
                }
            }, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
        icon(R.drawable.ic_share, "Share address", Tile.AddressAction.SHARE)
        icon(R.drawable.ic_copy, "Copy address", Tile.AddressAction.COPY)
        icon(R.drawable.ic_edit, "Edit address", Tile.AddressAction.EDIT)
        panel.addView(iconRow)
        panel.addView(View(this).apply { setBackgroundColor(Color.parseColor("#424242")) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))

        fun item(label: String, action: () -> Unit) {
            panel.addView(TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#ECEFF1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(18), dp(12), dp(18), dp(12))
                setOnClickListener {
                    popup.dismiss()
                    action()
                }
            })
        }
        item("Full screen") { SessionHolder.tiles.indexOf(tile).takeIf { it >= 0 }?.let { focusTile(it) } }
        item("Copy queue ID") { onTileCopyQid(tile) }
        if (tile.costcoQueueAddress != null) item("Copy Costco link") { onTileCopyLink(tile) }
        item("Reload this tile\u2026") {
            confirm("Reload tile ${tile.index + 1}?", "Reloading can lose this tile's place in line.") {
                tile.reloadByUser()
            }
        }
        item("Close this tile\u2026") { askCloseTile(tile) }
        if (Settings.readQueueUpdates(this)) {
            val on = DevToolsReader.isOnForTile(tile.index)
            item(if (on) "Inspector for this tile: turn off" else "Inspector for this tile: turn on") {
                DevToolsReader.setTileEnabled(tile.index, !on)
                tile.refreshStatus()
            }
        }
        popup.showAsDropDown(anchor, 0, 0, Gravity.END)
    }

    override fun onTileAddressAction(tile: Tile, action: Tile.AddressAction) {
        val url = tile.currentUrl
        when (action) {
            Tile.AddressAction.SHARE -> {
                if (url.isNullOrEmpty()) return toast("No address yet")
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                }
                startActivity(Intent.createChooser(send, "Share tile ${tile.index + 1} address"))
            }
            Tile.AddressAction.COPY -> {
                if (url.isNullOrEmpty()) return toast("No address yet")
                copy("Page address", url)
                toast("Copied tile ${tile.index + 1} address")
            }
            Tile.AddressAction.EDIT -> editAddress(tile)
        }
    }

    /** Lets the person type a new address for one tile; it loads only when they tap Open. */
    private fun editAddress(tile: Tile) {
        val field = EditText(this).apply {
            setText(tile.currentUrl ?: "")
            inputType = InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setSelectAllOnFocus(true)
        }
        val frame = LinearLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this)
            .setTitle("Tile ${tile.index + 1} address")
            .setMessage("Opening a new address leaves this tile's current page.")
            .setView(frame)
            .setPositiveButton("Open") { _, _ ->
                var url = field.text.toString().trim()
                if (url.isNotEmpty()) {
                    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) url = "https://$url"
                    tile.loadByUser(url)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
        field.requestFocus()
    }

    override fun onTileCopyQid(tile: Tile) {
        val qid = tile.queueId
        if (qid == null) {
            tile.readPage()
            toast("No queue ID on tile ${tile.index + 1} yet")
            return
        }
        copy("Queue ID", qid)
        toast("Copied queue ID from tile ${tile.index + 1}")
    }

    override fun onTileCopyLink(tile: Tile) {
        val link = CostcoLink.build(tile.costcoQueueAddress, tile.queueId)
        if (link == null) {
            toast("No queue ID on tile ${tile.index + 1} yet")
            return
        }
        copy("Costco link", link)
        toast("Copied Costco link from tile ${tile.index + 1}")
    }

    override fun onTileChanged(tile: Tile) {
        if (tabStrip.visibility == View.VISIBLE || tabBar.visibility == View.VISIBLE) refreshTabs()
        handler.removeCallbacks(saveLoop)
        handler.postDelayed(saveLoop, 1500)
    }

    override fun onTileEtaAlert(tile: Tile, underMinutes: Int) {
        val n = tile.index + 1
        if (underMinutes <= 10) {
            Alerts.notifyTile(this, Alerts.CHANNEL_TEN, tile.index,
                "Tile $n: 10 minutes or less", "Open Super! Browser now, you're near the front.")
            Alerts.vibrate(this, strong = false)
        } else if (underMinutes <= 30) {
            Alerts.notifyTile(this, Alerts.CHANNEL_CLOSE, tile.index,
                "Tile $n: under 30 minutes", "Open Super! Browser to get ready.")
            Alerts.vibrate(this, strong = false)
        } else {
            Alerts.notifyTile(this, Alerts.CHANNEL_PROGRESS, tile.index,
                "Tile $n: under an hour", "Its estimated wait just dropped under an hour.")
        }
        refreshTabs()
    }

    override fun onTileThrough(tile: Tile) {
        val n = tile.index + 1
        Alerts.notifyTile(this, Alerts.CHANNEL_THROUGH, tile.index,
            "Tile $n is through the line!", "Open Super! Browser now.")
        Alerts.vibrate(this, strong = true)
        Alerts.playThroughSound(this)
        val alreadyThrough = SessionHolder.tiles.any { it !== tile && it.stage == Tile.Stage.THROUGH }
        val pos = SessionHolder.tiles.indexOf(tile)
        if (pos >= 0 && (!alreadyThrough || container.selected < 0)) {
            hideSwitcher()
            focusTile(pos)
        }
        refreshTabs()
    }

    companion object {
        private const val MAX_TILES = 40
    }
}
