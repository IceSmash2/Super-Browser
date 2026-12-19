package com.icesmash2.superbrowser

import android.content.Context
import android.webkit.WebSettings
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Presents tiles the way Chrome on Android does: the reduced Chrome
 * user agent, and client hints that name Google Chrome as the brand.
 */
object ChromeIdentity {

    private val chromeMajor = Regex("Chrome/(\\d+)")

    fun chromeUserAgent(defaultUa: String): String {
        val major = chromeMajor.find(defaultUa)?.groupValues?.get(1)
            ?: return defaultUa.replace("; wv", "").replace(" Version/4.0", "")
        val mobile = if (defaultUa.contains(" Mobile")) " Mobile" else ""
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$major.0.0.0$mobile Safari/537.36"
    }

    fun apply(context: Context, settings: WebSettings) {
        settings.userAgentString = chromeUserAgent(WebSettings.getDefaultUserAgent(context))
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
        try {
            val current = WebSettingsCompat.getUserAgentMetadata(settings)
            val brands = current.brandVersionList.map { bv ->
                if (bv.brand.contains("WebView", ignoreCase = true)) {
                    UserAgentMetadata.BrandVersion.Builder(bv).setBrand("Google Chrome").build()
                } else {
                    bv
                }
            }
            val updated = UserAgentMetadata.Builder(current).setBrandVersionList(brands).build()
            WebSettingsCompat.setUserAgentMetadata(settings, updated)
        } catch (e: Exception) {
            // Client hints stay at the WebView defaults if the installed WebView rejects the change.
        }
    }
}
