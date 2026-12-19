package com.icesmash2.superbrowser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * One tile: a header with its controls and a WebView that keeps its own
 * profile (cookies and storage), so each tile is a separate browser session.
 *
 * The page is laid out at full-screen width and scaled down to fit the tile,
 * so it looks like the real page in miniature. Moving between grid, tabs and
 * full screen only changes size and scale; the page is never reloaded.
 */
@SuppressLint("ViewConstructor")
class Tile(
    context: Context,
    val index: Int,
    val profileName: String?,
    private val useChromeIdentity: Boolean,
    private val listener: Listener,
) : ViewGroup(context) {

    interface Listener {
        fun onTileFullScreen(tile: Tile)
        fun onTileMenu(tile: Tile, anchor: View)
        fun onTileCopyQid(tile: Tile)
        fun onTileCopyLink(tile: Tile)
        fun onTileChanged(tile: Tile)
        fun onTileThrough(tile: Tile)
        fun onTileEtaAlert(tile: Tile, underMinutes: Int)
        fun onTileAddressAction(tile: Tile, action: AddressAction)
    }

    enum class AddressAction { SHARE, COPY, EDIT }

    enum class Stage { LOADING, PAGE, IN_LINE, THROUGH }

    var currentUrl: String? = null
        private set
    var costcoQueueAddress: String? = null
        private set
    var queueId: String? = null
        private set
    var etaMinutes: Int? = null
        private set
    /** Place in line, when the page shows one on screen. */
    var position: Int? = null
        private set
    /** Place in line from a message the page wrote to its own console, if any. */
    var loggedPosition: Int? = null
        private set
    /** Place in line from the experimental DevTools reader, if it is on and found one. */
    var watchedPosition: Int? = null
        private set

    fun setWatchedPosition(n: Int) {
        if (stage == Stage.THROUGH || n == watchedPosition) return
        watchedPosition = n
        refreshHeader()
        listener.onTileChanged(this)
    }
    var stage: Stage = Stage.LOADING
        private set

    private var queueHost: String? = null
    private var alertedHour = false
    private var alertedHalfHour = false
    private var alertedTen = false
    private var startUrl: String? = null

    /** Width the page is laid out at before scaling; 0 means use the tile's own width. */
    var referenceWidth: Int = 0

    private val headerHeight = dp(30)
    private val borderWidth = dp(3)

    private val border = GradientDrawable().apply {
        setColor(Color.TRANSPARENT)
        setStroke(borderWidth, COLOR_IDLE)
    }

    private val header = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(Color.parseColor("#263238"))
        setPadding(dp(4), 0, dp(2), 0)
    }

    private val label = TextView(context).apply {
        text = "#${index + 1}"
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(2), 0, dp(6), 0)
        setOnClickListener { listener.onTileFullScreen(this@Tile) }
    }

    private val status = TextView(context).apply {
        setTextColor(Color.parseColor("#CFD8DC"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        text = "Loading"
        // Tapping the address opens the Share / Copy / Edit row for this tile.
        setOnClickListener { toggleAddressBar() }
    }

    private val qidButton = headerButton("QID") { listener.onTileCopyQid(this) }
    private val linkButton = headerButton("Link") { listener.onTileCopyLink(this) }
    private val fullButton = headerButton("\u2922") { listener.onTileFullScreen(this) }
    private val menuButton = headerButton("\u22EE") { v -> listener.onTileMenu(this, v) }

    private val addressHeight = dp(44)

    private val addressText = TextView(context).apply {
        setTextColor(Color.parseColor("#ECEFF1"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.MIDDLE
        setPadding(dp(12), 0, dp(4), 0)
        gravity = Gravity.CENTER_VERTICAL
    }

    private val addressBar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(Color.parseColor("#212121"))
        }
        elevation = dp(4).toFloat()
        visibility = View.GONE
    }

    var webView: WebView = createWebView()
        private set

    init {
        clipChildren = true
        header.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
        header.addView(status, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(qidButton)
        header.addView(linkButton)
        header.addView(fullButton)
        header.addView(menuButton)
        addressBar.addView(addressText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        addressBar.addView(iconButton(R.drawable.ic_share, "Share address") {
            listener.onTileAddressAction(this, AddressAction.SHARE)
        })
        addressBar.addView(iconButton(R.drawable.ic_copy, "Copy address") {
            listener.onTileAddressAction(this, AddressAction.COPY)
        })
        addressBar.addView(iconButton(R.drawable.ic_edit, "Edit address") {
            listener.onTileAddressAction(this, AddressAction.EDIT)
        })
        addressBar.addView(iconButton(R.drawable.ic_close, "Close") { hideAddressBar() })
        addView(webView)
        addView(addressBar)
        addView(header)
        foreground = border
        setBackgroundColor(Color.WHITE)
        refreshHeader()
    }

    private fun headerButton(text: String, onClick: (View) -> Unit): TextView =
        TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(30)
            setPadding(dp(6), 0, dp(6), 0)
            val bg = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(Color.parseColor("#37474F"))
            }
            background = bg
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(24)
            ).apply { marginStart = dp(3) }
            setOnClickListener { onClick(it) }
        }

    private fun iconButton(icon: Int, description: String, onClick: () -> Unit): ImageButton =
        ImageButton(context).apply {
            setImageResource(icon)
            contentDescription = description
            background = null
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener { onClick() }
        }

    fun toggleAddressBar() {
        if (addressBar.visibility == View.VISIBLE) hideAddressBar() else showAddressBar()
    }

    fun showAddressBar() {
        addressText.text = currentUrl ?: ""
        addressBar.visibility = View.VISIBLE
        requestLayout()
    }

    fun hideAddressBar() {
        addressBar.visibility = View.GONE
        requestLayout()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        val wv = WebView(context)
        // The profile has to be set before anything else is done with the WebView.
        if (profileName != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            WebViewCompat.setProfile(wv, profileName)
        }
        val s = wv.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.loadWithOverviewMode = false
        s.useWideViewPort = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportMultipleWindows(false)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.mediaPlaybackRequiresUserGesture = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.cacheMode = WebSettings.LOAD_DEFAULT
        if (useChromeIdentity) ChromeIdentity.apply(context, s)

        val cookies = cookieManagerFor(wv)
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(wv, true)

        wv.webViewClient = TileWebClient()
        wv.webChromeClient = TileChromeClient()
        wv.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        return wv
    }

    private fun cookieManagerFor(wv: WebView): CookieManager =
        if (profileName != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            WebViewCompat.getProfile(wv).cookieManager
        } else {
            CookieManager.getInstance()
        }

    fun load(url: String) {
        startUrl = url
        currentUrl = url
        rememberCostcoAddress(url)
        webView.loadUrl(url)
    }

    /** Short label for tab cards and the tab bar, such as "Tab 3 · In line · 8 min". */
    fun tabTitle(): String = "Tab ${index + 1} \u00b7 ${statusText()}"

    /**
     * Picture of what the tile's page shows right now, for the tab switcher.
     * Drawing the page into a picture changes nothing on the page.
     */
    fun snapshot(maxWidthPx: Int): Bitmap? {
        val w = webView.width
        val h = webView.height
        if (w <= 0 || h <= 0 || maxWidthPx <= 0) return null
        val scale = (maxWidthPx.toFloat() / w).coerceAtMost(1f)
        val bw = (w * scale).toInt().coerceAtLeast(1)
        val bh = (h * scale).toInt().coerceAtLeast(1)
        return try {
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.RGB_565)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            canvas.scale(scale, scale)
            canvas.translate(-webView.scrollX.toFloat(), -webView.scrollY.toFloat())
            webView.draw(canvas)
            bmp
        } catch (e: Throwable) {
            null
        }
    }

    /** Opens an address the person typed for this tile. */
    fun loadByUser(url: String) {
        stage = Stage.LOADING
        queueId = null
        etaMinutes = null
        position = null
        loggedPosition = null
        watchedPosition = null
        queueHost = null
        alertedHour = false
        alertedHalfHour = false
        alertedTen = false
        hideAddressBar()
        load(url)
        refreshHeader()
    }

    /** Reloads only when the person asks for it from the tile menu. */
    fun reloadByUser() {
        webView.reload()
    }

    /** Clears this tile's cookies and site data. */
    fun clearSessionData() {
        if (profileName != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                val profile = WebViewCompat.getProfile(webView)
                profile.cookieManager.removeAllCookies(null)
                profile.webStorage.deleteAllData()
            } catch (_: Exception) {
            }
        }
    }

    fun destroy() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.webChromeClient = null
        webView.destroy()
    }

    // ---- Page reading ----

    fun readPage() {
        if (stage == Stage.THROUGH) return
        try {
            webView.evaluateJavascript(QueuePage.READ_TEXT_SCRIPT) { raw ->
                applySnapshot(QueuePage.read(QueuePage.decodeJsResult(raw)))
            }
        } catch (_: Exception) {
        }
    }

    private fun applySnapshot(snap: QueuePage.Snapshot) {
        if (stage == Stage.THROUGH) return
        val host = currentUrl?.let { Uri.parse(it).host?.lowercase() }
        if (snap.looksLikeQueue) {
            stage = Stage.IN_LINE
            queueHost = host
            snap.queueId?.let { queueId = it }
            position = snap.position
            val eta = snap.etaMinutes
            if (eta != null) {
                etaMinutes = eta
                if (eta <= 10 && !alertedTen) {
                    alertedTen = true
                    alertedHalfHour = true
                    alertedHour = true
                    listener.onTileEtaAlert(this, 10)
                } else if (eta < 30 && !alertedHalfHour) {
                    alertedHalfHour = true
                    alertedHour = true
                    listener.onTileEtaAlert(this, 30)
                } else if (eta < 60 && !alertedHour) {
                    alertedHour = true
                    listener.onTileEtaAlert(this, 60)
                }
            }
        } else if (stage == Stage.IN_LINE && host != null && host != queueHost && !isQueueHost(host)) {
            stage = Stage.THROUGH
            listener.onTileThrough(this)
        } else if (stage == Stage.LOADING) {
            stage = Stage.PAGE
        }
        refreshHeader()
        listener.onTileChanged(this)
    }

    private fun isQueueHost(host: String): Boolean =
        host.contains("queue-it") || host.startsWith("wr.")

    private fun rememberCostcoAddress(url: String?) {
        if (CostcoLink.isCostcoQueueAddress(url)) costcoQueueAddress = url
    }

    fun statusColor(): Int = when {
        stage == Stage.THROUGH -> COLOR_THROUGH
        stage != Stage.IN_LINE -> COLOR_IDLE
        (etaMinutes ?: QueuePage.ETA_OVER_AN_HOUR) <= 10 -> COLOR_THROUGH
        (etaMinutes ?: QueuePage.ETA_OVER_AN_HOUR) < 30 -> COLOR_HALF_HOUR
        (etaMinutes ?: QueuePage.ETA_OVER_AN_HOUR) < 60 -> COLOR_HOUR
        else -> COLOR_IN_LINE
    }

    fun statusText(): String = when (stage) {
        Stage.LOADING -> "Loading"
        Stage.PAGE -> currentUrl?.let { Uri.parse(it).host } ?: "Page"
        Stage.THROUGH -> "Through the line!"
        Stage.IN_LINE -> {
            val eta = etaMinutes
            val base = when {
                eta == null -> "In line"
                eta >= QueuePage.ETA_OVER_AN_HOUR -> "In line \u00b7 over 1 hr"
                eta <= 0 -> "In line \u00b7 under 1 min"
                else -> "In line \u00b7 $eta min"
            }
            val shown = position ?: loggedPosition
            val watched = watchedPosition
            when {
                shown != null -> "$base \u00b7 #${formatNumber(shown)}"
                watched != null && DevToolsReader.status == DevToolsReader.Status.WORKING &&
                    DevToolsReader.isOnForTile(index) -> "$base \u00b7 #${formatNumber(watched)} (exp.)"
                else -> base
            }
        }
    }

    /** Redraws the header, for example after the inspector is switched on or off. */
    fun refreshStatus() = refreshHeader()

    private fun formatNumber(n: Int): String = String.format(java.util.Locale.US, "%,d", n)

    private fun refreshHeader() {
        status.text = statusText()
        border.setStroke(borderWidth, statusColor())
        qidButton.alpha = if (queueId != null) 1f else 0.45f
        fitHeader(lastHeaderWidth)
    }

    private var lastHeaderWidth = 0

    /**
     * Narrow tiles (many tiles, small phones) drop the less needed header items;
     * they stay available from the tile's menu and by tapping its number.
     */
    private fun fitHeader(widthPx: Int) {
        lastHeaderWidth = widthPx
        val wDp = if (widthPx > 0) widthPx / resources.displayMetrics.density else 1000f
        setShown(status, wDp >= 150)
        setShown(fullButton, wDp >= 125)
        setShown(linkButton, costcoQueueAddress != null && wDp >= 185)
    }

    private fun setShown(v: View, show: Boolean) {
        val want = if (show) View.VISIBLE else View.GONE
        if (v.visibility != want) v.visibility = want
    }

    // ---- Layout ----

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        if (w != lastHeaderWidth) fitHeader(w)
        header.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(headerHeight, MeasureSpec.EXACTLY)
        )
        if (addressBar.visibility != View.GONE) {
            addressBar.measure(
                MeasureSpec.makeMeasureSpec((w - dp(8)).coerceAtLeast(1), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(addressHeight, MeasureSpec.EXACTLY)
            )
        }
        val pageH = (h - headerHeight).coerceAtLeast(1)
        val refW = if (referenceWidth > w) referenceWidth else w
        val scale = w.toFloat() / refW.toFloat()
        val virtualH = (pageH / scale).toInt().coerceAtLeast(1)
        webView.measure(
            MeasureSpec.makeMeasureSpec(refW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(virtualH, MeasureSpec.EXACTLY)
        )
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        header.layout(0, 0, w, headerHeight)
        if (addressBar.visibility != View.GONE) {
            val top = headerHeight + dp(4)
            addressBar.layout(dp(4), top, w - dp(4), top + addressHeight)
        }
        val refW = webView.measuredWidth
        val scale = if (refW > 0) w.toFloat() / refW.toFloat() else 1f
        webView.pivotX = 0f
        webView.pivotY = 0f
        webView.scaleX = scale
        webView.scaleY = scale
        webView.layout(0, headerHeight, refW, headerHeight + webView.measuredHeight)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /**
     * Listens to messages the page writes to its own console, the same output
     * Chrome's inspect logging shows. Nothing is added to the page for this.
     */
    private inner class TileChromeClient : WebChromeClient() {
        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
            val text = consoleMessage.message() ?: return false
            if (text.length > 20000) return false
            val n = QueuePage.findPositionInLog(text)
            if (n != null && n != loggedPosition && stage != Stage.THROUGH) {
                loggedPosition = n
                refreshHeader()
                listener.onTileChanged(this@Tile)
            }
            return false
        }
    }

    private inner class TileWebClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val scheme = request.url.scheme?.lowercase()
            // Web addresses stay in this tile; app links and other schemes are ignored.
            return scheme != "http" && scheme != "https"
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            currentUrl = url
            if (addressBar.visibility == View.VISIBLE) addressText.text = url ?: ""
            rememberCostcoAddress(url)
            listener.onTileChanged(this@Tile)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            currentUrl = url ?: currentUrl
            rememberCostcoAddress(url)
            view.postDelayed({ readPage() }, 1500)
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // The page's renderer stopped (often low memory). Rebuild this tile's
            // WebView on the same profile and open the last address again.
            val lastUrl = currentUrl ?: startUrl
            removeView(view)
            view.destroy()
            webView = createWebView()
            addView(webView, 0)
            status.text = "Page stopped; reopened"
            if (lastUrl != null) webView.loadUrl(lastUrl)
            requestLayout()
            return true
        }
    }

    companion object {
        val COLOR_IDLE = Color.parseColor("#90A4AE")
        val COLOR_IN_LINE = Color.parseColor("#1E88E5")
        val COLOR_HOUR = Color.parseColor("#FB8C00")
        val COLOR_HALF_HOUR = Color.parseColor("#E53935")
        val COLOR_THROUGH = Color.parseColor("#43A047")
    }
}
