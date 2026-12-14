package com.salikkhan.portico.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.SslErrorHandler
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.salikkhan.portico.data.PortalSession
import com.salikkhan.portico.data.StoredCookie
import com.salikkhan.portico.data.WebCookieBridge
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import kotlin.coroutines.resume

/**
 * Fetches the portal login page's invisible Google reCAPTCHA v3 token.
 *
 * The portal page runs Google's script on load, which fills the hidden
 * `g-recaptcha-response` field. A plain HTTP sign-in cannot run that
 * script and the portal turns the empty field away. This harvester loads
 * the official login page once in a hidden web view, seeded with the
 * native session cookies, and reads only the field the page's own script
 * filled. It never fills or submits the portal form, and it never sees
 * the registration number, password, or image code typed in the app.
 *
 * Requests for the portal's captcha image are blocked on purpose: the
 * page would otherwise ask the server for a new image code, replacing
 * the one already shown to the person typing it in the app.
 *
 * Returns the token, an empty string when the page has no such field,
 * or null when the check did not finish in time. The token is returned
 * to the caller for one sign-in post and is not stored or logged.
 */
class LoginTokenHarvester {
    private var webView: WebView? = null
    private var continuation: CancellableContinuation<String?>? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun attach(view: WebView) {
        webView = view
    }

    fun destroy() {
        val view = webView ?: return
        webView = null
        continuation = null
        view.stopLoading()
        view.loadUrl("about:blank")
        view.destroy()
        scope.cancel()
    }

    suspend fun fetchToken(
        context: Context,
        cookies: List<StoredCookie>,
        loginURL: String,
    ): String? = withContext(Dispatchers.Main) {
        val view = webView ?: return@withContext null
        if (continuation != null) return@withContext null
        WebCookieBridge(context).install(cookies)
        val token = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                continuation = cont
                cont.invokeOnCancellation { reset(view) }
                view.loadUrl(loginURL)
            }
        }
        if (token == null && continuation != null) reset(view)
        token
    }

    private fun reset(view: WebView) {
        continuation = null
        view.stopLoading()
        view.loadUrl("about:blank")
    }

    private fun complete(view: WebView, token: String?) {
        val cont = continuation
        continuation = null
        if (cont?.isActive == true) cont.resume(token)
        view.stopLoading()
        view.loadUrl("about:blank")
    }

    private fun poll(view: WebView) {
        if (continuation?.isActive != true) return
        view.evaluateJavascript(TOKEN_SCRIPT) { raw ->
            if (continuation?.isActive != true) return@evaluateJavascript
            val trimmed = raw?.trim().orEmpty()
            if (trimmed == "null") {
                // Field absent from the page: nothing to harvest, proceed
                // with the sign-in post exactly as a browser would.
                complete(view, "")
                return@evaluateJavascript
            }
            val token = runCatching { JSONArray("[$trimmed]").optString(0) }
                .getOrDefault("").trim()
            if (token.isNotEmpty()) {
                complete(view, token)
            } else {
                scope.launch {
                    delay(POLL_INTERVAL_MS)
                    poll(view)
                }
            }
        }
    }

    private fun webViewClient() = object : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: android.webkit.WebResourceRequest?,
        ): WebResourceResponse? {
            val path = request?.url?.path.orEmpty()
            if (path.contains("capcha", ignoreCase = true)) {
                // Do not let the page fetch a new image code; the app
                // already shows the one bound to this session.
                return WebResourceResponse("text/plain", "UTF-8", ByteArray(0).inputStream())
            }
            return null
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            if (view == null) return
            if (!url.orEmpty().contains("/Account/Login", ignoreCase = true)) return
            if (continuation?.isActive == true) poll(view)
        }

        override fun onReceivedError(
            view: WebView?,
            request: android.webkit.WebResourceRequest?,
            error: android.webkit.WebResourceError?,
        ) {
            super.onReceivedError(view, request, error)
            if (view == null || request?.isForMainFrame != true) return
            if (continuation?.isActive == true) complete(view, null)
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: android.net.http.SslError?,
        ) {
            // Never bypass a certificate error.
            handler?.cancel()
        }
    }

    /** Creates and configures the hidden web view; call from the factory. */
    @SuppressLint("SetJavaScriptEnabled")
    fun createWebView(context: Context): WebView = WebView(context).apply {
        webViewClient = webViewClient()
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            userAgentString = PortalSession.USER_AGENT
            useWideViewPort = true
            loadWithOverviewMode = true
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        attach(this)
    }

    companion object {
        private const val FETCH_TIMEOUT_MS = 12_000L
        private const val POLL_INTERVAL_MS = 500L
        private const val TOKEN_SCRIPT =
            "(function(){var e=document.getElementById('g-recaptcha-response');" +
                "return e?(e.value||''):null;})()"
    }
}

/** The hidden web view the harvester drives, kept 1dp and inert. */
@Composable
fun HiddenLoginTokenWebView(harvester: LoginTokenHarvester, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> harvester.createWebView(context) },
        update = { harvester.attach(it) },
    )
}
