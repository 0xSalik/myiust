package com.salikkhan.portico.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView

/**
 * The only bridge between the fallback WebView and the native session. The
 * WebView is the portal's official page; this bridge imports the cookies the
 * portal itself set after a human signs in or refreshes a session.
 */
class WebCookieBridge(private val context: Context) {
    fun exportFromWebView(): List<StoredCookie> {
        val manager = CookieManager.getInstance()
        manager.flush()
        val raw = manager.getCookie(PortalSession.PORTAL_BASE_URL).orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split(";").mapNotNull { part ->
            val trimmed = part.trim()
            val equals = trimmed.indexOf('=')
            if (equals <= 0) return@mapNotNull null
            val name = trimmed.substring(0, equals).trim()
            val value = trimmed.substring(equals + 1).trim()
            if (name.isEmpty()) return@mapNotNull null
            StoredCookie(
                name = name,
                value = value,
                domain = PortalSession.PORTAL_HOST,
                path = "/",
                // CookieManager does not expose expiry. Let the portal decide.
                expiresAt = null,
                isSecure = true,
                isHTTPOnly = true,
                isSessionCookie = true,
            )
        }
    }

    fun install(cookies: List<StoredCookie>) {
        if (cookies.isEmpty()) return
        val manager = CookieManager.getInstance()
        manager.setAcceptCookie(true)
        for (cookie in cookies) {
            val domain = cookie.domain.trimStart('.').ifEmpty { PortalSession.PORTAL_HOST }
            val builder = StringBuilder()
                .append(cookie.name).append('=').append(cookie.value)
                .append("; path=").append(cookie.path.ifEmpty { "/" })
                .append("; domain=").append(domain)
            if (cookie.isSecure) builder.append("; Secure")
            if (cookie.isHTTPOnly) builder.append("; HttpOnly")
            cookie.expiresAt?.let { expiresAt ->
                val maxAge = ((expiresAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                builder.append("; Max-Age=").append(maxAge)
            }
            manager.setCookie("https://$domain/", builder.toString())
        }
        manager.flush()
    }

    /**
     * The WebView cookie store is private to the app but not encrypted. Keep no
     * portal cookies there between fallback pages or process launches; the
     * encrypted native cookie jar is the source of truth.
     */
    fun clearTransientCookies() {
        val manager = CookieManager.getInstance()
        manager.removeAllCookies(null)
        manager.flush()
        WebStorage.getInstance().deleteAllData()
    }

    fun clear() {
        clearTransientCookies()
        runCatching {
            WebView(context).apply {
                clearCache(true)
                clearHistory()
                destroy()
            }
        }
    }
}
